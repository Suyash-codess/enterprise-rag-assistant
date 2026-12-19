package com.axlero.ragassistant.service;

import com.axlero.ragassistant.model.Citation;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class RagPromptServiceTest {

    private final RagPromptService promptService = new RagPromptService();

    @Test
    void buildQaPrompt_tagsSourcesAndInjectsQuestion() {
        Document doc = new Document("Core hours are 10 AM to 4 PM IST.", Map.of("source", "handbook.txt", "chunkIndex", 0));

        Prompt prompt = promptService.buildQaPrompt("What are the core hours?", List.of(doc));
        List<Citation> citations = promptService.buildCitations(List.of(doc));

        assertThat(prompt.getContents())
                .contains("[S1]")
                .contains("handbook.txt")
                .contains("What are the core hours?");
        assertThat(citations).hasSize(1);
        assertThat(citations.get(0).sourceId()).isEqualTo("S1");
        assertThat(citations.get(0).documentName()).isEqualTo("handbook.txt");
    }
}
