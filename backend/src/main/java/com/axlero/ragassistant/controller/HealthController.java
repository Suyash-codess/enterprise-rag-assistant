package com.axlero.ragassistant.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;

@RestController
@Tag(name = "Health & AI Diagnostics", description = "System health, active AI mode, and Week 1 ChatClient connectivity check")
public class HealthController {

    private static final Logger logger = LoggerFactory.getLogger(HealthController.class);
    private final ChatClient chatClient;

    @Value("${app.ai.mode:live}")
    private String aiMode;

    @Value("${app.rag.vector-store-type:simple}")
    private String vectorStoreType;

    @Value("${spring.ai.openai.chat.options.model:llama3.2}")
    private String chatModelName;

    public HealthController(ChatClient chatClient) {
        this.chatClient = chatClient;
    }

    @GetMapping("/api/health")
    @Operation(summary = "Check backend health, active AI mode, and VectorStore type")
    public ResponseEntity<Map<String, Object>> healthCheck() {
        return ResponseEntity.ok(Map.of(
                "status", "UP",
                "service", "Axlero Enterprise RAG Assistant",
                "aiMode", aiMode,
                "chatModel", "demo".equalsIgnoreCase(aiMode) ? "local-grounded-demo" : chatModelName,
                "vectorStore", vectorStoreType,
                "timestamp", Instant.now().toString()
        ));
    }

    @GetMapping("/api/ai/test")
    @Operation(summary = "Week 1 Deliverable: Verify Spring AI ChatClient connectivity")
    public ResponseEntity<Map<String, Object>> testLlmConnection(
            @RequestParam(defaultValue = "Hello! Please confirm you are connected and ready.") String prompt) {
        logger.info("Verifying ChatClient connectivity with prompt: {}", prompt);
        try {
            String response = chatClient.prompt()
                    .user(prompt)
                    .call()
                    .content();

            return ResponseEntity.ok(Map.of(
                    "status", "SUCCESS",
                    "aiMode", aiMode,
                    "prompt", prompt,
                    "response", response,
                    "timestamp", Instant.now().toString()
            ));
        } catch (Exception e) {
            logger.error("Failed to communicate with LLM: {}", e.getMessage(), e);
            return ResponseEntity.status(502).body(Map.of(
                    "status", "ERROR",
                    "message", "Failed to communicate with LLM. Configure Gemini/Ollama or run with '--spring.profiles.active=demo'.",
                    "details", e.getMessage() != null ? e.getMessage() : "Unknown error"
            ));
        }
    }
}
