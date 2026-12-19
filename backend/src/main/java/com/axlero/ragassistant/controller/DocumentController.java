package com.axlero.ragassistant.controller;

import com.axlero.ragassistant.model.DocumentStatsResponse;
import com.axlero.ragassistant.model.DocumentUploadResponse;
import com.axlero.ragassistant.service.DocumentIngestionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/documents")
@Tag(name = "Document ETL Pipeline", description = "Week 2 Deliverables: Document extraction, TokenTextSplitter chunking, and VectorStore persistence")
public class DocumentController {

    private static final Logger logger = LoggerFactory.getLogger(DocumentController.class);
    private final DocumentIngestionService ingestionService;

    public DocumentController(DocumentIngestionService ingestionService) {
        this.ingestionService = ingestionService;
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload and embed a PDF or text document into the VectorStore")
    public ResponseEntity<DocumentUploadResponse> uploadDocument(@RequestParam("file") MultipartFile file) throws IOException {
        logger.info("Document upload received: {}", file.getOriginalFilename());
        DocumentUploadResponse response = ingestionService.ingestDocument(file);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/samples")
    @Operation(summary = "Ingest built-in Axlero sample corporate policies for quick demo")
    public ResponseEntity<Map<String, Object>> loadSampleDocuments() throws IOException {
        List<DocumentUploadResponse> ingested = ingestionService.loadSamplePolicies();
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "loadedCount", ingested.size(),
                "documents", ingested
        ));
    }

    @GetMapping("/stats")
    @Operation(summary = "Get ingested documents and chunk count statistics")
    public ResponseEntity<DocumentStatsResponse> getStats() {
        return ResponseEntity.ok(ingestionService.getIngestionStats());
    }

    @DeleteMapping("/{fileName}")
    @Operation(summary = "Remove a document and its vector chunks from the VectorStore")
    public ResponseEntity<Map<String, Object>> deleteDocument(@PathVariable String fileName) {
        boolean deleted = ingestionService.deleteDocument(fileName);
        if (!deleted) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Document not found: " + fileName));
        }
        return ResponseEntity.ok(Map.of("deleted", fileName));
    }
}
