package com.testdataiq.backend.ai.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SimpleVectorStore;

class KnowledgeRetrieverTest {

    static final String MODEL = "openai/text-embedding-3-small";
    static final Set<String> SOURCE_IDS = Set.of(
            "testdataiq-supported-fields-v1",
            "testdataiq-validation-operators-v1",
            "testdataiq-boundary-testing-v1",
            "testdataiq-scenario-generation-v1");

    @TempDir
    Path dir;

    private record Setup(FakeEmbeddingModel fake, KnowledgeIndexer indexer, SimpleVectorStore store) {
    }

    private Setup setup() {
        FakeEmbeddingModel fake = new FakeEmbeddingModel();
        SimpleVectorStore store = SimpleVectorStore.builder(fake).build();
        KnowledgeIndexer indexer = new KnowledgeIndexer(store, fake, MODEL, dir.resolve("knowledge-index.json"), false,
                KnowledgeIndexer.DEFAULT_LOCATION);
        return new Setup(fake, indexer, store);
    }

    private static KnowledgeRetriever retriever(Setup s, int topK, double minSimilarity) {
        return new KnowledgeRetriever(s.store(), s.indexer(), topK, minSimilarity);
    }

    @Test
    void relevantChunkIsRetrievedFirstWhenQueryMatchesItsText() {
        Setup s = setup();
        s.indexer().ensureIndexed();
        Document target = s.indexer().indexedChunks().get(3);

        KnowledgeRetriever.Result result = retriever(s, 3, 0.3).retrieve(target.getText());

        assertThat(result.status()).isEqualTo(KnowledgeRetriever.Status.RETRIEVED);
        KnowledgeRetriever.Chunk top = result.chunks().get(0);
        assertThat(top.sourceId()).isEqualTo(target.getMetadata().get("sourceId"));
        assertThat(top.chunkIndex()).isEqualTo(target.getMetadata().get("chunkIndex"));
        assertThat(top.similarityScore()).isGreaterThan(0.99);
    }

    @Test
    void topKLimitIsRespected() {
        Setup s = setup();
        s.indexer().ensureIndexed();

        // A threshold of 0 accepts every chunk, so only topK limits the result size.
        KnowledgeRetriever.Result result = retriever(s, 2, 0.0).retrieve("customer age rules");

        assertThat(result.status()).isEqualTo(KnowledgeRetriever.Status.RETRIEVED);
        assertThat(result.chunks()).hasSize(2);
        assertThat(retriever(s, 1, 0.0).retrieve("customer age rules").chunks()).hasSize(1);
    }

    @Test
    void metadataIsPreservedAndExcerptsAreBounded() {
        Setup s = setup();
        s.indexer().ensureIndexed();

        KnowledgeRetriever.Result result = retriever(s, 8, 0.0).retrieve("minimum age and email format");

        assertThat(result.chunks()).isNotEmpty();
        for (KnowledgeRetriever.Chunk chunk : result.chunks()) {
            assertThat(SOURCE_IDS).contains(chunk.sourceId());
            assertThat(chunk.documentName()).endsWith(".md");
            assertThat(chunk.chunkIndex()).isGreaterThanOrEqualTo(0);
            assertThat(chunk.excerpt()).isNotBlank();
            assertThat(chunk.excerpt().length()).isLessThanOrEqualTo(KnowledgeRetriever.MAX_EXCERPT_CHARS);
        }
    }

    @Test
    void emptyOrBlankQueryReturnsEmptyStatusWithoutEmbedding() {
        Setup s = setup();
        s.indexer().ensureIndexed();
        int before = s.fake().calls();

        assertThat(retriever(s, 3, 0.3).retrieve(null).status()).isEqualTo(KnowledgeRetriever.Status.EMPTY_QUERY);
        assertThat(retriever(s, 3, 0.3).retrieve("   ").status()).isEqualTo(KnowledgeRetriever.Status.EMPTY_QUERY);
        assertThat(s.fake().calls()).isEqualTo(before);
    }

    @Test
    void noMatchingChunksReturnsNoMatchesStatus() {
        Setup s = setup();
        s.indexer().ensureIndexed();

        // Identical vectors are the only way to reach this threshold with the fake model.
        KnowledgeRetriever.Result result = retriever(s, 3, 0.999999).retrieve("completely unrelated zebra recipe");

        assertThat(result.status()).isEqualTo(KnowledgeRetriever.Status.NO_MATCHES);
        assertThat(result.chunks()).isEmpty();
    }

    @Test
    void unavailableIndexReturnsExplicitStatusWithoutEmbedding() {
        Setup s = setup(); // never indexed
        KnowledgeRetriever.Result result = retriever(s, 3, 0.3).retrieve("customer age rules");

        assertThat(result.status()).isEqualTo(KnowledgeRetriever.Status.INDEX_UNAVAILABLE);
        assertThat(result.chunks()).isEmpty();
        assertThat(s.fake().calls()).isZero();
    }

    @Test
    void reusedIndexIsRetrievableWithoutReembedding() {
        Setup first = setup();
        first.indexer().ensureIndexed();

        // Same index file, new process-like state: the store is empty until the index is loaded.
        FakeEmbeddingModel fresh = new FakeEmbeddingModel();
        SimpleVectorStore freshStore = SimpleVectorStore.builder(fresh).build();
        KnowledgeIndexer reloaded = new KnowledgeIndexer(freshStore, fresh, MODEL,
                dir.resolve("knowledge-index.json"), false, KnowledgeIndexer.DEFAULT_LOCATION);
        assertThat(reloaded.ensureIndexed().status()).isEqualTo(KnowledgeIndexer.Status.REUSED);

        KnowledgeRetriever.Result result = new KnowledgeRetriever(freshStore, reloaded, 3, 0.0)
                .retrieve("customer age rules");

        assertThat(result.status()).isEqualTo(KnowledgeRetriever.Status.RETRIEVED);
        assertThat(result.chunks()).hasSize(3);
    }

    @Test
    void invalidConfigurationIsRejected() {
        Setup s = setup();
        assertThatThrownBy(() -> new KnowledgeRetriever(s.store(), s.indexer(), 0, 0.3))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new KnowledgeRetriever(s.store(), s.indexer(), 21, 0.3))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new KnowledgeRetriever(s.store(), s.indexer(), 3, 1.5))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void excerptIsCollapsedAndCutAtWordBoundary() {
        String longText = "word ".repeat(200);
        String excerpt = KnowledgeRetriever.excerpt(longText);

        assertThat(excerpt).endsWith("...");
        assertThat(excerpt.length()).isLessThanOrEqualTo(KnowledgeRetriever.MAX_EXCERPT_CHARS);
        assertThat(excerpt).doesNotContain("  ");
        assertThat(List.of(KnowledgeRetriever.excerpt("short  text\n here"))).containsExactly("short text here");
    }
}
