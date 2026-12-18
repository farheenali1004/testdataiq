# TestDataIQ: Deployment Guide

Scope: running TestDataIQ on a single trusted developer or demo machine. **No production deployment is packaged.**
There is no Dockerfile, compose file, reverse proxy configuration, or static-file serving. See
[KNOWN_LIMITATIONS.md](KNOWN_LIMITATIONS.md).

## 1. Prerequisites

- Java 21 (`java.version` in `backend/pom.xml`), Maven (or the bundled `mvnw`).
- Node.js and npm (for the Vite frontend).
- An OpenRouter API key with access to a chat model that supports tool calling, and to an embedding model.

## 2. Configuration

Set these as environment variables for the backend process. The root `.env` is git-ignored and may be used for
local runs; the backend reads environment variables.

| Variable | Required | Default | Notes |
|----------|----------|---------|-------|
| `OPENROUTER_API_KEY` | Yes (analysis) | none | Backend refuses to start without it |
| `CHAT_MODEL` | Yes (analysis) | none | Backend refuses to start without it. Must support tool calling |
| `EMBEDDING_MODEL` | No | `openai/text-embedding-3-small` | Must match the saved index |
| `CHAT_TEMPERATURE` | No | `0.0` | |
| `CHAT_MAX_TOKENS` | No | `2000` | |
| `RAG_INDEX_ON_STARTUP` | No | `false` | `true` loads or rebuilds the index at startup (may call the embedding API) |
| `RAG_INDEX_PATH` | No | `data/rag/knowledge-index.json` | Relative to the backend working directory |
| `RAG_TOP_K` | No | `3` | 1 to 20 |
| `RAG_MIN_SIMILARITY` | No | `0.3` | -1 to 1 |

Do not put the key in the README, the docs or any committed file. Pass it through the environment.

## 3. Start order

Start the processes in this order, each in its own terminal:

1. **MCP server** (port 8086): `cd mcp-server && mvn spring-boot:run`. Requires the backend library installed once:
   `cd backend && mvn install`.
2. **Backend** (port 8085): `cd backend && mvn spring-boot:run` with the variables above. Add
   `RAG_INDEX_ON_STARTUP=true` to load the saved index. The log line `Knowledge index REUSED` confirms no rebuild.
3. **Frontend** (port 5173): `cd frontend && npm install && npm run dev`.

Open `http://localhost:5173`.

## 4. Health checks

```bash
curl -s http://localhost:8085/actuator/health        # expect "status":"UP"
curl -s -o /dev/null -w "%{http_code}\n" http://localhost:5173/   # expect 200
```

For the MCP server, use an MCP client that performs the initialize handshake (a bare GET returns 400 by design).

## 5. RAG index

- The index lives at `backend/data/rag/knowledge-index.json` with `knowledge-index.json.manifest.json` beside it.
- Reuse happens only when the manifest matches the embedding model, dimensions, chunk size and the document digest.
- A document edit changes the digest, so the index is rebuilt at the next startup with `RAG_INDEX_ON_STARTUP=true`.
  That rebuild calls the embedding API.
- To avoid any embedding calls, keep `RAG_INDEX_ON_STARTUP=false`. Analysis then runs without retrieval, and the
  response reports the RAG status (see [OBSERVABILITY.md](OBSERVABILITY.md)).

## 6. Verification after startup

1. Health checks above pass.
2. Backend log shows `Started TestDataIqBackendApplication` and, with RAG enabled, `Knowledge index REUSED: 4 documents, 11 chunks`.
3. MCP log shows `Started TestDataIqMcpServerApplication`.
4. Deterministic generation works without any model (no key needed for this step):
   `curl -s -H 'Content-Type: application/json' localhost:8085/api/generate -d '{"datasetName":"Check","rules":[{"field":"age","operator":"MIN","value":"18"}],"recordCount":5,"categories":["POSITIVE"],"seed":2026}'`
5. Run one live analysis only when the model is confirmed and the cost is accepted (see [DEMO_SCRIPT.md](DEMO_SCRIPT.md)).

## 7. Test commands

```bash
cd backend && ./mvnw test          # 383 run, 382 passed, 1 skipped (live LLM gated)
cd frontend && npx vitest run      # 11 files, 73 tests passed
```

Live tests are opt-in: set `TESTDATAIQ_LIVE_LLM=true` only when you intend to spend model credit.

## 8. Stopping

Stop each process with Ctrl+C in its terminal. Background processes started by scripts must be stopped by their
process ID.

## 9. Not covered by this guide

- Container images, cloud hosting, TLS, authentication (none exists), and secrets management beyond environment variables.
- Scaling. The vector store is in-process and the index is a local file.
