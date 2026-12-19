package com.axlero.ragassistant.model;

public record Citation(
        String sourceId,
        String documentName,
        int chunkIndex,
        String excerpt
) {
}
