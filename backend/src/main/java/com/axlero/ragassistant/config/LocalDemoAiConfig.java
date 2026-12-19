package com.axlero.ragassistant.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import reactor.core.publisher.Flux;

import java.time.Duration;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Local deterministic AI provider active ONLY under '--spring.profiles.active=demo'.
 * Enables offline end-to-end verification of ETL chunking, cosine vector search,
 * structured output parsing, and SSE streaming without external API keys.
 */
@Configuration
@Profile("demo")
public class LocalDemoAiConfig {

    private static final Logger logger = LoggerFactory.getLogger(LocalDemoAiConfig.class);
    private static final int VECTOR_DIMENSIONS = 384;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Bean
    @Primary
    public EmbeddingModel demoEmbeddingModel() {
        logger.info("Demo profile active: using deterministic 384-d token-hash EmbeddingModel");
        return new EmbeddingModel() {
            @Override
            public EmbeddingResponse call(EmbeddingRequest request) {
                List<String> inputs = request.getInstructions();
                List<Embedding> embeddings = new ArrayList<>(inputs.size());
                for (int i = 0; i < inputs.size(); i++) {
                    embeddings.add(new Embedding(computeNormalizedVector(inputs.get(i)), i));
                }
                return new EmbeddingResponse(embeddings);
            }

            @Override
            public float[] embed(Document document) {
                String text = document.getText() == null ? "" : document.getText();
                return computeNormalizedVector(text);
            }
        };
    }

    @Bean
    @Primary
    public ChatModel demoChatModel() {
        logger.info("Demo profile active: using grounded extractive ChatModel");
        return new ChatModel() {
            @Override
            public ChatResponse call(Prompt prompt) {
                String content = generateGroundedResponse(prompt.getContents());
                return new ChatResponse(List.of(new Generation(new AssistantMessage(content))));
            }

            @Override
            public Flux<ChatResponse> stream(Prompt prompt) {
                String full = generateGroundedResponse(prompt.getContents());
                String[] words = full.split("(?<=\\s)");
                return Flux.fromArray(words)
                        .delayElements(Duration.ofMillis(18))
                        .map(token -> new ChatResponse(List.of(new Generation(new AssistantMessage(token)))));
            }
        };
    }

    private float[] computeNormalizedVector(String text) {
        float[] vector = new float[VECTOR_DIMENSIONS];
        if (text == null || text.isBlank()) {
            return vector;
        }
        String[] tokens = text.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9\\s]", " ")
                .trim()
                .split("\\s+");

        for (String token : tokens) {
            if (token.length() < 2) {
                continue;
            }
            int idx = Math.floorMod(token.hashCode(), VECTOR_DIMENSIONS);
            vector[idx] += 1.0f;
            if (token.length() >= 4) {
                for (int i = 0; i <= token.length() - 3; i++) {
                    int gramIdx = Math.floorMod(token.substring(i, i + 3).hashCode(), VECTOR_DIMENSIONS);
                    vector[gramIdx] += 0.35f;
                }
            }
        }

        double sumSq = 0.0;
        for (float v : vector) {
            sumSq += (double) v * v;
        }
        float norm = (float) Math.sqrt(sumSq);
        if (norm > 0f) {
            for (int i = 0; i < vector.length; i++) {
                vector[i] /= norm;
            }
        }
        return vector;
    }

    private String generateGroundedResponse(String promptText) {
        if (promptText == null) {
            return "I cannot answer this question based on the uploaded documents.";
        }

        String question = extractSection(promptText, "USER QUESTION:", null);
        String context = extractSection(promptText, "RETRIEVED CONTEXT:", "USER QUESTION:");
        boolean expectsJson = promptText.contains("citedSourceIds") || promptText.contains("JSON schema");

        if (context.isBlank()) {
            String noCtx = "I cannot answer this question based on the uploaded documents.";
            return expectsJson ? toJsonPayload(noCtx, List.of(), false, 0.0) : noCtx;
        }

        List<String> sourceIds = new ArrayList<>();
        Matcher idMatcher = Pattern.compile("\\[(S\\d+)\\]").matcher(context);
        while (idMatcher.find()) {
            if (!sourceIds.contains(idMatcher.group(1))) {
                sourceIds.add(idMatcher.group(1));
            }
        }

        String bestAnswer = extractBestMatchingSentences(question, context, sourceIds);
        if (expectsJson) {
            return toJsonPayload(bestAnswer, sourceIds.isEmpty() ? List.of("S1") : List.of(sourceIds.get(0)), true, 0.89);
        }
        return bestAnswer;
    }

    private String extractSection(String text, String startMarker, String endMarker) {
        int start = text.indexOf(startMarker);
        if (start < 0) {
            return "";
        }
        int contentStart = start + startMarker.length();
        int end = (endMarker != null) ? text.indexOf(endMarker, contentStart) : text.length();
        if (end < 0) {
            end = text.length();
        }
        return text.substring(contentStart, end).replaceAll("-{5,}", "").trim();
    }

    private String extractBestMatchingSentences(String question, String context, List<String> sourceIds) {
        Set<String> stopWords = Set.of("what", "when", "where", "which", "how", "many", "much", "does", "the", "are", "for", "and", "with", "get");
        Set<String> queryTerms = new HashSet<>();
        for (String w : question.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9\\s]", " ").split("\\s+")) {
            if (w.length() > 2 && !stopWords.contains(w)) {
                queryTerms.add(w);
            }
        }

        record ScoredSentence(String text, String tag, int score) {}
        List<ScoredSentence> candidates = new ArrayList<>();
        String defaultTag = sourceIds.isEmpty() ? "S1" : sourceIds.get(0);

        String[] blocks = context.split("\\n\\s*---\\s*\\n");
        for (String block : blocks) {
            String blockTag = defaultTag;
            Matcher m = Pattern.compile("\\[(S\\d+)\\]").matcher(block);
            if (m.find()) {
                blockTag = m.group(1);
            }
            String body = block.replaceAll("\\[S\\d+\\]\\s*\\([^)]*\\)", "").trim();
            for (String line : body.split("(?<=[.!?])\\s+|\\n+")) {
                String clean = line.trim();
                if (clean.length() < 15 || clean.equals(clean.toUpperCase(Locale.ROOT))) {
                    continue;
                }
                String lower = clean.toLowerCase(Locale.ROOT);
                int score = 0;
                for (String term : queryTerms) {
                    if (lower.contains(term)) {
                        score++;
                    }
                }
                candidates.add(new ScoredSentence(clean, blockTag, score));
            }
        }

        candidates.sort((a, b) -> Integer.compare(b.score(), a.score()));
        List<String> topSentences = candidates.stream()
                .filter(c -> c.score() > 0)
                .limit(2)
                .map(c -> c.text() + " [" + c.tag() + "]")
                .toList();

        if (!topSentences.isEmpty()) {
            return "Based on the uploaded documents: " + String.join(" ", topSentences);
        }
        if (!candidates.isEmpty()) {
            ScoredSentence first = candidates.get(0);
            return "Based on the uploaded documents: " + first.text() + " [" + first.tag() + "]";
        }
        return "I cannot answer this question based on the uploaded documents.";
    }

    private String toJsonPayload(String answer, List<String> citedSourceIds, boolean found, double confidence) {
        try {
            return objectMapper.writeValueAsString(Map.of(
                    "answer", answer,
                    "citedSourceIds", citedSourceIds,
                    "foundInContext", found,
                    "confidenceScore", confidence
            ));
        } catch (Exception e) {
            return "{}";
        }
    }
}
