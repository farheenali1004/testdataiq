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

## Phase 1 - Backend foundations (next)

- Define schema request/response models with Jakarta Validation.
- Add an endpoint skeleton under `/api`.
- Add Actuator health checks to the smoke tests.
- Confirm the OpenRouter call path with a real key, supplied via `OPENROUTER_API_KEY`
  (not yet verified end-to-end).

## Phase 2 - MCP server tools (complete, Milestone 4)

- [x] Implement `get_supported_schema` and `get_boundary_values` (Spring AI `@Tool`, port 8086, `/mcp`).
- [x] Add tests for each tool (unit tests, plus a Spring test that both tools are registered).
- [x] Wire the backend's MCP client to the MCP server on port 8086 (lazy connection; see
      [ARCHITECTURE.md](ARCHITECTURE.md)). Verified live: tool discovery and invocation over HTTP,
      and a backend-to-server call.
- [ ] Phase 4 item "boundary values from the MCP tools" can now be wired in the generation flow (next step).

## Phase 3 - Scenario generation (AI)

- Prompt design for scenario proposals, using OpenRouter through Spring AI.
- Structured output validated against the schema model.

## Phase 4 - Synthetic data generation (core complete, see Milestone 3)

- [x] Generate data for each scenario, honoring types and constraints.
- [ ] Include boundary and edge-case values from the MCP tools (pending Milestone 4, MCP integration).

## Phase 5 - Frontend features

- Schema input form, scenario review, and data output view.
- Vitest component and API tests.

## Phase 6 - Hardening and documentation

- Error handling, logging, and metrics through Actuator.
- Sample schemas and outputs in `samples/`.
- Final README and architecture updates.
