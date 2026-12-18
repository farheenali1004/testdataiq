# TestDataIQ: Specification

Status: implemented for the capstone demo. Verified state and evidence are in [docs/EVALUATION_REPORT.md](../../docs/EVALUATION_REPORT.md).
Date of last verification: 2026-12-18.

## 1. Problem

QA engineers write validation requirements in plain English ("age must be at least 18, email must be unique").
Turning them into test data by hand is slow, and the data often misses boundary cases. TestDataIQ turns the
requirements into rules, plans test scenarios, and generates a deterministic synthetic dataset that is checked
against the same rules.

## 2. Users

- QA engineers and test designers who need a dataset for a registration-style form.
- Reviewers who need to see why each generated record is valid or invalid.

## 3. Functional requirements

| ID | Requirement | Where it is implemented |
|----|-------------|-------------------------|
| FR-1 | Accept free-text requirements (max 4,000 characters, max 50 rules) and return structured rules | `POST /api/analysis/requirements`, backend `ai` package |
| FR-2 | Call the configured chat model through OpenRouter, with MCP tools available to it | `SpringAiLlmGateway`, `RequirementAnalyzer` |
| FR-3 | Expose two MCP tools: `get_supported_schema` and `get_boundary_values` | `mcp-server` `TestDataIqTools` |
| FR-4 | Require MCP tool use for analysis; fail with `MCP_TOOLS_NOT_USED` if the model does not use them | `RequirementAnalyzer` |
| FR-5 | Retrieve relevant knowledge chunks (RAG) and report their source IDs | `ai/rag` package, `rag` field of the response |
| FR-6 | Plan scenarios (POSITIVE, NEGATIVE, BOUNDARY) and list infeasible ones with reasons, not silently dropping them | `scenarioSummary` in the response |
| FR-7 | Generate a deterministic dataset from rules, record count, categories and seed, with no LLM or MCP call | `POST /api/generate`, `CustomerDataGenerator` |
| FR-8 | Validate every generated record with the deterministic validation engine and report mismatches | `ValidationEngine`, `mismatches` field |
| FR-9 | Report coverage: feasible scenarios, covered scenarios, uncovered list with reasons | `coverage` field |
| FR-10 | Produce the same output for the same rules, count, categories and seed | `ReproducibilityTest` |
| FR-11 | Export generated data in the formats offered by the web UI | README "Export formats" |
| FR-12 | Web UI that runs requirement analysis and generation | `frontend` (React, Vite) |

## 4. Non-functional requirements

| ID | Requirement | Status |
|----|-------------|--------|
| NFR-1 | Backend starts without MCP server running (MCP connects on first use) | Met: `spring.ai.mcp.client.initialized=false` |
| NFR-2 | Startup never calls the embedding API unless RAG indexing is enabled | Met: `RAG_INDEX_ON_STARTUP` defaults to `false` |
| NFR-3 | Index reuse only when the manifest matches model, dimensions, chunk size and document digest | Met: `KnowledgeIndexer` manifest check; digest verified 2026-12-18 |
| NFR-4 | No credentials in source or logs | Partly met: API key read from environment; error messages pass through a redaction pattern (`SpringAiLlmGateway`). No log audit was performed |
| NFR-5 | Automated tests do not call live services | Met: live LLM test is gated by `TESTDATAIQ_LIVE_LLM=true` |
| NFR-6 | Production-grade security (authentication, authorization, rate limiting) | **Not met**: not implemented. See [GOVERNANCE.md](../../docs/GOVERNANCE.md) |

## 5. Out of scope

- Authentication, user accounts, multi-tenant storage.
- Production deployment packaging (no Dockerfile or compose file exists).
- Real customer data. All generated values are synthetic.
- Live LLM evaluation in automated test runs.

## 6. Interfaces

- Backend (port 8085): `POST /api/analysis/requirements`, `POST /api/generate`, `GET /actuator/health`.
- MCP server (port 8086): streamable HTTP endpoint `POST /mcp`, tools `get_supported_schema`, `get_boundary_values`.
- Frontend (port 5173): Vite dev server, proxies `/api` to the backend.
- Full request and response contract: [docs/API_CONTRACT.md](../../docs/API_CONTRACT.md).

## 7. Acceptance criteria used for the capstone

1. Backend and frontend automated test suites pass with no failures.
2. The generator covers every feasible scenario for the reference rule set (14 of 14).
3. Fixed-seed output is identical across runs.
4. One live analysis request completes with RAG status `RETRIEVED`, both MCP tools used, and rules accepted by Java.
5. The browser demonstration is verified separately (see the evaluation report; not yet verified in this document).
