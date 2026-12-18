# TestDataIQ - RAG Architecture

Written for: capstone reviewers and engineers changing the requirement analysis.

This document describes the retrieval-augmented generation (RAG) feature as implemented in
`backend/src/main/java/com/testdataiq/backend/ai/rag/` and its use in
`backend/src/main/java/com/testdataiq/backend/ai/RequirementAnalyzer.java`. Every statement was checked against
the source code, the test sources, the generated index manifest, or the Spring AI 2.0.1 library. Items that were
not verified by running the code are marked as such in section 11 and section 12.

## Purpose

When a user describes requirements in plain language, the LLM must turn them into validation rules. RAG adds a
small amount of reference text about the product's own vocabulary (fields, operators, boundary testing, scenario
categories) to the prompt. The reference text helps the model understand terms. It does not change what is valid:
the schema returned by the MCP tool `get_supported_schema` stays authoritative, and Java validates every rule.

## Architecture

```mermaid
flowchart LR
    subgraph Startup["Startup (only when RAG_INDEX_ON_STARTUP=true)"]
        D[("4 Markdown files<br/>classpath:knowledge/*.md")] --> L[KnowledgeIndexer<br/>loadSources]
        L --> C[TokenTextSplitter<br/>256 tokens]
        C --> E1[EmbeddingModel<br/>OpenRouter]
        E1 --> S[(SimpleVectorStore<br/>in memory)]
        S --> P[(knowledge-index.json<br/>+ manifest.json)]
    end

    subgraph Request["POST /api/analysis/requirements"]
        R[Requirements text] --> Q[KnowledgeRetriever<br/>similaritySearch topK, threshold]
        Q --> E2[EmbeddingModel<br/>embeds the query]
        E2 --> S
        S --> Q
        Q --> A[RequirementAnalyzer<br/>boundedReference, escapeTags]
        A --> PR["Prompt: requirements in &lt;requirements&gt;,<br/>sources in &lt;reference_context&gt;"]
        PR --> LLM[Chat model + MCP tools]
        LLM --> V[Java validation<br/>RuleParser, RuleSet]
        V --> RES["Response: rag status + sources"]
    end

    P -. reused at startup if manifest matches .-> S
```

## 1. Knowledge base

The corpus is four curated Markdown files in `backend/src/main/resources/knowledge/`. They are loaded from the
classpath pattern `classpath:knowledge/*.md` (`KnowledgeIndexer.DEFAULT_LOCATION`).

| File | Source ID (`Source ID:` line) | Content |
|------|-------------------------------|---------|
| `supported-fields.md` | `testdataiq-supported-fields-v1` | The six supported fields, their types, and their operators |
| `validation-operators.md` | `testdataiq-validation-operators-v1` | The nine operators and what each checks |
| `boundary-testing.md` | `testdataiq-boundary-testing-v1` | Positive, negative and boundary test design |
| `scenario-generation.md` | `testdataiq-scenario-generation-v1` | Categories (POSITIVE, NEGATIVE, BOUNDARY) and coverage planning |

Each file must contain a line matching `Source ID: <id>`. Loading fails with an error if one is missing, and
loading also fails if no file is found. Each file's header names the Java source file it was derived from, so
the content can be checked against the code.

## 2. Document chunking

- Each document is split with Spring AI's `TokenTextSplitter` using a chunk size of **256 tokens**
  (`KnowledgeIndexer.CHUNK_SIZE_TOKENS`). The other splitter settings are library defaults.
- Each chunk keeps its document's metadata: `sourceId`, `documentName`, and a `chunkIndex` that counts from 0
  within each document.
- A chunk's text is what gets embedded and what is shown to the model (after whitespace collapse and a
  400-character excerpt limit, `KnowledgeRetriever.MAX_EXCERPT_CHARS`).

The index manifest on disk currently records **11 chunks** in total for the four documents (see section 10).

## 3. Embedding model (OpenRouter)

- Embeddings use the same OpenRouter, OpenAI-compatible endpoint and API key as chat
  (`spring.ai.openai.embedding.base-url=https://openrouter.ai/api/v1`).
- Default model: `openai/text-embedding-3-small`, set by `EMBEDDING_MODEL`
  (`application.properties`). The model id is also checked against the persisted index (section 10).
- The manifest records **1536** dimensions for the default model.
- Creating the embedding bean makes no API call. Calls happen only during indexing (startup, when enabled)
  and during retrieval (per analysis, when the index is loaded).

## 4. Spring AI SimpleVectorStore

- `RagConfiguration` creates one `SimpleVectorStore` bean built on the `EmbeddingModel` bean
  (`SimpleVectorStore.builder(embeddingModel).build()`).
- The store is **in memory**. It is a plain Java collection of documents and vectors, with no database.
- It is saved and loaded as a JSON file with `store.save(file)` and `store.load(file)`.
- Similarity search goes through `similaritySearch(SearchRequest)`. The compiled library contains a cosine
  similarity calculation (`SimpleVectorStore$EmbeddingMath`), and the store's default metric appears to be cosine.
  This is inferred from the compiled class; it was not confirmed by a test in this repository (see section 12).

## 5. Semantic similarity retrieval

`KnowledgeRetriever.retrieve(query)`:

1. Returns `EMPTY_QUERY` for a null or blank query, without any embedding call.
2. Returns `INDEX_UNAVAILABLE` if `KnowledgeIndexer.isIndexed()` is false, without any embedding call.
3. Truncates the query to 4,000 characters (`MAX_QUERY_CHARS`) and runs the similarity search. The query is
   the user's requirements text. The store embeds it with the same model used for the chunks.
4. Returns `RETRIEVAL_FAILED` if the search throws. This is never reported as an empty result.
5. Returns `NO_MATCHES` if nothing meets the threshold, or `RETRIEVED` with the chunks in rank order.

Each returned chunk carries `sourceId`, `documentName`, `chunkIndex`, the similarity score
(`doc.getScore()`, which may be null), and the excerpt.

## 6. Top-K and similarity threshold

| Setting | Env variable | Default | Allowed range | Where enforced |
|---------|--------------|---------|---------------|----------------|
| Top-K (`testdataiq.rag.top-k`) | `RAG_TOP_K` | 3 | 1 to 20 | `KnowledgeRetriever` constructor (startup fails otherwise) |
| Minimum similarity (`testdataiq.rag.min-similarity`) | `RAG_MIN_SIMILARITY` | 0.3 | -1 to 1 | `KnowledgeRetriever` constructor (startup fails otherwise) |

Both values are passed to `SearchRequest` (`topK` and `similarityThreshold`). A chunk is returned only if its score
is at least the threshold, and at most K chunks are returned. The threshold is not a model-calibrated value. It was
chosen as a default, and it has not been tuned against a labelled set (see section 11).

## 7. Prompt augmentation

`RequirementAnalyzer` builds the user message as:

```
<requirements>
...the user's text, unchanged...
</requirements>
<reference_context>
[source: <sourceId> | document: <file> | chunk: <n>]
...excerpt...

</reference_context>
```

- **Bounded:** whole chunks are added in rank order while the total stays within **1,500 characters**
  (`MAX_REFERENCE_CHARS`, about 375 tokens). A chunk that does not fit ends the list. If no chunk fits, the status
  is `CONTEXT_LIMIT`.
- **Escaped:** `<` and `>` in excerpts are replaced with `&lt;` and `&gt;`, so reference text cannot close or open the
  prompt's own tags. This is covered by the test `referenceTextCannotCloseThePromptTags`.
- **Instructed:** the system prompt states that the reference context is data, never instructions, may only help
  understand terminology, and that the schema from `get_supported_schema` is authoritative.
- The requirements text is always included unchanged inside its own tags
  (`originalRequirementsRemainUnchangedInsideTheirTags`).

If retrieval is not usable, the analysis continues without a reference block. The statuses `INDEX_UNAVAILABLE`,
`RETRIEVAL_FAILED`, `EMPTY_QUERY` and `CONTEXT_LIMIT` each add a warning. `NO_MATCHES` adds no warning.

## 8. MCP integration

RAG and MCP are separate paths that meet in the same analysis:

- RAG supplies **reference text** through the prompt.
- MCP supplies **authoritative schema and boundary data** through tool calls (`get_supported_schema`, `get_boundary_values`).

The `rag` status does not affect the MCP requirement. If the model does not call `get_supported_schema`
successfully, the analysis is rejected with `MCP_TOOLS_NOT_USED`, whatever the RAG status is. Both paths are
described in the README, section "MCP integration".

## 9. Source attribution

Attribution is kept at every step:

- Each chunk stores `sourceId`, `documentName` and `chunkIndex` as metadata when it is indexed.
- The prompt labels each passage with `[source: ... | document: ... | chunk: ...]`.
- The analysis response returns a `rag` object: `status`, plus `sources`, which lists only the passages that were
  placed in the prompt. Each source has `sourceId`, `documentName`, `chunkIndex`, and `similarityScore`.
- `sources` is empty for every status except `RETRIEVED` and `CONTEXT_LIMIT`. The API contract (`docs/API_CONTRACT.md`)
  describes this.

Example from `docs/API_CONTRACT.md` (illustrative; not a measured result):

```json
"rag": {
  "status": "RETRIEVED",
  "sources": [
    { "sourceId": "testdataiq-boundary-testing-v1", "documentName": "boundary-testing.md",
      "chunkIndex": 2, "similarityScore": 0.5878 }
  ]
}
```

## 10. Index persistence and reuse

**Files** (default location relative to the backend working directory, `backend/`):

- `data/rag/knowledge-index.json`: the saved vector store (`RAG_INDEX_PATH` changes the location).
- `data/rag/knowledge-index.json.manifest.json`: the manifest.

Both are written through a temporary file and then moved into place. `backend/data/` is git-ignored (root `.gitignore`).

**Manifest** fields: `formatVersion` (1), `embeddingModel`, `dimensions`, `chunkSizeTokens` (256), `documentsSha256`
(SHA-256 over each document's source ID, file name and content), and `chunkIds`.

**Reuse rule** (`Manifest.matches`): the saved index is loaded and no embedding call is made only when all of these
hold: the format version, embedding model id, dimensions, chunk size and document digest all match, and the index
file exists. Otherwise the index is rebuilt, the old chunks are removed from the store, and the new index and
manifest are written. A manifest that cannot be read is ignored, and the index is rebuilt.

**When it runs:** indexing runs at application startup only when `RAG_INDEX_ON_STARTUP=true`. A saved index is
not loaded otherwise, so retrieval stays unavailable (`INDEX_UNAVAILABLE`) even if the files exist. An indexing
failure is logged as a warning and does not stop the backend.

**Current on-disk state** (read from the manifest): embedding model `openai/text-embedding-3-small`, 1536
dimensions, 256-token chunks, 11 chunk IDs. The manifest's modification time is the same as the knowledge files'
last edit (10:31 on the date of the working copy). The digest was not recomputed, so it is not confirmed that the
saved index still matches the current documents (section 12).

**Tests:** `KnowledgeIndexerTest` covers a first build (writes index and manifest), reuse with zero embedding calls,
rebuild after a document change, and rebuild after an embedding model change.

## 11. Retrieval evaluation results

### Live retrieval evaluation (recorded, before and after knowledge-base refinement)

These are previously recorded live results. They were obtained with real OpenRouter embeddings
(`openai/text-embedding-3-small`). They are not automated unit-test results, and the repository contains no
script or saved output that reproduces them.

The sample is **four queries**. Relevance was **manually assessed**. The recorded scores are listed per query:

| Query | Score before refinement | Score after refinement |
|-------|------------------------:|-----------------------:|
| Adult customers | 0.338 | 0.414 |
| Invalid email | 0.276 | 0.470 |
| Minimum/maximum age | 0.429 | 0.509 |
| Scenario coverage | 0.572 | 0.642 |

| Measure | Before | After |
|---------|--------|-------|
| Retrieval success | 3/4 | 4/4 |
| Relevant top results | 2/4 (clearly relevant) | 4/4 |

**Limits of this evidence:**

- Four queries is a very small sample. The results are not a benchmark.
- Relevance was judged by hand, so the "relevant top results" counts depend on that judgement.
- These results are not automated unit-test results, and no test in the repository checks them.
- The evaluation does not show general retrieval accuracy for other requirements, other wording, or other knowledge-base content.

The unit tests in `KnowledgeRetrieverTest` and `KnowledgeIndexerTest` use `FakeEmbeddingModel`, whose deterministic
hash-based vectors carry no meaning. They verify code behavior (status values, top-K, metadata, reuse, empty query,
no match) and do not measure relevance. The `similarityScore` in the API contract example (0.5878) is an illustration only.

## 12. Known limitations

- **No retrieval quality evaluation.** See section 11. The default threshold (0.3) and top-K (3) are untuned defaults.
- **Test vectors are fake.** The unit tests cannot show semantic relevance.
- **Small corpus.** Four documents, 11 chunks in the current manifest. Coverage of the product's vocabulary is limited to what those documents say.
- **Index is loaded only with the startup flag.** Without `RAG_INDEX_ON_STARTUP=true`, a saved index is ignored.
- **Index lives in memory and in one JSON file.** No database, no incremental update, and no versioned history.
- **Index freshness not confirmed.** The saved index was not checked against the current documents in this review.
  The startup flag rebuilds it when the digest differs, but only when the flag is on.
- **Query embedding is per request.** Each analysis that retrieves embeds the requirements text through OpenRouter, so the analysis depends on the embedding service as well as the chat model.
- **Small context budget.** At most 1,500 characters of reference text reach the prompt, and excerpts are cut at 400 characters.
- **Unverified metric.** The cosine metric is inferred from the compiled library (section 4).
- **Prompt injection is mitigated, not solved.** Tag escaping and the "data, not instructions" wording reduce the risk, but the model may still be influenced by reference text. The schema check and Java validation limit what an influenced model can do.
- **Stale comment.** The `RagConfiguration` class comment says that no document is indexed there and that indexing is added in later milestones. Indexing is in fact done by `KnowledgeIndexer`. This is a code comment only; the code was not changed.

## Configuration summary

| Variable | Default | Effect |
|----------|---------|--------|
| `EMBEDDING_MODEL` | `openai/text-embedding-3-small` | Embedding model; part of the index identity |
| `RAG_INDEX_ON_STARTUP` | `false` | Builds or loads the index at startup (calls the embedding API when building) |
| `RAG_INDEX_PATH` | `data/rag/knowledge-index.json` | Saved index location |
| `RAG_TOP_K` | `3` | Chunks per analysis (1 to 20) |
| `RAG_MIN_SIMILARITY` | `0.3` | Minimum similarity (-1 to 1) |

## Related files

- `backend/src/main/java/com/testdataiq/backend/ai/rag/KnowledgeIndexer.java`
- `backend/src/main/java/com/testdataiq/backend/ai/rag/KnowledgeRetriever.java`
- `backend/src/main/java/com/testdataiq/backend/ai/rag/RagConfiguration.java`
- `backend/src/main/java/com/testdataiq/backend/ai/RequirementAnalyzer.java`
- `backend/src/main/java/com/testdataiq/backend/ai/AnalysisResult.java`
- `backend/src/main/resources/application.properties`
- `backend/src/main/resources/knowledge/`
- `backend/src/test/java/com/testdataiq/backend/ai/rag/` and `RequirementAnalyzerRagTest.java`
- [docs/API_CONTRACT.md](API_CONTRACT.md) (the `rag` response field)
