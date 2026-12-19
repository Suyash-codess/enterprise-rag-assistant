package com.axlero.ragassistant.model;

import java.time.Instant;

public record DocumentUploadResponse(
        String fileName,
        String fileType,
        long fileSize,
        int chunksCreated,
        String message,
        Instant timestamp
) {
    public static DocumentUploadResponse success(String fileName, String fileType, long fileSize, int chunksCreated) {
        return new DocumentUploadResponse(
                fileName,
                fileType,
                fileSize,
                chunksCreated,
                "Document successfully extracted, chunked, and embedded into Vector Store.",
                Instant.now()
        );
    }
}
