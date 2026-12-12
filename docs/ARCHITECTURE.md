# TestDataIQ - Architecture (Initial)

Written for: engineers new to this codebase.

## Components

```
+-------------------+        /api (proxied in dev)       +----------------------+
|  frontend (Vite)  | ---------------------------------->  |  backend (Spring)    |
|  React 19 / TS    |          port 5173 -> 8085          |  port 8085           |
+-------------------+                                     |  - Spring Web MVC    |
                                                          |  - Spring AI (OpenAI |
                                                          |    client -> OpenRouter)
                                                          |  - Spring AI MCP     |
                                                          |    client            |
                                                          +----------+-----------+
                                                                     |  MCP
                                                                     v
                                                          +----------------------+
                                                          |  mcp-server          |
                                                          |  port 8086           |
                                                          |  - get_supported_    |
                                                          |    schema            |
                                                          |  - get_boundary_     |
                                                          |    values            |
                                                          +----------------------+
                                                                     |
                                                                     v
                                                          OpenRouter (LLM API)
```

- **frontend/** - React 19 + TypeScript app built with Vite. Dev server on 5173 proxies `/api`
  to the backend on 8085. Vitest is the test runner.
- **backend/** - Spring Boot 4.1.1 REST API on 8085. Uses Spring Web MVC, Jakarta Validation,
  and Actuator. Spring AI's OpenAI-compatible client is pointed at OpenRouter
  (`https://openrouter.ai/api/v1`). The Spring AI MCP client starter lets the backend call
  the MCP server.
- **mcp-server/** - separate Spring Boot 4.1.1 application on 8086 using the Spring AI MCP
  server WebMVC starter. Exposes `get_supported_schema` and `get_boundary_values` over streamable
  HTTP at `/mcp`. The tools delegate to the backend's validation and generation engines (see
  "MCP integration" below); they contain no rule logic of their own.

## MCP integration (Milestone 4)

- **Shared engine as a library.** `mcp-server` depends on `com.testdataiq:backend` as its plain
  library jar. The backend's Spring Boot executable jar uses the `exec` classifier, so the plain jar
  holds only the engine classes. The backend's Spring dependencies are excluded in `mcp-server/pom.xml`.
  **Build order:** run `mvn install` in `backend/` before building `mcp-server/`.
- **Public facades.** `validation.SupportedSchema` describes fields and operators.
  `generation.BoundaryAnalysis` runs the existing planner for BOUNDARY scenarios and returns the
  feasible values with expected results. Neither changes the engine logic.
- **Tool errors** (unknown field, invalid operator, contradictory rules, missing rules) are returned
  with the MCP tool-error status (`isError: true`). The result body keeps the structured `error`,
  `message` and `details` fields, so the calling model can read and correct the input. Successful
  results keep `isError: false`. The tools use Spring AI's `@McpTool` annotation, which lets a method
  return a `CallToolResult` directly; they are marked read-only and idempotent.
- **Backend client.** `spring.ai.mcp.client.streamable-http.connections.testdataiq.url` points at
  `http://localhost:8086`. `spring.ai.mcp.client.initialized=false` keeps the backend startable when
  the MCP server is down; clients connect on explicit `initialize()`.
  `McpServerConnectionTest` runs against the live server and is skipped when port 8086 is closed.
- **docs/**, **samples/** - documentation and sample schemas/outputs.

## Configuration

| Setting                         | Where                                  | Value                          |
|---------------------------------|----------------------------------------|--------------------------------|
| Backend port                    | `backend/src/main/resources/application.properties` | `8085`            |
| OpenRouter base URL             | `backend/src/main/resources/application.properties` | `https://openrouter.ai/api/v1` |
| OpenRouter API key              | Environment variable `OPENROUTER_API_KEY` | never committed         |
| Chat model, temperature, max tokens | `CHAT_MODEL` (required), `CHAT_TEMPERATURE` (0.0), `CHAT_MAX_TOKENS` (2000) | mapped in `backend/.../application.properties` |
| MCP server port                 | `mcp-server/src/main/resources/application.properties` | `8086`          |
| Frontend port / API proxy       | `frontend/vite.config.ts`              | `5173`; `/api` -> `http://localhost:8085` |

## Version decisions

| Component            | Version | Basis                                                                 |
|----------------------|---------|-----------------------------------------------------------------------|
| Spring Boot          | 4.1.1   | Classroom version. Generated through Spring Initializr with `bootVersion=4.1.1`. Spring AI 2.0.1 declares 4.1.1 starters, so it is compatible. |
| Spring AI            | 2.0.1   | Classroom version. Imported through `spring-ai-bom` 2.0.1 in both Maven projects. |
| Java                 | 21      | Required by the project brief.                                        |
| React / Vite / TS    | As scaffolded by `npm create vite@latest` (React 19.3, Vite 8.4, TypeScript 7.0) | Generated by the official scaffold. |
| Vitest               | 5.1.2   | Latest on npm at initialization time, installed as a dev dependency.   |

### Artifact choices

- **OpenRouter:** there is no `spring-ai-openrouter` artifact in Spring AI 2.0.1 (verified:
  404 on Maven Central). OpenRouter exposes an OpenAI-compatible API, so the backend uses
  `spring-ai-starter-model-openai` with the base URL changed to OpenRouter.
- **MCP server:** `spring-ai-starter-mcp-server-webmvc` 2.0.1.
- **MCP client:** `spring-ai-starter-mcp-client` 2.0.1 (HTTP-client transport). The
  `spring-ai-starter-mcp-client-webmvc` artifact does not exist in 2.0.1.

## AI requirement analysis (Milestone 5)

Package `com.testdataiq.backend.ai`. Endpoint: `POST /api/analysis/requirements`.

**Principle: the LLM interprets, Java decides.** The model only proposes rules. Every proposal passes
Java validation, and executable scenarios come from the existing planner. No scenario or validation
logic is duplicated.

### Workflow

1. `RequirementAnalyzer` checks the input (non-blank, at most 4000 characters) and the AI settings.
2. `McpClientToolSource` initializes the Spring AI MCP clients (they do not connect at startup) and
   obtains the real tool callbacks of the MCP server. If the server is down or lacks
   `get_supported_schema` or `get_boundary_values`, the analysis stops with `MCP_UNAVAILABLE`.
   It never continues without MCP.
3. Each callback is wrapped by `RecordingToolCallback`, which delegates unchanged and records the
   name and outcome of every call. This is the evidence reported in `mcp`.
4. `SpringAiLlmGateway` calls the model through `ChatClient` with those tools. The system prompt
   requires calling `get_supported_schema` first, then `get_boundary_values` for MIN/MAX rules, and
   replying with one JSON object. The user text is wrapped in `<requirements>` tags and declared to be data.
5. If `get_supported_schema` was not successfully called, the reply is rejected (`MCP_TOOLS_NOT_USED`).
   A missing `get_boundary_values` call is only a warning.
6. The reply is parsed into the typed `LlmAnalysis` DTO (code fences and surrounding prose tolerated).
7. Each rule goes through `RuleParser.parse`, then `RuleSet.of` (contradiction detection).
8. `ScenarioOverview.plan` (a thin facade over `ScenarioPlanner`, like `BoundaryAnalysis`) produces
   the scenario summary. Scenarios the planner cannot produce are listed with reasons.

### Structured output (LLM to Java)

```json
{ "datasetName": "Customer Registration",
  "rules": [ {"field": "age", "operator": "MIN", "value": "18"}, {"field": "email", "operator": "UNIQUE"} ],
  "unsupportedRequirements": [], "clarificationQuestions": [], "warnings": [] }
```

`value` is a string and only present for MIN, MAX, MIN_LENGTH, MAX_LENGTH, EXACT_LENGTH. Field names
(`customerId`, `customerName`, `age`, `email`, `mobileNumber`, `accountBalance`) and operator names are
exact and case-sensitive. Unknown JSON properties are ignored; a missing `rules` array is an error.

The response (`AnalysisResult`) contains `datasetName`, `rules` (id, field, operator, value,
description), `scenarioSummary` (totals by category, scenarios, infeasible scenarios), the three
pass-through lists, `mcp` (`USED` or `NOT_USED`, tools available, every invocation with outcome),
and `model`.

### Validation and error handling

All rejections are structured: `{"error": CODE, "message": ..., "details": [...]}`. No rule is silently
discarded: if any proposed rule is invalid the whole analysis is rejected and every problem is listed.

| Code | HTTP | Meaning |
|---|---|---|
| `INVALID_REQUIREMENTS` | 400 | blank or too long input |
| `AI_NOT_CONFIGURED` | 503 | key or model missing at runtime |
| `MCP_UNAVAILABLE` | 503 | MCP server unreachable or missing a required tool |
| `TOOL_CALLING_UNSUPPORTED` | 422 | model reported as not supporting tool calling |
| `OPENROUTER_MODEL_UNAVAILABLE` | 422 | model not found, or blocked by the account's guardrail or data policy |
| `OPENROUTER_AUTH_FAILED` / `OPENROUTER_RATE_LIMITED` / `OPENROUTER_UNREACHABLE` / `OPENROUTER_FAILURE` | 502 / 429 / 502 / 502 | provider failures |
| `MCP_TOOLS_NOT_USED` | 502 | the model did not successfully call `get_supported_schema` |
| `INVALID_LLM_RESPONSE` | 502 | empty reply, no JSON object, wrong structure, more than 50 rules |
| `INVALID_RULES` | 422 | unknown field/operator, bad value (each problem listed) |
| `CONTRADICTORY_RULES` | 422 | conflicts found by `ContradictionDetector` |
| `NO_RULES_EXTRACTED` | 422 | no rules; details carry the unsupported requirements and questions |
| `UNSATISFIABLE_RULES` | 422 | valid rules but the planner can build no valid record |

Startup: `AiConfigurationEnvironmentPostProcessor` fails fast with a readable report when
`OPENROUTER_API_KEY` or `CHAT_MODEL` is missing or `CHAT_TEMPERATURE`/`CHAT_MAX_TOKENS` is invalid. It
applies only to applications that map `spring.ai.openai.api-key`; `mcp-server` consumes this jar as a
library and is not checked. `AiSettings.toString()`, errors and logs never contain the key.

MCP tool errors (Milestone 4 `isError: true`) reach the model as tool failures, so it can correct and
retry. Real example from a live run: the model's first `get_boundary_values` call was malformed, the
server returned "Operator MIN requires an argument", and the retry succeeded.

### Testing seams

`LlmGateway` (the model) and `McpToolSource` (the MCP tools) are interfaces. Unit tests script a fake
model that calls fake tools; no network or key is needed. `McpToolInvocationLiveTest` drives the real MCP
server through Spring AI callbacks (skipped when port 8086 is closed). `LiveRequirementAnalysisTest`
calls the real model (opt-in via `TESTDATAIQ_LIVE_LLM=true`).

### Known limitations

- The model must support tool calling, and the OpenRouter account must allow it. In live verification
  a model that the workspace guardrail blocked (`openai/gpt-4o-mini`) was replaced by `anthropic/claude-haiku-4.5`, which worked.
- One invalid proposed rule rejects the whole analysis. The model sometimes invents a field (a live run
  produced `loyaltyTier`); it is rejected rather than moved to `unsupportedRequirements`.
- Whether the model calls `get_boundary_values` cannot be forced; it is reported as a warning. The
  boundary result is used by the model to self-check, not copied into the output.
- Output depends on the model. Temperature 0 reduces but does not remove variation between runs.
- Rules are limited to the six fields and nine operators. Cross-field rules and formats beyond email
  are reported as unsupported.
- There is no authentication, rate limiting or conversation memory. Each call is independent.
- The scenario summary is planned for up to 100 records; generating data from an analysis is not exposed yet.

## Data generation API (Milestone 6)

Package `com.testdataiq.backend.generation.api`. Endpoint: `POST /api/generate` (contract in
[API_CONTRACT.md](API_CONTRACT.md)).

- **Input path.** `DataGenerationController` (HTTP only) passes the request to `DataGenerationService`.
  The service validates the plan in order: rules (each through `RuleParser`, then `RuleSet.of` for
  contradictions), `recordCount` (1..100), `categories` (`ScenarioCategory.parse`), `seed` (present).
  Every problem is reported with a stable code. Nothing is trusted, and there is no field that accepts
  code or expressions.
- **Engine.** The validated `RuleSet` goes into the existing `CustomerDataGenerator`, which plans scenarios
  with `ScenarioPlanner`, generates records, validates the dataset with `ValidationEngine`, and assesses
  each record. The service adds no generation or validation logic. Its response mapping adds only
  presentation: flat rows, decimal strings, and per-rule violation counts.
- **No AI in the path.** `DataGenerationService` depends only on `CustomerDataGenerator`. A test checks
  that its constructor and fields have no type from the `ai` package and none from MCP. Live verification
  ran with the backend started without an MCP server, and with outbound HTTPS routed to a dead proxy:
  generation still returned HTTP 200.
- **Determinism.** The response has no timestamps and no random IDs. The generator derives all randomness
  from the seed and the record index. Two identical requests return byte-identical bodies (tested and
  checked live).
- **Human approval.** The MVP approval is a React step. The backend validates the submitted plan but
  cannot prove a person approved it; the API documents this and does not claim otherwise.

Error codes map to HTTP statuses in `ApiErrorCode`: 400 for malformed or out-of-range input, 422 for
rules that are invalid, contradictory, or unsatisfiable, and 500 for engine failures. Malformed JSON and
fractional numbers (`recordCount: 5.5`) return `MALFORMED_REQUEST`; the backend sets
`spring.jackson.deserialization.accept-float-as-int=false` so they are not silently truncated.

## React frontend (Milestone 7)

Location: `frontend/`. React 19, TypeScript, Vite 8. The Vite dev server proxies `/api` to the backend on `:8085`.

- **Layers.** `src/api/` holds the types (mirroring the backend DTOs in `docs/API_CONTRACT.md`) and the single
  `fetch` client. `src/domain/` holds pure logic: form parsing and validation (`requirementForm.ts`) and plan
  approval (`approval.ts`). `src/components/` holds presentational components. `src/App.tsx` owns the workflow state.
- **Workflow.** Requirements, then analysis (`POST /api/analysis/requirements`), then plan review and approval,
  then generation (`POST /api/generate`), then results. Generation sends the rules the user approved, not a
  re-analysis, and the frontend never calls the LLM.
- **Approval.** Approval is a browser-side record of the analysed requirements and the rules shown. Editing the
  requirements makes the approval stale and clears the results. Changing only the dataset name does not clear
  approval. The backend cannot verify approval, and the UI says so only in documentation, not as a claim of
  enforcement.
- **Errors.** `ApiError` carries the backend `error` code, message, and details. Network and non-JSON failures
  map to `NETWORK_ERROR` and `HTTP_<status>`. A success body that does not match the contract is `INVALID_RESPONSE`.
  Backend text is rendered as text, never as HTML.
- **Secrets.** The frontend holds no credentials. `OPENROUTER_API_KEY` is read only by the backend.
- **Seed.** The backend requires a seed. An empty seed field means the UI generates one and displays it with the results.
- **Testing.** Vitest with jsdom and Testing Library. `src/App.test.tsx` mocks `src/api/client.ts`. The component
  and domain tests need no network. `src/test/fixtures.ts` holds response fixtures shaped like the backend DTOs.

## Export (CSV and JSON, follow-up to Milestone 7)

Location: `frontend/src/domain/export.ts` (pure builders), `download.ts` (browser download),
`components/ExportPanel.tsx` (buttons). No backend endpoint was added.

- **Source of truth.** The builders read only the `GenerateResponse` in state. They do not call the API, the LLM, or
  MCP, and they do not regenerate. The download buttons only exist while that response is on screen.
- **CSV.** Fixed column order, RFC 4180 quoting, CRLF line endings, UTF-8 with a byte order mark. Text that could start a
  spreadsheet formula is prefixed with `'`; plain numbers are left alone.
- **JSON.** Dataset name, seed, record count, categories, the rules the generator used (echoed by the backend), records,
  per-record validation results, summary, coverage, mismatches, and provenance. No timestamps or secrets.
- **Filenames.** Built from the dataset name: lower-case ASCII, hyphens, at most 60 characters, falling back to `dataset`,
  plus `-seed-<seed>` and the extension. Path characters and control characters cannot reach the filename.
- **Download.** A Blob with the correct MIME type, a temporary object URL, and a hidden anchor click. The object URL is
  revoked one second later so the browser can start the download first.
- **Staleness.** Changing the requirements, dataset name, record count, categories, or seed clears the generation
  result (`App.tsx`, `RESULT_INPUTS`), so exports cannot show data for inputs that no longer match.

## Testing strategy

- Backend: JUnit 5 + Spring Boot Test; Mockito for unit tests.
- MCP server: Spring Boot Test.
- Frontend: Vitest.
