package com.axlero.ragassistant.controller;

import com.axlero.ragassistant.model.ChatRequest;
import com.axlero.ragassistant.model.ChatResponse;
import com.axlero.ragassistant.service.RagService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/chat")
@Tag(name = "RAG Chat & Structured Output", description = "Week 3 & 4 Deliverables: Grounded Q&A, Structured Java Record Outputs, and SSE Streaming")
public class ChatController {

    private static final Logger logger = LoggerFactory.getLogger(ChatController.class);
    private final RagService ragService;

    public ChatController(RagService ragService) {
        this.ragService = ragService;
    }

    @PostMapping("/ask")
    @Operation(summary = "Week 3 Deliverable: Plain grounded RAG Q&A via PromptTemplate and ChatClient")
    public ResponseEntity<Map<String, String>> askQuestion(@Valid @RequestBody ChatRequest request) {
        logger.info("Received RAG query: {}", request.question());
        String answer = ragService.askQuestion(request.question());
        return ResponseEntity.ok(Map.of(
                "question", request.question(),
                "answer", answer
        ));
    }

    @PostMapping("/structured")
    @Operation(summary = "Week 4 Deliverable: Structured Java Record output mapped via BeanOutputConverter")
    public ResponseEntity<ChatResponse> askQuestionStructured(@Valid @RequestBody ChatRequest request) {
        logger.info("Received Structured RAG query: {}", request.question());
        return ResponseEntity.ok(ragService.askQuestionStructured(request.question()));
    }
}
