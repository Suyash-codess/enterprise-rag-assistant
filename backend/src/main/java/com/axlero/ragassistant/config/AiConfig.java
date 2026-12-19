package com.axlero.ragassistant.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AiConfig {

    @Bean
    public ChatClient chatClient(ChatClient.Builder builder) {
        return builder
                .defaultSystem("You are Axlero's Enterprise AI Document Assistant. Answer strictly from retrieved corporate documents with verified citations.")
                .build();
    }
}
