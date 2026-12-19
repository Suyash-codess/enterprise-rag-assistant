package com.axlero.ragassistant.service;

import com.axlero.ragassistant.model.DocumentMetadata;
import com.axlero.ragassistant.model.DocumentStatsResponse;
import com.axlero.ragassistant.model.DocumentUploadResponse;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class DocumentIngestionService {

    private static final Logger logger = LoggerFactory.getLogger(DocumentIngestionService.class);

    private final VectorStore vectorStore;
    private final DocumentTextExtractor textExtractor;
    private final TokenTextSplitter tokenTextSplitter;
    private final ObjectMapper objectMapper;

    @Value("${app.rag.simple-store-file:./vectorstore.json}")
    private String simpleStoreFile;

    @Value("${app.rag.manifest-file:./vectorstore-manifest.json}")
    private String manifestFile;

    private final Map<String, DocumentMetadata> ingestedDocuments = new ConcurrentHashMap<>();

    public DocumentIngestionService(
            VectorStore vectorStore,
            DocumentTextExtractor textExtractor,
            @Value("${app.rag.chunk-size:600}") int chunkSize,
            @Value("${app.rag.chunk-overlap:100}") int chunkOverlap) {
        this.vectorStore = vectorStore;
        this.textExtractor = textExtractor;
        this.tokenTextSplitter = new TokenTextSplitter(chunkSize, Math.max(100, chunkOverlap), 10, 10000, true);
        this.objectMapper = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
    }

    @PostConstruct
    public void loadManifest() {
        if (manifestFile == null || manifestFile.isBlank()) {
            return;
        }
        File file = new File(manifestFile);
        if (file.exists() && file.length() > 0) {
            try {
                Map<String, DocumentMetadata> loaded = objectMapper.readValue(
                        file, new TypeReference<Map<String, DocumentMetadata>>() {});
                ingestedDocuments.putAll(loaded);
                logger.info("Loaded {} ingested documents from {}", loaded.size(), manifestFile);
            } catch (Exception e) {
                logger.warn("Could not load manifest file {}: {}", manifestFile, e.getMessage());
            }
        }
    }

    public DocumentUploadResponse ingestDocument(MultipartFile file) throws IOException {
        String originalFilename = (file.getOriginalFilename() != null && !file.getOriginalFilename().isBlank())
                ? file.getOriginalFilename()
                : "uploaded_document.txt";
        String contentType = file.getContentType() != null ? file.getContentType() : "application/octet-stream";
        String rawText = textExtractor.extract(file);
        return ingestRawText(originalFilename, contentType, file.getSize(), rawText);
    }

    public DocumentUploadResponse ingestRawText(
            String fileName,
            String contentType,
            long fileSize,
            String rawText) {

        if (rawText == null || rawText.isBlank()) {
            throw new IllegalArgumentException("Document content cannot be empty: " + fileName);
        }

        // Replace previous chunks if re-uploading a document with the same name
        DocumentMetadata existing = ingestedDocuments.get(fileName);
        if (existing != null && existing.chunkIds() != null && !existing.chunkIds().isEmpty()) {
            try {
                vectorStore.delete(existing.chunkIds());
            } catch (Exception e) {
                logger.warn("Could not remove previous chunks for {}: {}", fileName, e.getMessage());
            }
        }

        String timestamp = Instant.now().toString();
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("source", fileName);
        metadata.put("fileName", fileName);
        metadata.put("fileType", contentType);
        metadata.put("fileSize", fileSize);
        metadata.put("ingestedAt", timestamp);

        Document rootDoc = new Document(rawText, metadata);
        List<Document> chunks = tokenTextSplitter.apply(List.of(rootDoc));

        List<String> chunkIds = new ArrayList<>(chunks.size());
        for (int i = 0; i < chunks.size(); i++) {
            Document chunk = chunks.get(i);
            chunk.getMetadata().put("chunkIndex", i);
            chunk.getMetadata().put("totalChunks", chunks.size());
            chunkIds.add(chunk.getId());
        }

        logger.info("ETL Transform & Load: '{}' split into {} chunks", fileName, chunks.size());
        vectorStore.accept(chunks);
        persistSimpleStoreIfApplicable();

        ingestedDocuments.put(
                fileName,
                new DocumentMetadata(fileName, contentType, fileSize, chunks.size(), chunkIds, timestamp)
        );
        saveManifest();

        return DocumentUploadResponse.success(fileName, contentType, fileSize, chunks.size());
    }

    public List<DocumentUploadResponse> loadSamplePolicies() throws IOException {
        Path samplesDir = resolveSamplesDir();
        if (samplesDir == null) {
            throw new IllegalStateException("Samples directory could not be located.");
        }

        List<DocumentUploadResponse> results = new ArrayList<>();
        try (var stream = Files.list(samplesDir)) {
            List<Path> sampleFiles = stream.filter(Files::isRegularFile).sorted().toList();
            for (Path path : sampleFiles) {
                String content = Files.readString(path, StandardCharsets.UTF_8);
                results.add(ingestRawText(
                        path.getFileName().toString(),
                        "text/plain",
                        Files.size(path),
                        content
                ));
            }
        }
        return results;
    }

    public boolean deleteDocument(String fileName) {
        DocumentMetadata removed = ingestedDocuments.remove(fileName);
        if (removed == null) {
            return false;
        }
        if (removed.chunkIds() != null && !removed.chunkIds().isEmpty()) {
            try {
                vectorStore.delete(removed.chunkIds());
                persistSimpleStoreIfApplicable();
            } catch (Exception e) {
                logger.warn("Failed to delete vectors for {}: {}", fileName, e.getMessage());
            }
        }
        saveManifest();
        return true;
    }

    public DocumentStatsResponse getIngestionStats() {
        int totalChunks = ingestedDocuments.values().stream()
                .mapToInt(DocumentMetadata::chunksCreated)
                .sum();
        List<String> sortedNames = ingestedDocuments.keySet().stream().sorted().toList();
        List<DocumentMetadata> details = ingestedDocuments.values().stream()
                .sorted(Comparator.comparing(DocumentMetadata::fileName))
                .toList();
        return new DocumentStatsResponse(ingestedDocuments.size(), totalChunks, sortedNames, details);
    }

    private Path resolveSamplesDir() {
        List<Path> candidates = List.of(
                Path.of("samples"),
                Path.of("../samples")
        );
        return candidates.stream()
                .filter(Files::isDirectory)
                .findFirst()
                .orElse(null);
    }

    private void persistSimpleStoreIfApplicable() {
        if (vectorStore instanceof SimpleVectorStore simpleStore && simpleStoreFile != null && !simpleStoreFile.isBlank()) {
            try {
                simpleStore.save(new File(simpleStoreFile));
            } catch (Exception e) {
                logger.warn("Failed to persist SimpleVectorStore: {}", e.getMessage());
            }
        }
    }

    private void saveManifest() {
        if (manifestFile == null || manifestFile.isBlank()) {
            return;
        }
        try {
            objectMapper.writeValue(new File(manifestFile), ingestedDocuments);
        } catch (Exception e) {
            logger.warn("Failed to persist document manifest: {}", e.getMessage());
        }
    }
}
