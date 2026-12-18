# TestDataIQ: Evaluation Report

Date of verification: 2026-12-18. Every result below was measured in this repository state. Results marked
**user-reported** were supplied by the project owner and were not re-measured here.

The working tree has uncommitted changes (see the final section). Results describe the working tree as it was
when tested.

## 1. Automated tests

| Suite | Command | Result | Source |
|-------|---------|--------|--------|
| Backend | `./mvnw test` in `backend/` | 31 suites, **383 tests run, 382 passed, 0 failed, 0 errors, 1 skipped** | Measured |
| Frontend | `npx vitest run` in `frontend/` | **11 files, 73 tests passed** | Measured |
| MCP server | `mcp-server` tests | Not re-run in this pass (9 test methods in source) | Not measured |

The skipped backend test is `LiveRequirementAnalysisTest.customerRegistrationRequirementsAreAnalyzedWithRealMcpToolCalls`.
It is gated by `TESTDATAIQ_LIVE_LLM=true` and was not enabled, so no model calls were made by the suite.

Note: the figure "383 tests passed" used in earlier notes is accurate only as "383 run". One test was skipped.

## 2. Scenario coverage

| Measure | Result | Source |
|---------|--------|--------|
| Feasible scenarios for the reference rule set | 14 | Measured: `POST /api/generate`, seed 2026, 50 records |
| Covered scenarios | **14 of 14** | Measured, `coverage.complete = true`, `uncovered = []` |
| Unexpected mismatches | **0** | Measured: `mismatches` length 0, `mismatchedRecords` 0 |

Reference rule set: age MIN 18, age MAX 65, email UNIQUE, accountBalance MIN 0. Categories: POSITIVE, NEGATIVE,
BOUNDARY. Record count: 50.

Note: the API contract example uses 12 records, which covers 12 of 14 and reports the two uncovered scenarios with a reason.
That example is documented behavior, not a failure.

## 3. Fixed-seed reproducibility

- Two runs with the same rules, count, categories and seed (2026) returned byte-identical JSON after key sorting. Measured.
- Automated check: `ReproducibilityTest` asserts identical records, scenarios, uncovered scenarios and validation results.

## 4. RAG knowledge index

| Measure | Result | Source |
|---------|--------|--------|
| Knowledge documents | 4 (`boundary-testing.md`, `scenario-generation.md`, `supported-fields.md`, `validation-operators.md`) | Measured |
| Indexed chunks | 11 | Measured: manifest and index file agree |
| Embedding model | `openai/text-embedding-3-small`, 1536 dimensions, 256-token chunks | Measured from manifest and index entries |
| Manifest digest | Recomputed SHA-256 matches the manifest | Measured, no network calls |
| Startup behaviour | `Knowledge index REUSED: 4 documents, 11 chunks`, no embedding call | Measured in backend log |

Retrieval quality is documented in [RAG_ARCHITECTURE.md section 11](RAG_ARCHITECTURE.md). That evaluation used four
manually assessed queries recorded in an earlier session. It is not reproducible from the repository (no script or
saved output exists), so treat it as a small, recorded sample.

## 5. Live analysis (previously verified, 2026-12-18)

This is the **live RAG + MCP verification** run earlier today. It is one request, not a demo recording.

| Check | Result |
|-------|--------|
| Model | `nvidia/nemotron-3-ultra-550b-a55b:free` (free tier) |
| Request | "Generate customer test data where age must be at least 18 and email must be valid." |
| HTTP status and latency | 200 in 10 seconds |
| RAG status | `RETRIEVED`, 3 chunks, similarity 0.48 to 0.59 (minimum 0.3) |
| RAG sources | `testdataiq-boundary-testing-v1` (2 chunks), `testdataiq-validation-operators-v1` (1 chunk) |
| MCP status | `USED` |
| MCP tools | `get_supported_schema`: SUCCESS; `get_boundary_values`: SUCCESS |
| Rules accepted by Java | R1 `age MIN 18`, R2 `email EMAIL_FORMAT`; no unsupported requirements |
| Error | none |
| HTTP 401, 402, 429 | none observed in the backend log |

Limit of this result: one prompt, one run, one free model. A slow browser request was observed earlier
(about three minutes pending); its cause was not confirmed.

## 6. Browser demonstration

**Not verified in this report.** The browser demonstration was not re-run as part of this documentation pass.
Use [DEMO_SCRIPT.md](DEMO_SCRIPT.md) and record the result separately before presenting it as verified.

## 7. What is not measured

- Test coverage percentage (no coverage tool is configured).
- Performance under load, or the latency distribution of the live model.
- Retrieval quality beyond the four-query sample.
- Behaviour on a clean machine (no deployment test was performed).
- Accuracy of the LLM's rules across many requirement phrasings.
