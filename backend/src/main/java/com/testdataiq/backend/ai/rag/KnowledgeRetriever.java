package com.testdataiq.backend.ai.rag;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Semantic search over the indexed knowledge chunks. Every call returns an explicit {@link Status};
 * an unavailable index or a failed query embedding is never reported as an empty list.
 */
@Component
public class KnowledgeRetriever {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeRetriever.class);

    static final int DEFAULT_TOP_K = 3;
    static final double DEFAULT_MIN_SIMILARITY = 0.3;
    static final int MAX_TOP_K = 20;
    static final int MAX_QUERY_CHARS = 4_000;
    static final int MAX_EXCERPT_CHARS = 400;

    public enum Status { RETRIEVED, NO_MATCHES, EMPTY_QUERY, INDEX_UNAVAILABLE, RETRIEVAL_FAILED }

    /** One retrieved chunk with the source attribution needed for prompts and results. */
    public record Chunk(String sourceId, String documentName, int chunkIndex, Double similarityScore, String excerpt) {
    }

    public record Result(Status status, List<Chunk> chunks, String message) {
        public Result {
            chunks = List.copyOf(chunks);
        }
    }

    private final SimpleVectorStore store;
    private final KnowledgeIndexer indexer;
    private final int topK;
    private final double minSimilarity;

    @Autowired
    KnowledgeRetriever(SimpleVectorStore store, KnowledgeIndexer indexer,
                       @Value("${testdataiq.rag.top-k:3}") int topK,
                       @Value("${testdataiq.rag.min-similarity:0.3}") double minSimilarity) {
        this.store = store;
        this.indexer = indexer;
        if (topK < 1 || topK > MAX_TOP_K) {
            throw new IllegalArgumentException("testdataiq.rag.top-k must be between 1 and " + MAX_TOP_K);
        }
        if (minSimilarity < -1.0 || minSimilarity > 1.0) {
            throw new IllegalArgumentException("testdataiq.rag.min-similarity must be between -1 and 1");
        }
        this.topK = topK;
        this.minSimilarity = minSimilarity;
    }

    public int topK() {
        return topK;
    }

    public double minSimilarity() {
        return minSimilarity;
    }

    public Result retrieve(String query) {
        if (query == null || query.isBlank()) {
            return new Result(Status.EMPTY_QUERY, List.of(), "The query is empty; nothing was retrieved.");
        }
        if (!indexer.isIndexed()) {
            return new Result(Status.INDEX_UNAVAILABLE, List.of(),
                    "The knowledge index is not loaded. Start the backend with RAG_INDEX_ON_STARTUP=true to build "
                            + "or load it.");
        }
        String text = query.strip();
        if (text.length() > MAX_QUERY_CHARS) {
            text = text.substring(0, MAX_QUERY_CHARS);
        }

        List<Document> found;
        try {
            found = store.similaritySearch(SearchRequest.builder()
                    .query(text)
                    .topK(topK)
                    .similarityThreshold(minSimilarity)
                    .build());
        } catch (RuntimeException e) {
            log.warn("Knowledge retrieval failed: {}", e.getClass().getSimpleName());
            return new Result(Status.RETRIEVAL_FAILED, List.of(),
                    "The query could not be embedded, so knowledge retrieval did not run.");
        }

        if (found == null || found.isEmpty()) {
            return new Result(Status.NO_MATCHES, List.of(),
                    "No knowledge chunk met the minimum similarity of " + minSimilarity + ".");
        }
        List<Chunk> chunks = found.stream().map(KnowledgeRetriever::toChunk).toList();
        return new Result(Status.RETRIEVED, chunks, chunks.size() + " chunk(s) retrieved.");
    }

    private static Chunk toChunk(Document doc) {
        return new Chunk(
                String.valueOf(doc.getMetadata().get("sourceId")),
                String.valueOf(doc.getMetadata().get("documentName")),
                ((Number) doc.getMetadata().get("chunkIndex")).intValue(),
                doc.getScore(),
                excerpt(doc.getText()));
    }

    /** Collapses whitespace and cuts long text at a word boundary, so prompts stay bounded. */
    static String excerpt(String text) {
        String flat = text == null ? "" : text.replaceAll("\\s+", " ").strip();
        if (flat.length() <= MAX_EXCERPT_CHARS) {
            return flat;
        }
        int cut = flat.lastIndexOf(' ', MAX_EXCERPT_CHARS - 3);
        if (cut <= 0) {
            cut = MAX_EXCERPT_CHARS - 3;
        }
        return flat.substring(0, cut) + "...";
    }
}
