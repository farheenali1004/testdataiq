# TestDataIQ: Task List

Status key: DONE (implemented and verified), PARTIAL, OPEN.
Evidence dates are 2026-12-18 unless stated.

## Implementation

| ID | Task | Status | Evidence |
|----|------|--------|----------|
| T-1 | Validation engine | DONE | `ValidationEngine` and tests in `backend/src/test` |
| T-2 | Deterministic generator with scenario planning | DONE | `generation` package tests |
| T-3 | Fixed-seed reproducibility | DONE | `ReproducibilityTest`; two local runs with seed 2026 returned identical JSON |
| T-4 | Coverage of feasible scenarios (14 of 14) | DONE | Local `/api/generate` run, `coverage.complete = true` |
| T-5 | MCP server with two tools | DONE | `tools/list` on port 8086 returns both tools |
| T-6 | MCP client wiring and tool-use enforcement | DONE | Live analysis: both tools `SUCCESS`; `MCP_TOOLS_NOT_USED` path in code |
| T-7 | Requirement analysis endpoint and error mapping | DONE | Live analysis returned `error: null`; HTTP 401/402/429 not observed |
| T-8 | RAG: knowledge documents, chunking, embeddings, manifest | DONE | 4 documents, 11 chunks, manifest digest matches |
| T-9 | RAG retrieval in analysis response | DONE | Live analysis: `rag.status = RETRIEVED`, 3 chunks |
| T-10 | Index reuse without rebuilding | DONE | Startup log: `Knowledge index REUSED: 4 documents, 11 chunks` |
| T-11 | Frontend UI | DONE | 73 frontend tests passed (11 files) |
| T-12 | Export formats | DONE per README | Not re-verified in this pass |
| T-13 | Live LLM test in automated suite | PARTIAL | Written, gated by `TESTDATAIQ_LIVE_LLM`; skipped in default runs |

## Verification

| ID | Task | Status | Evidence |
|----|------|--------|----------|
| V-1 | Backend test suite | DONE | 31 suites, 383 tests, 0 failures, 0 errors, 1 skipped (the gated live test) |
| V-2 | Frontend test suite | DONE | 11 files, 73 tests passed |
| V-3 | Live RAG + MCP analysis, one request | DONE | 10 seconds, HTTP 200 |
| V-4 | Browser demonstration verified end to end | OPEN | Not verified in this pass |
| V-5 | Clean-machine startup from the docs | OPEN | Not performed |

## Documentation

| ID | Task | Status |
|----|------|--------|
| D-1 | Specification, plan and tasks (this folder) | DONE |
| D-2 | Governance, observability, deployment, evaluation, demo, panel Q&A (`docs/`) | DONE |
| D-3 | Known limitations: system-level section | DONE in `docs/KNOWN_LIMITATIONS.md` |
| D-4 | README documentation links updated | DONE |

## Submission blockers

See the final section of [docs/KNOWN_LIMITATIONS.md](../../docs/KNOWN_LIMITATIONS.md) and the report that accompanies this change.
