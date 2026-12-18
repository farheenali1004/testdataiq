package com.testdataiq.backend.ai.rag;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SimpleVectorStore;

class KnowledgeIndexerTest {

    static final String MODEL = "openai/text-embedding-3-small";
    static final Set<String> SOURCE_IDS = Set.of(
            "testdataiq-supported-fields-v1",
            "testdataiq-validation-operators-v1",
            "testdataiq-boundary-testing-v1",
            "testdataiq-scenario-generation-v1");

    @TempDir
    Path dir;

    private Path index() {
        return dir.resolve("index").resolve("knowledge-index.json");
    }

    private Path docs() {
        return dir.resolve("docs");
    }

    private KnowledgeIndexer indexer(FakeEmbeddingModel fake, String model, String location) {
        SimpleVectorStore store = SimpleVectorStore.builder(fake).build();
        return new KnowledgeIndexer(store, fake, model, index(), false, location);
    }

    /** Copies the four real knowledge files into a temp folder so tests can change them safely. */
    private String copyKnowledgeDocuments() throws Exception {
        Path target = Files.createDirectories(docs());
        for (String name : List.of("supported-fields.md", "validation-operators.md",
                "boundary-testing.md", "scenario-generation.md")) {
            try (var in = getClass().getClassLoader().getResourceAsStream("knowledge/" + name)) {
                assertThat(in).as("classpath knowledge/" + name).isNotNull();
                Files.write(target.resolve(name), in.readAllBytes());
            }
        }
        return "file:" + target.toAbsolutePath() + "/*.md";
    }

    @Test
    void loadsAllFourClasspathDocuments() {
        FakeEmbeddingModel fake = new FakeEmbeddingModel();
        var sources = indexer(fake, MODEL, KnowledgeIndexer.DEFAULT_LOCATION).loadSources();

        assertThat(sources).hasSize(4);
        assertThat(sources).extracting(KnowledgeIndexer.Source::sourceId).containsExactlyInAnyOrderElementsOf(SOURCE_IDS);
    }

    @Test
    void chunksRetainSourceMetadata() throws Exception {
        FakeEmbeddingModel fake = new FakeEmbeddingModel();
        KnowledgeIndexer indexer = indexer(fake, MODEL, copyKnowledgeDocuments());
        indexer.ensureIndexed();

        List<Document> chunks = indexer.indexedChunks();
        assertThat(chunks).isNotEmpty();
        for (Document chunk : chunks) {
            assertThat(chunk.getMetadata()).containsKeys("sourceId", "documentName", "chunkIndex");
            assertThat(SOURCE_IDS).contains((String) chunk.getMetadata().get("sourceId"));
            assertThat((String) chunk.getMetadata().get("documentName")).endsWith(".md");
        }
        // Chunk indexes count from zero within each source document.
        for (String sourceId : SOURCE_IDS) {
            List<Integer> indexes = chunks.stream()
                    .filter(c -> sourceId.equals(c.getMetadata().get("sourceId")))
                    .map(c -> (Integer) c.getMetadata().get("chunkIndex")).toList();
            assertThat(indexes).isNotEmpty();
            assertThat(indexes).isEqualTo(java.util.stream.IntStream.range(0, indexes.size()).boxed().toList());
        }
    }

    @Test
    void buildPersistsIndexAndManifest() throws Exception {
        FakeEmbeddingModel fake = new FakeEmbeddingModel();
        KnowledgeIndexer indexer = indexer(fake, MODEL, copyKnowledgeDocuments());

        KnowledgeIndexer.Outcome outcome = indexer.ensureIndexed();

        assertThat(outcome.status()).isEqualTo(KnowledgeIndexer.Status.REBUILT);
        assertThat(outcome.documents()).isEqualTo(4);
        assertThat(outcome.chunks()).isPositive();
        assertThat(index()).exists();
        assertThat(index().resolveSibling("knowledge-index.json.manifest.json")).exists();
        assertThat(fake.calls()).isPositive();
    }

    @Test
    void compatibleIndexIsReusedWithoutEmbedding() throws Exception {
        String location = copyKnowledgeDocuments();
        indexer(new FakeEmbeddingModel(), MODEL, location).ensureIndexed();

        FakeEmbeddingModel fresh = new FakeEmbeddingModel();
        KnowledgeIndexer second = indexer(fresh, MODEL, location);
        KnowledgeIndexer.Outcome outcome = second.ensureIndexed();

        assertThat(outcome.status()).isEqualTo(KnowledgeIndexer.Status.REUSED);
        assertThat(outcome.chunks()).isPositive();
        assertThat(fresh.calls()).isZero();
    }

    @Test
    void changedDocumentTriggersReindexing() throws Exception {
        String location = copyKnowledgeDocuments();
        indexer(new FakeEmbeddingModel(), MODEL, location).ensureIndexed();

        Files.writeString(docs().resolve("boundary-testing.md"),
                Files.readString(docs().resolve("boundary-testing.md"), StandardCharsets.UTF_8) + "\nAdded line.\n",
                StandardCharsets.UTF_8);

        FakeEmbeddingModel fresh = new FakeEmbeddingModel();
        KnowledgeIndexer.Outcome outcome = indexer(fresh, MODEL, location).ensureIndexed();

        assertThat(outcome.status()).isEqualTo(KnowledgeIndexer.Status.REBUILT);
        assertThat(fresh.calls()).isPositive();
    }

    @Test
    void changedEmbeddingModelTriggersReindexing() throws Exception {
        String location = copyKnowledgeDocuments();
        indexer(new FakeEmbeddingModel(), MODEL, location).ensureIndexed();

        FakeEmbeddingModel fresh = new FakeEmbeddingModel();
        KnowledgeIndexer.Outcome outcome = indexer(fresh, "openai/another-embedding-model", location).ensureIndexed();

        assertThat(outcome.status()).isEqualTo(KnowledgeIndexer.Status.REBUILT);
        assertThat(fresh.calls()).isPositive();
    }
}
