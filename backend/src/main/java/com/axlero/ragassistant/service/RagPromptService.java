package com.axlero.ragassistant.service;

import com.axlero.ragassistant.model.Citation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.document.Document;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Formats retrieved document chunks with [S1]..[Sn] source tags and constructs
 * Spring AI PromptTemplate instances for grounded RAG generation.
 */
@Service
public class RagPromptService {

    private static final int MAX_EXCERPT_CHARS = 220;

    private final Resource qaPromptResource;
    private final Resource structuredPromptResource;

    public RagPromptService() {
        this(
                new ClassPathResource("prompts/rag-qa.st"),
                new ClassPathResource("prompts/rag-structured.st")
        );
    }

    public RagPromptService(Resource qaPromptResource, Resource structuredPromptResource) {
        this.qaPromptResource = qaPromptResource;
        this.structuredPromptResource = structuredPromptResource;
    }

    public Prompt buildQaPrompt(String question, List<Document> documents) {
        PromptTemplate template = new PromptTemplate(qaPromptResource);
        return template.create(Map.of(
                "context", formatTaggedContext(documents),
                "question", question
        ));
    }

    public Prompt buildStructuredPrompt(String question, List<Document> documents, String formatInstructions) {
        PromptTemplate template = new PromptTemplate(structuredPromptResource);
        return template.create(Map.of(
                "format", formatInstructions,
                "context", formatTaggedContext(documents),
                "question", question
        ));
    }

    public String formatTaggedContext(List<Document> documents) {
        if (documents == null || documents.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < documents.size(); i++) {
            Document doc = documents.get(i);
            String text = doc.getText();
            if (text == null || text.isBlank()) {
                continue;
            }
            String sourceId = "S" + (i + 1);
            String sourceName = extractSourceName(doc);
            if (!sb.isEmpty()) {
                sb.append("\n\n---\n\n");
            }
            sb.append("[").append(sourceId).append("] ")
                    .append("(Source: ").append(sourceName)
                    .append(", Chunk: ").append(extractChunkIndex(doc)).append(")\n")
                    .append(text);
        }
        return sb.toString();
    }

    public List<Citation> buildCitations(List<Document> documents) {
        if (documents == null || documents.isEmpty()) {
            return List.of();
        }
        List<Citation> citations = new ArrayList<>(documents.size());
        for (int i = 0; i < documents.size(); i++) {
            Document doc = documents.get(i);
            String text = doc.getText() == null ? "" : doc.getText().trim();
            String excerpt = text.length() <= MAX_EXCERPT_CHARS
                    ? text
                    : text.substring(0, MAX_EXCERPT_CHARS) + "...";
            citations.add(new Citation(
                    "S" + (i + 1),
                    extractSourceName(doc),
                    extractChunkIndex(doc),
                    excerpt
            ));
        }
        return citations;
    }

    public List<String> buildSourceIds(List<Document> documents) {
        if (documents == null || documents.isEmpty()) {
            return List.of();
        }
        List<String> ids = new ArrayList<>(documents.size());
        for (int i = 0; i < documents.size(); i++) {
            ids.add("S" + (i + 1));
        }
        return ids;
    }

    private String extractSourceName(Document doc) {
        if (doc.getMetadata() == null) {
            return "Document";
        }
        Object source = doc.getMetadata().getOrDefault("source", doc.getMetadata().get("fileName"));
        return source == null ? "Document" : String.valueOf(source);
    }

    private int extractChunkIndex(Document doc) {
        if (doc.getMetadata() != null && doc.getMetadata().get("chunkIndex") instanceof Number n) {
            return n.intValue();
        }
        return 0;
    }
}
