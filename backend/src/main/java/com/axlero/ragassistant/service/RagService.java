package com.axlero.ragassistant.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;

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
