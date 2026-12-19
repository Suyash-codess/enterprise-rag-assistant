package com.axlero.ragassistant.service;

import com.axlero.ragassistant.model.ChatResponse;
import com.axlero.ragassistant.model.Citation;
import com.axlero.ragassistant.model.CitationIntegrity;
import com.axlero.ragassistant.model.StructuredRagPayload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import reactor.core.publisher.Flux;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;

@Service
public class RagService {

    private static final Logger logger = LoggerFactory.getLogger(RagService.class);
    protected static final String NO_CONTEXT_MESSAGE =
            "I cannot answer this question based on the uploaded documents. Please upload relevant policy or reference files first.";

    private final VectorStore vectorStore;
    private final ChatClient chatClient;
    private final RagPromptService promptService;
    private final CitationIntegrityService citationIntegrityService;

    @Value("${app.rag.top-k:4}")
    private int topK = 4;

    @Value("${app.rag.similarity-threshold:0.45}")
    private double similarityThreshold = 0.45;

    public RagService(
            VectorStore vectorStore,
            ChatClient chatClient,
            RagPromptService promptService,
            CitationIntegrityService citationIntegrityService) {
        this.vectorStore = vectorStore;
        this.chatClient = chatClient;
        this.promptService = promptService;
        this.citationIntegrityService = citationIntegrityService;
    }

    public String askQuestion(String question) {
        List<Document> relevantDocs = retrieveRelevantDocuments(question);
        if (relevantDocs.isEmpty()) {
            return NO_CONTEXT_MESSAGE;
        }

        Prompt prompt = promptService.buildQaPrompt(question, relevantDocs);
        return chatClient.prompt(prompt).call().content();
    }

    public ChatResponse askQuestionStructured(String question) {
        List<Document> relevantDocs = retrieveRelevantDocuments(question);
        if (relevantDocs.isEmpty()) {
            return ChatResponse.notFound();
        }

        List<Citation> allCitations = promptService.buildCitations(relevantDocs);
        List<String> availableSourceIds = promptService.buildSourceIds(relevantDocs);

        BeanOutputConverter<StructuredRagPayload> outputConverter =
                new BeanOutputConverter<>(StructuredRagPayload.class);

        Prompt prompt = promptService.buildStructuredPrompt(
                question,
                relevantDocs,
                outputConverter.getFormat()
        );

        String rawResponse = chatClient.prompt(prompt).call().content();
        StructuredRagPayload parsed = tryConvert(outputConverter, rawResponse);

        if (parsed != null && parsed.answer() != null && !parsed.answer().isBlank()) {
            String answer = parsed.answer().trim();
            CitationIntegrity integrity = citationIntegrityService.validate(answer, availableSourceIds);
            List<Citation> matchedCitations = filterCitations(
                    allCitations,
                    parsed.citedSourceIds(),
                    integrity.citedSourceIds()
            );
            double confidence = clampConfidence(parsed.confidenceScore());

            return new ChatResponse(
                    answer,
                    parsed.foundInContext() ? matchedCitations : List.of(),
                    parsed.foundInContext(),
                    confidence,
                    integrity,
                    Instant.now()
            );
        }

        // Deterministic fallback if model did not return valid JSON
        String safeAnswer = (rawResponse == null || rawResponse.isBlank()) ? NO_CONTEXT_MESSAGE : rawResponse.trim();
        CitationIntegrity integrity = citationIntegrityService.validate(safeAnswer, availableSourceIds);
        boolean found = !safeAnswer.toLowerCase().contains("cannot answer")
                && !safeAnswer.toLowerCase().contains("no relevant context");

        return new ChatResponse(
                safeAnswer,
                found ? allCitations : List.of(),
                found,
                found ? 0.85 : 0.0,
                integrity,
                Instant.now()
        );
    }

    public SseEmitter streamQuestion(String question) {
        List<Document> relevantDocs = retrieveRelevantDocuments(question);
        SseEmitter emitter = new SseEmitter(120_000L);

        if (relevantDocs.isEmpty()) {
            sendEvent(emitter, "citations", Map.of("foundInContext", false, "citations", List.of()));
            sendEvent(emitter, "token", Map.of("text", NO_CONTEXT_MESSAGE));
            sendEvent(emitter, "integrity", new CitationIntegrity("NO_CONTEXT", 0, List.of(), List.of()));
            sendEvent(emitter, "done", "[DONE]");
            emitter.complete();
            return emitter;
        }

        List<Citation> citations = promptService.buildCitations(relevantDocs);
        List<String> sourceIds = promptService.buildSourceIds(relevantDocs);
        sendEvent(emitter, "citations", Map.of("foundInContext", true, "citations", citations));

        Prompt prompt = promptService.buildQaPrompt(question, relevantDocs);
        StringBuilder fullText = new StringBuilder();

        try {
            Flux<String> tokenFlux = chatClient.prompt(prompt).stream().content();
            if (tokenFlux == null) {
                String fallback = chatClient.prompt(prompt).call().content();
                if (fallback != null && !fallback.isBlank()) {
                    fullText.append(fallback);
                    sendEvent(emitter, "token", Map.of("text", fallback));
                }
                sendEvent(emitter, "integrity", citationIntegrityService.validate(fullText.toString(), sourceIds));
                sendEvent(emitter, "done", "[DONE]");
                emitter.complete();
                return emitter;
            }

            tokenFlux.subscribe(
                    token -> {
                        if (token != null && !token.isEmpty()) {
                            fullText.append(token);
                            sendEvent(emitter, "token", Map.of("text", token));
                        }
                    },
                    err -> {
                        logger.error("SSE streaming error: {}", err.getMessage(), err);
                        sendEvent(emitter, "error", Map.of("error", err.getMessage() != null ? err.getMessage() : "Streaming error"));
                        emitter.completeWithError(err);
                    },
                    () -> {
                        sendEvent(emitter, "integrity", citationIntegrityService.validate(fullText.toString(), sourceIds));
                        sendEvent(emitter, "done", "[DONE]");
                        emitter.complete();
                    }
            );
        } catch (Exception e) {
            logger.error("Failed to initiate RAG stream: {}", e.getMessage(), e);
            sendEvent(emitter, "error", Map.of("error", e.getMessage() != null ? e.getMessage() : "Streaming failed"));
            emitter.completeWithError(e);
        }

        return emitter;
    }

    private void sendEvent(SseEmitter emitter, String name, Object payload) {
        try {
            emitter.send(SseEmitter.event().name(name).data(payload, MediaType.APPLICATION_JSON));
        } catch (IOException e) {
            logger.debug("SSE client disconnected while emitting '{}'", name);
        }
    }

    public List<Document> retrieveRelevantDocuments(String question) {
        if (question == null || question.isBlank()) {
            throw new IllegalArgumentException("Question cannot be blank.");
        }
        SearchRequest searchRequest = SearchRequest.builder()
                .query(question.trim())
                .topK(topK)
                .similarityThreshold(similarityThreshold)
                .build();

        List<Document> docs = vectorStore.similaritySearch(searchRequest);
        logger.info("Vector similarity search returned {} chunks for query", docs.size());
        return docs;
    }

    private StructuredRagPayload tryConvert(BeanOutputConverter<StructuredRagPayload> converter, String rawResponse) {
        try {
            return converter.convert(rawResponse);
        } catch (Exception e) {
            logger.warn("BeanOutputConverter JSON fallback triggered: {}", e.getMessage());
            return null;
        }
    }

    private List<Citation> filterCitations(
            List<Citation> allCitations,
            List<String> modelCitedIds,
            List<String> inlineCitedIds) {
        List<String> preferred = (modelCitedIds != null && !modelCitedIds.isEmpty()) ? modelCitedIds : inlineCitedIds;
        if (preferred == null || preferred.isEmpty()) {
            return allCitations;
        }
        List<Citation> filtered = allCitations.stream()
                .filter(c -> preferred.contains(c.sourceId()))
                .toList();
        return filtered.isEmpty() ? allCitations : filtered;
    }

    private double clampConfidence(double score) {
        if (!Double.isFinite(score)) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(1.0, score));
    }

    protected VectorStore getVectorStore() {
        return vectorStore;
    }

    protected ChatClient getChatClient() {
        return chatClient;
    }

    protected RagPromptService getPromptService() {
        return promptService;
    }

    protected CitationIntegrityService getCitationIntegrityService() {
        return citationIntegrityService;
    }
}
