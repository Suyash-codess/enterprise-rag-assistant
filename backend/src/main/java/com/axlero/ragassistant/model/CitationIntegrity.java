package com.axlero.ragassistant.model;

import java.util.List;

public record CitationIntegrity(
        String status,
        int citationCount,
        List<String> citedSourceIds,
        List<String> unknownSourceIds
) {
    public CitationIntegrity {
        citedSourceIds = citedSourceIds == null ? List.of() : List.copyOf(citedSourceIds);
        unknownSourceIds = unknownSourceIds == null ? List.of() : List.copyOf(unknownSourceIds);
    }

    public boolean isValid() {
        return "VALID".equals(status);
    }
}
