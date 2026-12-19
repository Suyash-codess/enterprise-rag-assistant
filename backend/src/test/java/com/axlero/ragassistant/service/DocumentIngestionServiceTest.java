package com.axlero.ragassistant.service;

import com.axlero.ragassistant.model.DocumentStatsResponse;
import com.axlero.ragassistant.model.DocumentUploadResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class DocumentIngestionServiceTest {

    private VectorStore vectorStore;
    private DocumentIngestionService ingestionService;

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() {
        vectorStore = mock(VectorStore.class);
        ingestionService = new DocumentIngestionService(vectorStore, new DocumentTextExtractor(), 200, 100);
        ReflectionTestUtils.setField(ingestionService, "manifestFile", tempDir.resolve("manifest.json").toString());
        ReflectionTestUtils.setField(ingestionService, "simpleStoreFile", tempDir.resolve("vectorstore.json").toString());
    }

    @Test
    @SuppressWarnings("unchecked")
    void ingestDocument_chunksTextAndPersistsManifest() throws Exception {
        String content = "Axlero Solutions core collaboration hours are 10 AM to 4 PM IST. ".repeat(10);
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "policy.txt",
                "text/plain",
                content.getBytes(StandardCharsets.UTF_8)
        );

        DocumentUploadResponse response = ingestionService.ingestDocument(file);

        assertThat(response.fileName()).isEqualTo("policy.txt");
        assertThat(response.chunksCreated()).isGreaterThan(0);

        ArgumentCaptor<List<Document>> captor = ArgumentCaptor.forClass(List.class);
        verify(vectorStore).accept(captor.capture());

        List<Document> chunks = captor.getValue();
        assertThat(chunks).hasSize(response.chunksCreated());
        assertThat(chunks.get(0).getMetadata())
                .containsEntry("source", "policy.txt")
                .containsEntry("chunkIndex", 0);

        DocumentStatsResponse stats = ingestionService.getIngestionStats();
        assertThat(stats.totalDocumentsIngested()).isEqualTo(1);
        assertThat(stats.documents()).containsExactly("policy.txt");
    }

    @Test
    void ingestDocument_rejectsUnsupportedExtension() {
        MockMultipartFile binary = new MockMultipartFile(
                "file",
                "archive.exe",
                "application/octet-stream",
                new byte[]{1, 2, 3}
        );

        assertThatThrownBy(() -> ingestionService.ingestDocument(binary))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unsupported file type");
    }
}
