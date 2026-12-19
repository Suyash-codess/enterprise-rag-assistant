package com.axlero.ragassistant.model;

import jakarta.validation.constraints.NotBlank;

public record ChatRequest(
        @NotBlank(message = "Question cannot be blank")
        String question,
        String conversationId
) {
    public ChatRequest(String question) {
        this(question, null);
    }
}
