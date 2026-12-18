# TestDataIQ - MCP-Enabled Synthetic Test Data Generator

TestDataIQ is an AI-assisted engineering capstone project. A tester describes customer validation
requirements in plain language; the system turns them into validated rules, plans test scenarios
(positive, negative and boundary), and generates reproducible synthetic customer records that are
checked against those rules.

> Status: the validation engine, deterministic data generator, MCP server, AI requirement analysis
> with RAG reference knowledge, data generation API, React workflow, and CSV and JSON export are
> implemented and committed on `main`.
> Development history and milestones: [docs/IMPLEMENTATION_PLAN.md](docs/IMPLEMENTATION_PLAN.md).

## Contents

1. [Business problem](#business-problem)
2. [Solution overview](#solution-overview)
3. [Repository layout](#repository-layout)
4. [Technology stack](#technology-stack)
5. [Architecture](#architecture)
6. [RAG architecture](#rag-architecture)
7. [MCP integration](#mcp-integration)
8. [Supported fields](#supported-fields)
9. [Environment configuration](#environment-configuration)
10. [Startup instructions](#startup-instructions)
11. [API endpoints](#api-endpoints)
12. [Using the web UI](#using-the-web-ui)
13. [Export formats](#export-formats)
14. [Testing commands](#testing-commands)
15. [Known limitations](#known-limitations)
16. [Documentation](#documentation)

## Business problem

Testers and developers need realistic, varied, edge-case-rich test data. Writing it by hand is slow,
and simple random generators rarely produce the boundary values that expose bugs (for example, age 17
and 18 around a minimum of 18). Requirements also arrive as prose ("age between 18 and 65, email must be
unique"), so someone has to translate them into precise rules before any data can be generated and
checked. TestDataIQ automates that translation and keeps the rules, not the language model, in charge of
what counts as valid.

## Solution overview

1. **Requirements in, rules out.** The user describes requirements in plain language. The backend asks an
   LLM (through OpenRouter) to propose rules. The LLM is required to call MCP tools to discover the
   supported fields and operators, and every proposed rule is parsed and checked by Java code before it is
   used.
2. **Scenario planning.** The existing planner turns the accepted rules into positive, negative and boundary
   scenarios, with the expected result of each.
3. **Approval.** The user reviews the extracted rules and approves them in the UI.
4. **Deterministic generation.** `POST /api/generate` builds customer records from the approved rules. It
   calls no LLM and no MCP tool. The same request and seed always return the same records.
5. **Checking and export.** Each record is validated by the same engine. Records whose actual result differs
   from the expected result are reported as `MISMATCH`, with reasons. Results download as CSV or JSON.

The LLM interprets text. Java decides validity.

## Repository layout

| Path          | Purpose                                                        |
|---------------|----------------------------------------------------------------|
| `backend/`    | Spring Boot 4.1.1 REST API: analysis, RAG, generation, validation engine (Spring Web MVC, Spring AI, OpenRouter) |
| `mcp-server/` | Separate Spring Boot MCP server exposing schema and boundary tools (Spring AI MCP server starter); depends on the backend library |
| `frontend/`   | React 19 + TypeScript + Vite app (Vitest for tests)            |
| `docs/`       | PRD, architecture, implementation plan, API contract, known limitations |
| `samples/`    | Reserved for sample schemas and generated outputs (currently empty) |

## Technology stack

- **Backend:** Java 21, Maven, Spring Boot 4.1.1, Spring Web MVC, Jakarta Validation, Spring Boot Actuator,
  Spring AI 2.0.1 (OpenAI-compatible chat and embedding clients pointed at OpenRouter), Spring AI
  `SimpleVectorStore` for RAG, Spring AI MCP client starter, Jackson 3, JUnit 5, Mockito
- **MCP server:** Java 21, Maven, Spring Boot 4.1.1, Spring AI 2.0.1 MCP server WebMVC starter
  (streamable HTTP transport)
- **Frontend:** React 19, TypeScript, Vite 8, Vitest 5, oxlint

## Architecture

Three processes run locally. The frontend talks only to the backend, and the backend is the only
component that calls OpenRouter or the MCP server.

```
Browser (5173) --/api--> Vite dev proxy --> Backend (8085)
                                             |-- OpenRouter: chat model (analysis) and embeddings (RAG)
                                             |-- MCP client --> MCP server (8086, /mcp)
                                             |-- Validation engine, scenario planner, generator (in-process)
```

Key components:

- `RequirementAnalysisController` / `RequirementAnalyzer`: the analysis workflow (`POST /api/analysis/requirements`).
- `SpringAiLlmGateway`: calls the chat model with the MCP tools attached and records each tool call.
- `KnowledgeIndexer` and `KnowledgeRetriever`: the RAG index and search (see below).
- `RuleParser`, `RuleSet`, `ValidationEngine`: Java validation of every proposed rule and of every generated record.
- `ScenarioPlanner`, `BoundaryAnalysis`, `CustomerDataGenerator`: deterministic planning and generation.
- `DataGenerationController` / `DataGenerationService`: `POST /api/generate`.

## RAG architecture

Retrieval-augmented generation gives the analysis prompt a small amount of reference knowledge about the
product's fields, operators, boundary-value testing and scenario categories. It only helps the model
understand terms. It cannot add fields or operators.

**Corpus.** Four curated Markdown files in `backend/src/main/resources/knowledge/`:
`supported-fields.md`, `validation-operators.md`, `boundary-testing.md`, `scenario-generation.md`. Each has a
`Source ID:` line that is stored as attribution metadata.

**Indexing (`KnowledgeIndexer`).**
- Documents are split into token-bounded chunks of 256 tokens (`TokenTextSplitter`).
- Each chunk is embedded with the embedding model (default `openai/text-embedding-3-small`, 1536 dimensions,
  via OpenRouter) and stored in an in-process `SimpleVectorStore`.
- The index is persisted to `RAG_INDEX_PATH` (default `data/rag/knowledge-index.json`, relative to the backend
  working directory), with a manifest next to it. The manifest records the embedding model, dimensions, chunk
  size, format version and a SHA-256 digest of the documents. The saved index is reused only when all of these
  still match. Otherwise it is rebuilt.
- Indexing happens at startup only when `RAG_INDEX_ON_STARTUP=true`. Indexing failures are logged and never
  stop the backend. Ordinary startup and the automated tests never call the embedding API.

**Retrieval (`KnowledgeRetriever`).**
- The query is the user's requirements text (capped at 4,000 characters).
- Top-K chunks (`RAG_TOP_K`, default 3, range 1-20) are returned if their cosine similarity is at least
  `RAG_MIN_SIMILARITY` (default 0.3).
- Each result carries an explicit status: `RETRIEVED`, `NO_MATCHES`, `EMPTY_QUERY`, `INDEX_UNAVAILABLE`
  or `RETRIEVAL_FAILED`. A failed lookup is never reported as an empty result.

**Use in the prompt (`RequirementAnalyzer`).**
- Whole chunks are added inside `<reference_context>` tags, in rank order, while they fit in 1,500 characters.
  Each chunk is labelled with its source ID, document and chunk index. Angle brackets are escaped so the text
  cannot close or open the prompt's own tags.
- The prompt states that reference text is data, and that the schema returned by `get_supported_schema` is
  authoritative.
- If retrieval is unavailable, analysis continues without reference text, and the warning explains why.

**Reporting.** The analysis response has a `rag` object: `status` plus the `sources` (source ID, document name,
chunk index, similarity score) that were actually used. The UI shows this in its "Retrieved knowledge" panel.

**Enabling it.** Set `RAG_INDEX_ON_STARTUP=true` when starting the backend (see [Startup instructions](#startup-instructions)).
Without it, the analysis still works, and `rag.status` is `INDEX_UNAVAILABLE`.

## MCP integration

The `mcp-server` module exposes the validation schema and boundary tools over the MCP streamable HTTP transport
at `http://localhost:8086/mcp` (the Spring AI default endpoint, per the comment in its `application.properties`).

| Tool | Read-only | Purpose |
|------|-----------|---------|
| `get_supported_schema` | yes | Lists the supported fields (type and allowed operators), operators (and whether each takes an argument), generation categories, and the record-count range. |
| `get_boundary_values` | yes | Takes a list of rules (`field`, `operator`, `argument`) and returns the boundary values for them, each with its expected result and target rule. Unproducible boundaries are listed with a reason. Invalid input returns `isError: true` with the error code, so a calling model can correct it. |

**How the backend uses MCP.**
- The backend connects with the Spring AI MCP client to `http://localhost:8086`, under the connection name
  `testdataiq`. Connections are not opened at startup, so the backend starts even when the MCP server is down.
- Each analysis request initializes the clients and checks that both required tools are present. If the server
  cannot be reached, or a required tool is missing, the request fails with `MCP_UNAVAILABLE`.
- The chat model receives the MCP tools. The system prompt tells it to call `get_supported_schema` first and
  `get_boundary_values` when the rules contain bounds.
- Every tool call is recorded (tool, outcome). The analysis is rejected with `MCP_TOOLS_NOT_USED` if
  `get_supported_schema` was not called successfully. The response's `mcp` object reports `USED` or `NOT_USED`
  from the recorded calls, so the UI never claims MCP was used without evidence.

## Supported fields

These are the only fields a rule may use. Names are case-sensitive. Source: `Field.java` and `Operator.java`.

| Field | Type | Allowed operators |
|-------|------|-------------------|
| `customerId` | TEXT | REQUIRED, MIN_LENGTH, MAX_LENGTH, EXACT_LENGTH, DIGITS_ONLY, UNIQUE |
| `customerName` | TEXT | REQUIRED, MIN_LENGTH, MAX_LENGTH, EXACT_LENGTH, UNIQUE |
| `age` | INTEGER | REQUIRED, MIN, MAX, UNIQUE |
| `email` | TEXT | REQUIRED, MIN_LENGTH, MAX_LENGTH, EXACT_LENGTH, EMAIL_FORMAT, UNIQUE |
| `mobileNumber` | TEXT | REQUIRED, MIN_LENGTH, MAX_LENGTH, EXACT_LENGTH, DIGITS_ONLY, UNIQUE |
| `accountBalance` | DECIMAL | REQUIRED, MIN, MAX, UNIQUE |

**Operators** (nine in total):

| Operator | Takes argument | Meaning |
|----------|----------------|---------|
| `REQUIRED` | no | Fails when the value is absent (null), or blank for text |
| `MIN`, `MAX` | yes (number) | Lower or upper bound (inclusive) |
| `MIN_LENGTH`, `MAX_LENGTH`, `EXACT_LENGTH` | yes (whole number) | Length limits for text |
| `EMAIL_FORMAT` | no | Basic `local@domain.tld` format (see limitations) |
| `UNIQUE` | no | No two records share the value |
| `DIGITS_ONLY` | no | Text contains only digits |

Requirements that need other fields or operators are returned in `unsupportedRequirements`. They are not
silently dropped.

## Environment configuration

API keys are **never** stored in the repository. The backend reads its OpenRouter key from the
`OPENROUTER_API_KEY` environment variable and never prints, logs, or returns it.

1. Optionally copy `.env.example` to `.env` as a local reference. `.env` is git-ignored. Spring Boot does not
   read `.env` files, so the variables must be exported in your shell or set in your IDE run configuration.
2. Export the variables before starting the backend:

   ```bash
   export OPENROUTER_API_KEY=...   # supply your own key; do not commit it
   export CHAT_MODEL=...           # an OpenRouter model id that supports tool calling
   ```

| Variable             | Required | Default                              | Purpose |
|----------------------|----------|--------------------------------------|---------|
| `OPENROUTER_API_KEY` | yes      | -                                    | OpenRouter credential, used by chat and embeddings (server side only) |
| `CHAT_MODEL`         | yes      | -                                    | OpenRouter model id for requirement analysis. Must support **tool calling** |
| `CHAT_TEMPERATURE`   | no       | `0.0`                                | 0 to 2 |
| `CHAT_MAX_TOKENS`    | no       | `2000`                               | positive whole number |
| `EMBEDDING_MODEL`    | no       | `openai/text-embedding-3-small`      | Embedding model for RAG (1536 dimensions with the default) |
| `RAG_INDEX_ON_STARTUP` | no     | `false`                              | `true` builds or loads the knowledge index at startup (calls the embedding API) |
| `RAG_INDEX_PATH`     | no       | `data/rag/knowledge-index.json`      | Where the knowledge index is saved, relative to the backend working directory |
| `RAG_TOP_K`          | no       | `3`                                  | Chunks retrieved per analysis, 1 to 20 |
| `RAG_MIN_SIMILARITY` | no       | `0.3`                                | Minimum cosine similarity, -1 to 1 |

The backend **refuses to start**, with an "APPLICATION FAILED TO START" message naming the problem, if
`OPENROUTER_API_KEY` or `CHAT_MODEL` is missing, or if `CHAT_TEMPERATURE` or `CHAT_MAX_TOKENS` is out of range.
The RAG variables are validated when the retriever is created. Invalid `RAG_TOP_K` or `RAG_MIN_SIMILARITY` values
also stop startup.

Fixed values (in `application.properties`): backend port `8085`, MCP server port `8086`, and the MCP connection URL
`http://localhost:8086`. Frontend dev port `5173` is set in `frontend/vite.config.ts`.

## Startup instructions

**Prerequisites:** Java 21, Maven 3.9+, Node.js 22+ and npm 10+.

The MCP server depends on the backend's library jar, so install the backend once before the first MCP build:

```bash
cd backend && mvn install
```

Then start the three processes, each in its own terminal:

```bash
# Terminal 1 - MCP server on :8086 (no API key needed)
cd mcp-server && mvn spring-boot:run

# Terminal 2 - backend on :8085 (requires OPENROUTER_API_KEY and CHAT_MODEL, see above)
cd backend && mvn spring-boot:run

# Terminal 3 - frontend on :5173 (Vite proxies /api to :8085)
cd frontend && npm install && npm run dev
```

Open <http://localhost:5173>.

Optional: build the RAG index at startup. The first start calls the embedding API once and saves the index. Later
starts reuse it while the documents and settings are unchanged:

```bash
cd backend && RAG_INDEX_ON_STARTUP=true mvn spring-boot:run
```

The MCP server must be running before you run an analysis. The backend starts without it, but analysis returns
`MCP_UNAVAILABLE` until it is up.

## API endpoints

| Method | Path | Served by | Calls LLM or MCP? |
|--------|------|-----------|-------------------|
| `POST` | `/api/analysis/requirements` | backend (8085) | yes: chat model and MCP tools; RAG embeds the query |
| `POST` | `/api/generate` | backend (8085) | no |
| `GET`  | `/actuator/health` | backend (8085) | no |
| `POST` | `/mcp` | mcp-server (8086) | MCP streamable HTTP endpoint |

Analysis request and example:

```bash
# Terminal 1: MCP server.  Terminal 2: backend with your own key and a tool-calling model.
cd mcp-server && mvn spring-boot:run
cd backend && CHAT_MODEL=<model> mvn spring-boot:run

curl -s -H 'Content-Type: application/json' localhost:8085/api/analysis/requirements -d \
 '{"requirements":"Customer age must be between 18 and 65. Email must be unique. Balance cannot be negative."}'
```

The response lists `rules` (ids R1, R2, ...), a `scenarioSummary` from the existing planner,
`unsupportedRequirements`, `clarificationQuestions`, `warnings`, `mcp` (status plus every tool call and its
outcome), `model`, and `rag` (status plus the knowledge sources used). Requirements are limited to 4,000 characters
and 50 rules. Failures return `{"error": CODE, "message": ..., "details": [...]}`.
See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for the workflow and error codes.

Generation request and example (no LLM, no MCP):

```bash
curl -s -H 'Content-Type: application/json' localhost:8085/api/generate -d '{
  "datasetName": "Customer Registration",
  "rules": [{"field":"age","operator":"MIN","value":"18"},{"field":"age","operator":"MAX","value":"65"},
            {"field":"email","operator":"UNIQUE"},{"field":"accountBalance","operator":"MIN","value":"0"}],
  "recordCount": 12, "categories": ["POSITIVE","NEGATIVE","BOUNDARY"], "seed": 2026 }'
```

Rules: 1 to 50. `recordCount`: 1 to 100. `categories`: at least one of `POSITIVE`, `NEGATIVE`, `BOUNDARY`. `seed` is
required. The response has `records` (one row per customer with scenario ID, expected and actual validation,
violated rules, and MATCH or MISMATCH), `coverage` (with reasons for anything uncovered), `summary`, and
`mismatches`. The full contract and error codes are in [docs/API_CONTRACT.md](docs/API_CONTRACT.md).

## Using the web UI

The React app at `http://localhost:5173` walks through five steps (the labels shown in the UI are in parentheses):

1. **Requirements.** Dataset name, plain-language rules, record count (1 to 100), scenario categories, and
   an optional seed. "Start from a testing example" offers four ready-made examples (customer registration, KYC-style
   data validation, email uniqueness, boundary values). Choosing one fills the requirements and suggests a dataset name;
   it does not run analysis, and the text can be edited. Mandatory inputs are checked
   before analysis.
2. **AI analysis.** Calls `/api/analysis/requirements`. Shows the extracted rules, unsupported requirements,
   clarification questions, warnings, scenario summary, the retrieved knowledge, and the MCP tool calls the
   backend reports. The UI does not claim MCP was used unless the backend reports tool invocations.
3. **Plan review (Review & Approve).** Review the rules, then "Approve plan". Generation stays disabled until approval.
   Editing the requirements clears the approval; "Analyze again" re-runs the analysis. The approval is enforced
   in the browser only; the backend does not check it.
4. **Generate (Generate Data).** Calls `/api/generate` with the approved rules. The LLM is not called. If the seed was
   left empty, the seed used is shown with the results.
5. **Results (Results & Export).** Records with scenario IDs, expected and actual validation, MATCH or MISMATCH,
   violated rules, coverage (uncovered scenarios and reasons), mismatches, and summary statistics.
   **Download CSV** and **Download JSON** save the records shown. They are built in the browser from the same
   response, so they make no API call and do not regenerate data. Changing the requirements, record count,
   categories, seed, or dataset name clears the results and the download buttons.

## Export formats

- **CSV** (`<dataset>-seed-<seed>.csv`): one row per record with columns `customerId, customerName, age, email,
  mobileNumber, accountBalance, scenarioId, testCategory, expectedResult, actualResult, violatedRuleIds, matchStatus`.
  UTF-8 with a byte order mark (so spreadsheet applications read it correctly), CRLF line endings, RFC 4180 quoting.
  Text cells that could start a spreadsheet formula (`=`, `+`, `-`, `@`, tab, carriage return) are prefixed with an
  apostrophe. Plain numbers such as `-12.50` are not changed.
- **JSON** (`<dataset>-seed-<seed>.json`): dataset name, seed, record count, categories, rules, records, validation
  results, summary, coverage, mismatches, and provenance. No timestamps, keys, or prompts.

**Reproducibility.** The same request gives the same records. Export is a pure function of the generation response,
so downloading the same results again produces identical files. The filename includes the seed so files from
different runs do not overwrite each other. Details: [docs/API_CONTRACT.md](docs/API_CONTRACT.md), section 5.

**Export security.** Downloads contain only the generation response. They contain no API keys, prompts, or model
names, and nothing is sent to a server. The filename is reduced to lower-case ASCII letters, digits, and hyphens.
The spreadsheet formula protection described above applies to CSV only.

## Testing commands

Each component builds and tests with its own toolchain. None of the default test commands need an API key.

```bash
# Backend: unit tests (embedding and chat models are faked; no network calls)
cd backend && mvn test

# Backend: install the engine library, required before the MCP server build
cd backend && mvn install

# MCP server: tests and verification (requires the backend installed above)
cd mcp-server && mvn verify

# Frontend: type check, unit and workflow tests (API mocked), lint, production build
cd frontend && npx tsc -p tsconfig.app.json   # the root tsconfig.json only references the app configs
cd frontend && npm test
cd frontend && npm run lint
cd frontend && npm run build
```

Tests that need a running service skip themselves when it is absent:

- `McpServerConnectionTest` and `McpToolInvocationLiveTest` skip unless the MCP server is listening on port 8086.

Opt-in live tests (these call OpenRouter and spend API credits; the MCP server must be running):

```bash
# Live requirement analysis through the real model and MCP server
cd backend && TESTDATAIQ_LIVE_LLM=true CHAT_MODEL=<model> mvn test -Dtest=LiveRequirementAnalysisTest
```

## Known limitations

These are limits of the current code. Engine-level details (regex, defaults, UNIQUE on boundaries) are in
[docs/KNOWN_LIMITATIONS.md](docs/KNOWN_LIMITATIONS.md).

**Security and deployment**

- **No authentication or authorization.** The backend and MCP server have no security layer and no rate limiting.
  They are meant for local development. Do not expose them to a network.
- **No CORS configuration.** The UI works through the Vite dev proxy (same origin). Serving the built frontend
  from another origin would need backend changes.
- **Ports and the MCP URL are fixed** in `application.properties` and the Vite config. They cannot be changed by
  environment variable.
- **No production deployment setup** is included (no Dockerfile, no reverse proxy, no static file serving from the
  backend).

**Persistence and approval**

- **No database.** Generated data exists only in the API response and the browser until it is downloaded. The
  backend writes one file: the RAG index under `backend/data/rag/` (when indexing is enabled).
- **Approval is enforced only in the browser.** The generation endpoint does not check that a plan was approved.

**AI and RAG**

- **Analysis needs OpenRouter and a tool-calling model.** Without a key, a model, or the MCP server, analysis fails
  with a clear error. There is no offline analysis mode.
- **Model output is checked, not trusted.** A model that does not call `get_supported_schema` is rejected
  (`MCP_TOOLS_NOT_USED`), but the analysis quality still depends on the model. The live test is opt-in because
  results vary by model.
- **The RAG corpus is small.** Four curated documents (about 190 lines) are indexed. Retrieval is advisory only,
  and the reference text is capped at 1,500 characters.
- **RAG is off by default** and its index lives in process memory after startup. Retrieval needs the index to be
  loaded (`RAG_INDEX_ON_STARTUP=true`). An index file built with one embedding model is rebuilt, not reused, when the
  model changes.
- **Retrieval makes an extra embedding API call** for each analysis, if the index is loaded.

**Schema and generation**

- **Fixed schema.** Six fields and nine operators. Custom fields, nested objects, dates and other types are not supported.
  Requirements that need them appear in `unsupportedRequirements`.
- **Email format is a pragmatic regex**, not RFC 5322 (see [docs/KNOWN_LIMITATIONS.md](docs/KNOWN_LIMITATIONS.md), item 3).
- **Default ranges for unbounded fields.** When a field has no bound, generated `age` values are within 18 to 90 and
  generated `accountBalance` values are within 0.00 to 10,000.00. The validator does not enforce these ranges.
- **Partial coverage.** The record count (1 to 100) can be smaller than the number of scenarios. Uncovered scenarios
  are listed with reasons, not generated.
- **UNIQUE on boundary values** can produce repeated values once the record count exceeds the number of distinct
  boundary values. Those records are reported as `MISMATCH`.

**Repository**

- **`samples/` is empty** (only a placeholder file).
- **No license file** is included in the repository.
- Some code comments and docs still describe earlier milestones (for example, the `RagConfiguration` class comment
  says that no document is indexed there).

## Documentation

- [docs/PRD.md](docs/PRD.md) - product scope and requirements
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) - components, dependencies, and version decisions
- [docs/API_CONTRACT.md](docs/API_CONTRACT.md) - request and response contract, error codes
- [docs/RAG_ARCHITECTURE.md](docs/RAG_ARCHITECTURE.md) - knowledge base, embeddings, index reuse, retrieval
- [docs/KNOWN_LIMITATIONS.md](docs/KNOWN_LIMITATIONS.md) - system-level limitations and engine-level limitations with examples
- [docs/IMPLEMENTATION_PLAN.md](docs/IMPLEMENTATION_PLAN.md) - phased delivery plan
- [docs/GOVERNANCE.md](docs/GOVERNANCE.md) - data handling, secrets, access control, model and cost governance
- [docs/OBSERVABILITY.md](docs/OBSERVABILITY.md) - health checks, logs, analysis-level traces, gaps
- [docs/DEPLOYMENT_GUIDE.md](docs/DEPLOYMENT_GUIDE.md) - local start order, configuration, verification
- [docs/EVALUATION_REPORT.md](docs/EVALUATION_REPORT.md) - measured test, coverage, reproducibility and RAG results
- [docs/DEMO_SCRIPT.md](docs/DEMO_SCRIPT.md) - demonstration steps and fallback
- [docs/PANEL_QA.md](docs/PANEL_QA.md) - likely panel questions with grounded answers
- [specs/testdataiq/spec.md](specs/testdataiq/spec.md), [plan.md](specs/testdataiq/plan.md), [tasks.md](specs/testdataiq/tasks.md) - specification, plan and task status
- [frontend/README.md](frontend/README.md) - frontend notes
