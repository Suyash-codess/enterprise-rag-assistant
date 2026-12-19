package com.axlero.ragassistant.controller;

import com.axlero.ragassistant.model.ChatResponse;
import com.axlero.ragassistant.model.Citation;
import com.axlero.ragassistant.model.CitationIntegrity;
import com.axlero.ragassistant.model.DocumentStatsResponse;
import com.axlero.ragassistant.model.DocumentUploadResponse;
import com.axlero.ragassistant.service.DocumentIngestionService;
import com.axlero.ragassistant.service.RagService;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {HealthController.class, DocumentController.class, ChatController.class})
class ApiControllersTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ChatClient chatClient;

    @MockitoBean
    private DocumentIngestionService ingestionService;

    @MockitoBean
    private RagService ragService;

    @Test
    void healthEndpoint_returnsUpWithMetadata() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void uploadAndStatsEndpoints_workCleanly() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "policy.txt",
                "text/plain",
                "Sample policy".getBytes(StandardCharsets.UTF_8)
        );
        when(ingestionService.ingestDocument(any()))
                .thenReturn(DocumentUploadResponse.success("policy.txt", "text/plain", 13L, 1));
        when(ingestionService.getIngestionStats())
                .thenReturn(new DocumentStatsResponse(1, 1, List.of("policy.txt"), List.of()));

        mockMvc.perform(multipart("/api/documents/upload").file(file))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fileName").value("policy.txt"))
                .andExpect(jsonPath("$.chunksCreated").value(1));

        mockMvc.perform(get("/api/documents/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalDocumentsIngested").value(1));
    }

    @Test
    void structuredChat_validatesBlankAndReturnsPojo() throws Exception {
        mockMvc.perform(post("/api/chat/structured")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"   \"}"))
                .andExpect(status().isBadRequest());

        ChatResponse response = new ChatResponse(
                "Core hours are 10 AM to 4 PM IST [S1].",
                List.of(new Citation("S1", "policy.txt", 0, "Core hours are 10 AM to 4 PM IST.")),
                true,
                0.95,
                new CitationIntegrity("VALID", 1, List.of("S1"), List.of()),
                Instant.now()
        );
        when(ragService.askQuestionStructured("What are core hours?")).thenReturn(response);

        mockMvc.perform(post("/api/chat/structured")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"What are core hours?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.foundInContext").value(true))
                .andExpect(jsonPath("$.citations[0].sourceId").value("S1"))
                .andExpect(jsonPath("$.citationIntegrity.status").value("VALID"));
    }
}
