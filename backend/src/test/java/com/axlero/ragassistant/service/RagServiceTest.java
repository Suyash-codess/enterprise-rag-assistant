package com.axlero.ragassistant.service;

import com.axlero.ragassistant.model.ChatResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class RagServiceTest {

    private VectorStore vectorStore;
    private ChatClient chatClient;
    private RagService ragService;

    @BeforeEach
    void setUp() {
        vectorStore = mock(VectorStore.class);
        chatClient = mock(ChatClient.class, Answers.RETURNS_DEEP_STUBS);
        ragService = new RagService(
                vectorStore,
                chatClient,
                new RagPromptService(),
                new CitationIntegrityService()
        );
    }

    @Test
    void askQuestionStructured_whenNoContext_preventsHallucination() {
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of());

        ChatResponse response = ragService.askQuestionStructured("What is the secret bonus?");

        assertThat(response.foundInContext()).isFalse();
        assertThat(response.citations()).isEmpty();
        assertThat(response.citationIntegrity().status()).isEqualTo("NO_CONTEXT");
        verifyNoInteractions(chatClient);
    }

    @Test
    void askQuestionStructured_mapsBeanOutputAndValidatesCitationIntegrity() {
        Document doc = new Document(
                "Interns are permitted up to 2 excused medical leave days per month.",
                Map.of("source", "Axlero_Policy.txt", "chunkIndex", 1)
        );
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(doc));

        String jsonPayload = """
                {
                  "answer": "Interns are allowed up to 2 excused medical leave days per month [S1].",
                  "citedSourceIds": ["S1"],
                  "foundInContext": true,
                  "confidenceScore": 0.94
                }
                """;
        when(chatClient.prompt(any(Prompt.class)).call().content()).thenReturn(jsonPayload);

        ChatResponse response = ragService.askQuestionStructured("How many medical leave days do interns get?");

        assertThat(response.foundInContext()).isTrue();
        assertThat(response.confidenceScore()).isEqualTo(0.94);
        assertThat(response.citations()).hasSize(1);
        assertThat(response.citations().get(0).sourceId()).isEqualTo("S1");
        assertThat(response.citations().get(0).documentName()).isEqualTo("Axlero_Policy.txt");
        assertThat(response.citationIntegrity().isValid()).isTrue();
    }

    @Test
    void streamQuestion_invokesChatClientStream() {
        Document doc = new Document(
                "Core collaboration hours are 10 AM to 4 PM IST.",
                Map.of("source", "Axlero_Policy.txt", "chunkIndex", 0)
        );
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(doc));

        ChatClient.ChatClientRequestSpec requestSpec = mock(ChatClient.ChatClientRequestSpec.class);
        ChatClient.StreamResponseSpec streamSpec = mock(ChatClient.StreamResponseSpec.class);
        when(chatClient.prompt(any(Prompt.class))).thenReturn(requestSpec);
        when(requestSpec.stream()).thenReturn(streamSpec);
        when(streamSpec.content()).thenReturn(Flux.just("Core hours ", "are 10 AM to 4 PM IST [S1]."));

        SseEmitter emitter = ragService.streamQuestion("What are core hours?");

        assertThat(emitter).isNotNull();
        org.mockito.Mockito.verify(streamSpec).content();
    }

    @Test
    void retrieveRelevantDocuments_rejectsBlankQuestion() {
        assertThatThrownBy(() -> ragService.retrieveRelevantDocuments("   "))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
