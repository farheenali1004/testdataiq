package com.testdataiq.backend.ai.rag;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Local, in-memory vector store for the RAG knowledge base. No document is indexed here;
 * indexing and retrieval are added in later milestones.
 */
@Configuration
class RagConfiguration {

    @Bean
    SimpleVectorStore simpleVectorStore(EmbeddingModel embeddingModel) {
        return SimpleVectorStore.builder(embeddingModel).build();
    }
}
