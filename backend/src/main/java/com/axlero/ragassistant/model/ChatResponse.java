package com.axlero.ragassistant.model;

import java.time.Instant;
import java.util.List;

public record ChatResponse(
        String answer,
        List<Citation> citations,
        boolean foundInContext,
        double confidenceScore,
        CitationIntegrity citationIntegrity,
        Instant timestamp
) {
    public ChatResponse {
        citations = citations == null ? List.of() : List.copyOf(citations);
        timestamp = timestamp == null ? Instant.now() : timestamp;
    }

    public static ChatResponse notFound() {
        return new ChatResponse(
                "I cannot answer this question based on the uploaded documents. Please upload relevant policy or reference documents.",
                List.of(),
                false,
                0.0,
                new CitationIntegrity("NO_CONTEXT", 0, List.of(), List.of()),
                Instant.now()
        );
    }
}
