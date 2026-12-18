# TestDataIQ: Implementation Plan

Companion to [spec.md](spec.md). Task status is in [tasks.md](tasks.md). Earlier milestone detail is in
[docs/IMPLEMENTATION_PLAN.md](../../docs/IMPLEMENTATION_PLAN.md).

## 1. Architecture

```
Browser :5173 (React, Vite proxy /api)
   |
   v
Backend :8085 (Spring Boot)
   |-- /api/analysis/requirements --> Spring AI ChatClient --> OpenRouter (chat model, tool calling)
   |                                        |
   |                                        +--> MCP client --> MCP server :8086 (get_supported_schema, get_boundary_values)
   |-- RAG: query embedding --> OpenRouter embeddings --> SimpleVectorStore (4 documents, 11 chunks)
   |-- /api/generate --> deterministic CustomerDataGenerator --> ValidationEngine (no LLM, no MCP)
```

## 2. Key decisions

| Decision | Reason | Evidence |
|----------|--------|----------|
| Deterministic generator separate from the LLM | Reproducible, testable output; the LLM only proposes rules | `ReproducibilityTest`; `provenance.usesLlm=false` in `/api/generate` |
| MCP tools required for analysis | Keeps rule and boundary knowledge in one tool-served source | `MCP_TOOLS_NOT_USED` error path |
| Spring AI with OpenRouter (OpenAI-compatible) | One key and one endpoint for chat and embeddings | `application.properties` |
| Local vector store with a manifest | No vector database to operate; index reused only when it matches | `knowledge-index.json` and `.manifest.json` |
| MCP client initialized lazily | Backend starts even if the MCP server is down | `spring.ai.mcp.client.initialized=false` |
| Infeasible scenarios reported, not hidden | Reviewers can see what was not covered and why | `RequirementAnalyzerTest` |

## 3. Work breakdown (as delivered)

1. **Validation engine (Milestone 2):** rule evaluation, deterministic and stateless.
2. **Synthetic generator (Milestone 3):** scenario planning, boundary and negative generation, reproducibility.
3. **MCP integration (Milestone 4):** MCP server with two tools, backend MCP client wiring.
4. **AI analysis:** requirement analysis endpoint, model gateway, error mapping, redaction.
5. **RAG (added after Milestone 4):** four curated Markdown documents, chunking, embeddings, manifest-based reuse, retrieval with top-K and minimum similarity. See [docs/RAG_ARCHITECTURE.md](../../docs/RAG_ARCHITECTURE.md).
6. **Frontend:** requirement analysis and generation UI with export.
7. **Capstone documentation and verification.**

## 4. Risks and mitigations

| Risk | Mitigation | Status |
|----------|------------|--------|
| Free chat model stalls or rate-limits during a demo | Use `/api/generate` (no LLM) as the fallback; keep one controlled request | Observed once earlier (a browser request pending about 3 minutes, cause not confirmed) |
| Model does not support tool calling | Startup config documents the requirement; errors map to explicit codes | Verified for the current model with one request |
| Stale index after document edits | Manifest digest check; rebuild on mismatch | Digest verified today |
| Secrets in local files | `.env` is git-ignored; not printed in docs or logs | Partly met (see governance doc) |
