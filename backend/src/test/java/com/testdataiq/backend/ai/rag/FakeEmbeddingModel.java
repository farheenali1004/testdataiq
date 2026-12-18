package com.testdataiq.backend.ai.rag;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

/**
 * Deterministic embedding model for tests: no network, same input always gives the same vector.
 * Counts every embedding request so tests can prove that a reused index embeds nothing.
 */
final class FakeEmbeddingModel implements EmbeddingModel {

    static final int DIMENSIONS = 8;

    private final AtomicInteger calls = new AtomicInteger();

    int calls() {
        return calls.get();
    }

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        calls.incrementAndGet();
        List<Embedding> results = new java.util.ArrayList<>();
        List<String> texts = request.getInstructions();
        for (int i = 0; i < texts.size(); i++) {
            results.add(new Embedding(vectorFor(texts.get(i)), i));
        }
        return new EmbeddingResponse(results);
    }

    @Override
    public float[] embed(Document document) {
        return call(new EmbeddingRequest(List.of(document.getText()), null)).getResult().getOutput();
    }

    @Override
    public int dimensions() {
        return DIMENSIONS;
    }

    static float[] vectorFor(String text) {
        int hash = text.hashCode();
        float[] vector = new float[DIMENSIONS];
        for (int i = 0; i < DIMENSIONS; i++) {
            vector[i] = ((hash >>> (i * 4)) & 0xF) + 1f;
        }
        return vector;
    }
}
