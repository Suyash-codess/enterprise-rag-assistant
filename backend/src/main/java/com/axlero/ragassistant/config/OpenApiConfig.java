package com.axlero.ragassistant.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI enterpriseRagOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Axlero Enterprise RAG Document Assistant API")
                        .description("Spring AI Retrieval-Augmented Generation platform with ETL ingestion, Vector Search, Structured POJO Outputs, and SSE Streaming.")
                        .version("v1.0.0")
                        .contact(new Contact().name("Suyash Tiwari")));
    }
}
