package com.axlero.ragassistant.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.File;

@Configuration
@ConditionalOnProperty(name = "app.rag.vector-store-type", havingValue = "simple", matchIfMissing = true)
public class VectorStoreConfig {

    private static final Logger logger = LoggerFactory.getLogger(VectorStoreConfig.class);

    @Value("${app.rag.simple-store-file:./vectorstore.json}")
    private String simpleStoreFile;

    @Bean
    @ConditionalOnMissingBean(VectorStore.class)
    public VectorStore vectorStore(EmbeddingModel embeddingModel) {
        logger.info("Initializing SimpleVectorStore with persistence file: {}", simpleStoreFile);
        SimpleVectorStore vectorStore = SimpleVectorStore.builder(embeddingModel).build();

        File file = new File(simpleStoreFile);
        if (file.exists() && file.length() > 0) {
            try {
                vectorStore.load(file);
                logger.info("Loaded existing vector embeddings from {}", simpleStoreFile);
            } catch (Exception e) {
                logger.warn("Could not load existing vector store file; starting fresh. Cause: {}", e.getMessage());
            }
        }
        return vectorStore;
    }
}
