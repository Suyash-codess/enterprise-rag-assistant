package com.axlero.ragassistant;

import com.axlero.ragassistant.model.ChatResponse;
import com.axlero.ragassistant.model.DocumentUploadResponse;
import com.axlero.ragassistant.service.DocumentIngestionService;
import com.axlero.ragassistant.service.RagService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("demo")
class RagDemoEndToEndIntegrationTest {

    private static Path tempDir;

    @DynamicPropertySource
    static void registerTempStorePaths(DynamicPropertyRegistry registry) throws Exception {
        tempDir = Files.createTempDirectory("axlero-rag-e2e");
        registry.add("app.rag.simple-store-file", () -> tempDir.resolve("vectorstore.json").toString());
        registry.add("app.rag.manifest-file", () -> tempDir.resolve("manifest.json").toString());
    }

    @Autowired
    private DocumentIngestionService ingestionService;

    @Autowired
    private RagService ragService;

    @Test
    void fullEtlAndStructuredRagPipelineWorksEndToEnd() throws Exception {
        String policyText = """
                AXLERO LEAVE POLICY
                All interns are permitted up to 2 excused medical leave days per month with valid documentation.
                Core collaboration hours are 10:00 AM to 4:00 PM IST, Monday through Friday.
                """;
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "Axlero_Leave_Policy.txt",
                "text/plain",
                policyText.getBytes(StandardCharsets.UTF_8)
        );

        DocumentUploadResponse upload = ingestionService.ingestDocument(file);
        assertThat(upload.chunksCreated()).isGreaterThan(0);

        ChatResponse response = ragService.askQuestionStructured("How many medical leave days do interns get?");

        assertThat(response.foundInContext()).isTrue();
        assertThat(response.answer()).contains("2 excused medical leave days");
        assertThat(response.citations()).isNotEmpty();
        assertThat(response.citations().get(0).documentName()).isEqualTo("Axlero_Leave_Policy.txt");
        assertThat(response.citationIntegrity().isValid()).isTrue();
    }
}
