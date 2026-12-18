package com.testdataiq.backend.ai.rag;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Loads the curated knowledge Markdown files, splits them into token-bounded chunks, embeds them into
 * the {@link SimpleVectorStore} and persists the result to a local JSON file.
 *
 * <p>A manifest next to the index records the embedding model, dimensions, chunk size and a digest of
 * the source documents. The index is reused only when every value matches; otherwise it is rebuilt.
 * Indexing runs at startup only when {@code testdataiq.rag.index-on-startup=true}, so ordinary startup
 * and automated tests never call the embedding API.
 */
@Component
public class KnowledgeIndexer {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeIndexer.class);

    static final String DEFAULT_LOCATION = "classpath:knowledge/*.md";
    static final int CHUNK_SIZE_TOKENS = 256;
    static final int FORMAT_VERSION = 1;

    private static final Pattern SOURCE_ID = Pattern.compile("(?m)^Source ID:\\s*(\\S+)\\s*$");
    private static final JsonMapper JSON = JsonMapper.builder().build();

    public enum Status { REBUILT, REUSED }

    public record Outcome(Status status, int documents, int chunks) {
    }

    /** Settings that decide whether an existing index is still valid. */
    record Manifest(int formatVersion, String embeddingModel, int dimensions, int chunkSizeTokens,
                    String documentsSha256, List<String> chunkIds) {

        boolean matches(String model, int dims, String digest) {
            return formatVersion == FORMAT_VERSION && embeddingModel.equals(model) && dimensions == dims
                    && chunkSizeTokens == CHUNK_SIZE_TOKENS && documentsSha256.equals(digest);
        }
    }

    private final SimpleVectorStore store;
    private final EmbeddingModel embeddingModel;
    private final String embeddingModelId;
    private final Path indexFile;
    private final Path manifestFile;
    private final boolean indexOnStartup;
    private final String locationPattern;
    private final ResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();

    private List<String> indexedIds = List.of();
    private List<Document> indexedChunks = List.of();

    @Autowired
    KnowledgeIndexer(SimpleVectorStore store,
                     EmbeddingModel embeddingModel,
                     @Value("${spring.ai.openai.embedding.options.model}") String embeddingModelId,
                     @Value("${testdataiq.rag.index-path:data/rag/knowledge-index.json}") String indexPath,
                     @Value("${testdataiq.rag.index-on-startup:false}") boolean indexOnStartup) {
        this(store, embeddingModel, embeddingModelId, Path.of(indexPath), indexOnStartup, DEFAULT_LOCATION);
    }

    /** Package-private: lets tests choose the source location and index file. */
    KnowledgeIndexer(SimpleVectorStore store, EmbeddingModel embeddingModel, String embeddingModelId,
                     Path indexFile, boolean indexOnStartup, String locationPattern) {
        this.store = store;
        this.embeddingModel = embeddingModel;
        this.embeddingModelId = embeddingModelId;
        this.indexFile = indexFile;
        this.manifestFile = indexFile.resolveSibling(indexFile.getFileName() + ".manifest.json");
        this.indexOnStartup = indexOnStartup;
        this.locationPattern = locationPattern;
    }

    @EventListener(ApplicationReadyEvent.class)
    void indexOnStartup() {
        if (!indexOnStartup) {
            return;
        }
        try {
            Outcome outcome = ensureIndexed();
            log.info("Knowledge index {}: {} documents, {} chunks", outcome.status(), outcome.documents(),
                    outcome.chunks());
        } catch (RuntimeException e) {
            // The knowledge index is optional for requirement analysis; never block startup on it.
            log.warn("Knowledge index was not built at startup: {}", e.getMessage());
        }
    }

    /** Reuses a compatible persisted index, or rebuilds and persists it. Idempotent. */
    public synchronized Outcome ensureIndexed() {
        List<Source> sources = loadSources();
        String digest = digest(sources);
        int dims = embeddingModel.dimensions();

        Manifest existing = readManifest();
        if (existing != null && existing.matches(embeddingModelId, dims, digest) && Files.isRegularFile(indexFile)) {
            clearStore();
            store.load(indexFile.toFile());
            indexedIds = List.copyOf(existing.chunkIds());
            indexedChunks = List.of();
            return new Outcome(Status.REUSED, sources.size(), indexedIds.size());
        }

        List<Document> chunks = toChunks(sources);
        clearStore();
        store.add(chunks);
        indexedIds = chunks.stream().map(Document::getId).toList();
        indexedChunks = List.copyOf(chunks);
        persist(new Manifest(FORMAT_VERSION, embeddingModelId, dims, CHUNK_SIZE_TOKENS, digest, indexedIds));
        return new Outcome(Status.REBUILT, sources.size(), chunks.size());
    }

    /** True once this process has built or loaded the index. */
    public synchronized boolean isIndexed() {
        return !indexedIds.isEmpty();
    }

    /** Chunks produced by the most recent rebuild in this process (empty after a reuse). */
    List<Document> indexedChunks() {
        return indexedChunks;
    }

    int indexedChunkCount() {
        return indexedIds.size();
    }

    // ---- Loading -------------------------------------------------------------------

    record Source(String sourceId, String documentName, String content) {
    }

    List<Source> loadSources() {
        Resource[] resources;
        try {
            resources = resolver.getResources(locationPattern);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read knowledge documents from " + locationPattern, e);
        }
        List<Source> sources = new ArrayList<>();
        for (Resource resource : resources) {
            String name = resource.getFilename();
            String content = read(resource);
            Matcher matcher = SOURCE_ID.matcher(content);
            if (!matcher.find()) {
                throw new IllegalStateException("Knowledge document " + name + " has no 'Source ID:' line");
            }
            sources.add(new Source(matcher.group(1), name, content));
        }
        sources.sort((a, b) -> a.documentName().compareTo(b.documentName()));
        if (sources.isEmpty()) {
            throw new IllegalStateException("No knowledge documents found at " + locationPattern);
        }
        return sources;
    }

    private static String read(Resource resource) {
        try {
            return resource.getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read knowledge document " + resource.getDescription(), e);
        }
    }

    // ---- Chunking ------------------------------------------------------------------

    List<Document> toChunks(List<Source> sources) {
        List<Document> whole = new ArrayList<>();
        for (Source source : sources) {
            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("sourceId", source.sourceId());
            metadata.put("documentName", source.documentName());
            whole.add(new Document(source.content(), metadata));
        }
        TokenTextSplitter splitter = TokenTextSplitter.builder().withChunkSize(CHUNK_SIZE_TOKENS).build();
        Map<String, Integer> nextIndex = new LinkedHashMap<>();
        List<Document> chunks = new ArrayList<>();
        for (Document piece : splitter.apply(whole)) {
            String sourceId = String.valueOf(piece.getMetadata().get("sourceId"));
            String documentName = String.valueOf(piece.getMetadata().get("documentName"));
            int chunkIndex = nextIndex.merge(sourceId, 1, Integer::sum) - 1;
            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("sourceId", sourceId);
            metadata.put("documentName", documentName);
            metadata.put("chunkIndex", chunkIndex);
            chunks.add(new Document(piece.getText(), metadata));
        }
        return chunks;
    }

    // ---- Persistence ---------------------------------------------------------------

    private void clearStore() {
        if (!indexedIds.isEmpty()) {
            store.delete(indexedIds);
            indexedIds = List.of();
        }
    }

    private void persist(Manifest manifest) {
        try {
            Files.createDirectories(indexFile.toAbsolutePath().getParent());
            Path tmpIndex = indexFile.resolveSibling(indexFile.getFileName() + ".tmp");
            store.save(tmpIndex.toFile());
            move(tmpIndex, indexFile);
            Path tmpManifest = manifestFile.resolveSibling(manifestFile.getFileName() + ".tmp");
            Files.writeString(tmpManifest, JSON.writeValueAsString(manifest), StandardCharsets.UTF_8);
            move(tmpManifest, manifestFile);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot persist knowledge index to " + indexFile, e);
        }
    }

    private static void move(Path from, Path to) throws IOException {
        try {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException atomicUnsupported) {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private Manifest readManifest() {
        if (!Files.isRegularFile(manifestFile)) {
            return null;
        }
        try {
            return JSON.readValue(Files.readString(manifestFile, StandardCharsets.UTF_8), Manifest.class);
        } catch (IOException | RuntimeException e) {
            log.warn("Ignoring unreadable knowledge index manifest; the index will be rebuilt");
            return null;
        }
    }

    static String digest(List<Source> sources) {
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            for (Source s : sources) {
                sha.update((s.sourceId() + "\n" + s.documentName() + "\n" + s.content() + "\u0000")
                        .getBytes(StandardCharsets.UTF_8));
            }
            return HexFormat.of().formatHex(sha.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }
}
