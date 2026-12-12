# TestDataIQ - Implementation Plan

Written for: the project author tracking capstone progress.

## Phase 0 - Project initialization (complete)

- [x] Verify Spring Boot 4.1.1, Spring AI 2.0.1, and MCP artifact compatibility
- [x] Generate `backend/` with Spring Initializr (Boot 4.1.1, Java 21, Web MVC, Validation, Actuator, test starters)
- [x] Add Spring AI BOM 2.0.1, OpenAI-compatible starter (OpenRouter), and MCP client starter
- [x] Generate `mcp-server/` with Spring Initializr and add Spring AI MCP server WebMVC starter
- [x] Scaffold `frontend/` with `npm create vite@latest frontend -- --template react-ts`, add Vitest and the `/api` proxy
- [x] Configure ports (8085, 8086, 5173), `.gitignore`, `.env.example`, `README.md`
- [x] Verify backend, MCP server, and frontend builds

## Milestone 2 - Validation rule engine (complete)

- [x] Pure-Java validation package (`com.testdataiq.backend.validation`), independent of Spring AI and MCP
- [x] Fields, operators, rule parsing, contradiction detection, dataset-level uniqueness, structured results
- [x] JUnit coverage; `cd backend && mvn test` passed (173 tests)

## Milestone 3 - Deterministic synthetic data generation (complete)

- [x] Typed generation request (rule set, count 1..100, seed, categories POSITIVE / NEGATIVE / BOUNDARY)
- [x] Scenario model with planning, feasibility probes through the existing validation engine, and
      uncovered-scenario reporting
- [x] Reproducible output for the same rule set, plan, count, and seed
- [x] JUnit coverage for the required areas; 85 new tests, 258 total passing
- [x] Known limitations documented in [KNOWN_LIMITATIONS.md](KNOWN_LIMITATIONS.md)

## Milestone 4 - MCP integration (complete)

- [x] MCP server tools `get_supported_schema` and `get_boundary_values`, with MCP error status for invalid arguments
- [x] Backend MCP client with lazy initialization; shared engine consumed as a library jar

## Milestone 5 - AI requirement analysis (complete)

- [x] OpenRouter configured from `OPENROUTER_API_KEY`, `CHAT_MODEL`, `CHAT_TEMPERATURE`, `CHAT_MAX_TOKENS`, with fail-fast startup errors
- [x] `RequirementAnalyzer`: LLM extracts rules while calling the real MCP tools; invocations recorded and reported
- [x] Typed structured output, validated with `RuleParser`, `RuleSet` and contradiction detection; nothing silently discarded
- [x] Scenario summary from the existing planner (`ScenarioOverview`); `POST /api/analysis/requirements`
- [x] Mocked-LLM unit tests, real-MCP integration test, opt-in live LLM test; live run verified with `anthropic/claude-haiku-4.5`
- [ ] Not done: React screens, CSV export, wiring analysis results into data generation, authentication

## Milestone 6 - Connect AI analysis to data generation (complete)

- [x] `POST /api/generate` validates the approved rule plan, record count (1..100), categories, and seed
- [x] Uses the existing `RuleParser`, `RuleSet`, `CustomerDataGenerator` (planner, generator, validator); no new generation logic
- [x] Response: records with scenario IDs, categories, expected and actual validation, violated rule IDs,
      MATCH/MISMATCH, uncovered scenarios, and summary statistics; table-ready
- [x] No LLM or MCP call in the generation path (verified by a dependency test and live with MCP down)
- [x] Byte-identical output for the same request (tested and live)
- [x] Tests: 29 new (valid, count, missing plan, unsupported fields, contradictions, positive, negative, boundary,
      reproducibility, mismatch, uncovered, invalid categories, seed, error mapping, strict numbers)
- [x] Contract documented in `docs/API_CONTRACT.md`
- [ ] Human approval is a React step; the backend cannot enforce it (no authentication or approval record)

## Milestone 7 - React frontend and end-to-end workflow (complete)

- [x] Requirements screen: dataset name, requirements text, record count (1..100), categories, optional seed, and a
      "Load customer registration example" button; every mandatory input is validated before analysis
- [x] AI analysis screen calls `POST /api/analysis/requirements`: extracted rules, unsupported requirements,
      clarification questions, warnings, scenario summary, and MCP status; loading and error states with retry
- [x] MCP status shows only what the backend reports (tool calls and outcomes); no claim is made otherwise
- [x] Human approval step: "Approve plan" and "Analyze again"; generation is disabled until approval;
      any change to the requirements clears approval and the results
- [x] Approval is enforced in the browser only; the backend does not record or check approval (documented)
- [x] Generation calls `POST /api/generate` with the approved rules, count, categories, and seed; the UI picks a random
      seed when the field is empty and shows the seed used
- [x] Results: records table (scenario ID, category, expected and actual validation, MATCH or MISMATCH, violated rules),
      coverage with uncovered scenarios and reasons, mismatches, violations by rule, and summary statistics
- [x] No raw HTML rendering (backend text is shown as text); no API key in frontend code or the build output
- [x] Frontend unit tests (25) with the API client mocked: form validation, sample loading, analysis success and
      failure, approval, approval reset after edits, generation success and failure, results rendering, coverage and
      mismatch display, client error mapping, and approval logic
- [x] Verified: `npx tsc -p tsconfig.app.json`, `npm test`, `npm run build`, `npm run lint`; backend 349 tests
      (0 failures, 3 skipped); MCP server 9 tests passing
- [x] Live API check through the Vite proxy: analysis (`anthropic/claude-haiku-4.5`, MCP status USED) and generation (12 records)
- [x] Browser check: headless Chrome rendered the requirements screen against the running dev server
- [ ] Interactive browser run of the full workflow (not performed in this milestone; the flow is covered by App tests with mocked API calls)
- [ ] Known limitations: approval is not server-enforced; the frontend does not export data; no authentication

## Export - CSV and JSON download (follow-up to Milestone 7, complete, not committed)

- [x] Download CSV: the twelve required columns in fixed order, every generated record, RFC 4180 quoting, UTF-8 with BOM, CRLF
- [x] Formula-injection protection for text cells; plain numbers unchanged
- [x] Download JSON: dataset name, rules, seed, records, per-record validation results, coverage, mismatches, summary, provenance
- [x] Built from the current generation response only: no API, LLM, or MCP call; no regeneration
- [x] Buttons appear only with results on screen; object URLs revoked after download; safe filenames
- [x] Changing the requirements, dataset name, record count, categories, or seed clears the results and their exports
- [x] Tests: 32 new frontend tests (export builders, download helper, panel, and App-level export workflow)
- [x] Live browser run: CSV and JSON downloaded from the real workflow (seed 2026, 12 records); the CSV rows match the JSON records, and the file contents were checked in Python. Table-to-CSV agreement is tested in `ExportWorkflow.test.tsx`, not in the live run
- [ ] Not verified: export in browsers other than headless Chrome; very large record counts (limit is 100 records)
- [ ] No export of the approval record (approval is browser-only)

## Phase 1 - Backend foundations (next)

- Define schema request/response models with Jakarta Validation.
- Add an endpoint skeleton under `/api`.
- Add Actuator health checks to the smoke tests.
- [x] Confirm the OpenRouter call path with a real key, supplied via `OPENROUTER_API_KEY`
      (verified live in Milestone 5 with `anthropic/claude-haiku-4.5`).

## Phase 2 - MCP server tools (complete, Milestone 4)

- [x] Implement `get_supported_schema` and `get_boundary_values` (Spring AI `@McpTool`, port 8086, `/mcp`).
- [x] Add tests for each tool (unit tests, plus a Spring test that both tools are registered).
- [x] Wire the backend's MCP client to the MCP server on port 8086 (lazy connection; see
      [ARCHITECTURE.md](ARCHITECTURE.md)). Verified live: tool discovery and invocation over HTTP,
      and a backend-to-server call.
- [x] Boundary values from the MCP tools are now used by the LLM during requirement analysis (Milestone 5).

## Phase 3 - Scenario generation (AI) (requirement analysis done in Milestone 5)

- Prompt design for scenario proposals, using OpenRouter through Spring AI.
- Structured output validated against the schema model.

## Phase 4 - Synthetic data generation (core complete, see Milestone 3)

- [x] Generate data for each scenario, honoring types and constraints.
- [x] Boundary and edge-case values from the MCP tools (Milestones 4 and 5).

## Phase 5 - Frontend features (complete, Milestone 7)

- Schema input form, AI plan review with approval, and data output view.
- Vitest component, workflow, and API client tests.

## Phase 6 - Hardening and documentation

- Error handling, logging, and metrics through Actuator.
- Sample schemas and outputs in `samples/`.
- Final README and architecture updates.
