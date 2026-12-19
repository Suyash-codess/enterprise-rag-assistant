package com.axlero.ragassistant.model;

import java.util.List;

public record DocumentMetadata(
        String fileName,
        String fileType,
        long fileSize,
        int chunksCreated,
        List<String> chunkIds,
        String ingestedAt
) {
}
