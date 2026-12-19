package com.axlero.ragassistant.model;

import java.util.List;

public record DocumentStatsResponse(
        int totalDocumentsIngested,
        int totalChunks,
        List<String> documents,
        List<DocumentMetadata> documentDetails
) {
}
