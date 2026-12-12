# TestDataIQ - MCP-Enabled Synthetic Test Data Generator

TestDataIQ is an AI-assisted engineering capstone project. It generates synthetic,
test-oriented data from user-described schemas, using an LLM (via OpenRouter) and an
MCP server that exposes schema and boundary-value tools.

> Status: the validation engine, deterministic data generator, MCP server, AI requirement analysis,
> data generation API, React workflow, and CSV and JSON export are implemented (Milestones 2-7 and the export
> follow-up). Work is not yet committed.
> See [docs/IMPLEMENTATION_PLAN.md](docs/IMPLEMENTATION_PLAN.md).

## Repository layout

| Path          | Purpose                                                        |
|---------------|----------------------------------------------------------------|
| `backend/`    | Spring Boot 4.1.1 REST API (Spring Web MVC, Spring AI, OpenRouter) |
| `mcp-server/` | Separate Spring Boot MCP server (Spring AI MCP server starter) |
| `frontend/`   | React 19 + TypeScript + Vite app (Vitest for tests)            |
| `docs/`       | PRD, architecture, implementation plan, API contract, known limitations |
| `samples/`    | Sample schemas and generated outputs (placeholder)             |

## Ports

| Service        | Port | Notes                                              |
|----------------|------|----------------------------------------------------|
| Backend        | 8085 | Spring Boot API, Actuator at `/actuator`           |
| MCP server     | 8086 | Spring Boot MCP server                             |
| Frontend (dev) | 5173 | Vite dev server; proxies `/api` to `http://localhost:8085` |

## Prerequisites

- Java 21
- Maven 3.9+
- Node.js 22+ and npm 10+

## Configuration and secrets

API keys are **never** stored in the repository. The backend reads its OpenRouter key from
the `OPENROUTER_API_KEY` environment variable.

1. Copy `.env.example` to `.env` if you want a local reference (`.env` is git-ignored).
2. Export the variable in your shell, or set it in your IDE run configuration:

   ```bash
   export OPENROUTER_API_KEY=...   # supply your own key; do not commit it
   ```

| Variable             | Required | Default | Purpose                                              |
|----------------------|----------|---------|------------------------------------------------------|
| `OPENROUTER_API_KEY` | yes      | -       | OpenRouter credential (server side only)             |
| `CHAT_MODEL`         | yes      | -       | OpenRouter model id. Must support **tool calling**   |
| `CHAT_TEMPERATURE`   | no       | `0.0`   | 0 to 2                                               |
| `CHAT_MAX_TOKENS`    | no       | `2000`  | positive whole number                                |

The backend **refuses to start**, with an "APPLICATION FAILED TO START" message naming the missing
variable, if `OPENROUTER_API_KEY` or `CHAT_MODEL` is missing or invalid. The key is never printed,
logged, or returned by the API. Tests use dummy placeholders instead.

## AI requirement analysis

`POST /api/analysis/requirements` turns natural-language requirements into validated rules and a
scenario summary. The LLM calls the MCP tools; Java validates everything it proposes.

```bash
# Terminal 1: MCP server.  Terminal 2: backend with your own key and a tool-calling model.
cd mcp-server && mvn spring-boot:run
cd backend && CHAT_MODEL=<model> mvn spring-boot:run

curl -s -H 'Content-Type: application/json' localhost:8085/api/analysis/requirements -d \
 '{"requirements":"Customer age must be between 18 and 65. Email must be unique. Balance cannot be negative."}'
```

The response lists `rules` (ids R1, R2, ...), a `scenarioSummary` from the existing planner,
`unsupportedRequirements`, `clarificationQuestions`, `warnings`, and `mcp` (status plus every tool
call and its outcome). Failures return `{"error": CODE, "message": ..., "details": [...]}`.
See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for the workflow, error codes and limitations.

An opt-in live test (spends API credits; needs mcp-server running):

```bash
cd backend && TESTDATAIQ_LIVE_LLM=true CHAT_MODEL=<model> mvn test -Dtest=LiveRequirementAnalysisTest
```

## Generate data from an approved plan

`POST /api/generate` produces validated synthetic customers from a rule plan. It calls no LLM and no
MCP tool, and the same request always returns the same bytes. Full contract, error codes and
examples: [docs/API_CONTRACT.md](docs/API_CONTRACT.md).

```bash
curl -s -H 'Content-Type: application/json' localhost:8085/api/generate -d '{
  "datasetName": "Customer Registration",
  "rules": [{"field":"age","operator":"MIN","value":"18"},{"field":"age","operator":"MAX","value":"65"},
            {"field":"email","operator":"UNIQUE"},{"field":"accountBalance","operator":"MIN","value":"0"}],
  "recordCount": 12, "categories": ["POSITIVE","NEGATIVE","BOUNDARY"], "seed": 2026 }'
```

The response has `records` (one row per customer with scenario ID, expected and actual validation,
violated rules, and MATCH or MISMATCH), `coverage` (with reasons for anything uncovered), `summary`,
and `mismatches`.

## Web UI

The React app at `http://localhost:5173` walks through six steps:

1. **Requirements.** Dataset name, plain-language rules, record count (1 to 100), scenario categories, and
   an optional seed. "Load customer registration example" fills in the sample. Mandatory inputs are checked
   before analysis.
2. **AI analysis.** Calls `/api/analysis/requirements`. Shows the extracted rules, unsupported requirements,
   clarification questions, warnings, scenario summary, and the MCP tool calls the backend reports. The UI
   does not claim MCP was used unless the backend reports tool invocations.
3. **Plan review.** Review the rules, then "Approve plan". Generation stays disabled until approval. Editing the
   requirements clears the approval; "Analyze again" re-runs the analysis. The approval is enforced in the
   browser only; the backend does not check it.
4. **Generate.** Calls `/api/generate` with the approved rules. The LLM is not called. If the seed was left empty,
   the seed used is shown with the results.
5. **Results.** Records with scenario IDs, expected and actual validation, MATCH or MISMATCH, violated rules,
   coverage (uncovered scenarios and reasons), mismatches, and summary statistics.
   **Download CSV** and **Download JSON** save the records shown. They are built in the browser from the same
   response, so they make no API call and do not regenerate data. Changing the requirements, record count,
   categories, seed, or dataset name clears the results and the download buttons.

### Export formats

- **CSV** (`<dataset>-seed-<seed>.csv`): one row per record with columns `customerId, customerName, age, email,
  mobileNumber, accountBalance, scenarioId, testCategory, expectedResult, actualResult, violatedRuleIds, matchStatus`.
  UTF-8 with a byte order mark (so spreadsheet applications read it correctly), CRLF line endings, RFC 4180 quoting.
  Text cells that could start a spreadsheet formula (`=`, `+`, `-`, `@`, tab, carriage return) are prefixed with an
  apostrophe. Plain numbers such as `-12.50` are not changed.
- **JSON** (`<dataset>-seed-<seed>.json`): dataset name, seed, record count, categories, rules, records, validation
  results, summary, coverage, mismatches, and provenance. No timestamps, keys, or prompts.

### Reproducibility

The same request gives the same records. Export is a pure function of the generation response, so downloading the
same results again produces identical files. The filename includes the seed so files from different runs do not
overwrite each other. Full details: [docs/API_CONTRACT.md](docs/API_CONTRACT.md), section 5.

### Export security

Downloads contain only the generation response. They contain no API keys, prompts, or model names, and nothing is
sent to a server. The filename is reduced to lower-case ASCII letters, digits, and hyphens. The
spreadsheet formula protection described above applies to CSV only.

Start the three processes as described under "Run locally". Frontend checks:

```bash
cd frontend
npx tsc -p tsconfig.app.json   # type check (the root tsconfig.json only references the app configs)
npm test                       # Vitest unit and workflow tests, API mocked
npm run build
```

## Build and verify

```bash
# Backend (installs the engine library that mcp-server depends on)
cd backend && mvn install

# MCP server (requires the backend installed above)
cd mcp-server && mvn verify

# Frontend
cd frontend && npm install && npm run build && npm test
```

## Run locally (development)

```bash
# Terminal 1 - backend on :8085 (requires OPENROUTER_API_KEY and CHAT_MODEL)
cd backend && mvn spring-boot:run

# Terminal 2 - MCP server on :8086
cd mcp-server && mvn spring-boot:run

# Terminal 3 - frontend on :5173 (proxies /api to :8085)
cd frontend && npm run dev
```

## Technology stack

- **Backend:** Java 21, Maven, Spring Boot 4.1.1, Spring Web MVC, Jakarta Validation,
  Spring Boot Actuator, Spring AI 2.0.1 (OpenAI-compatible client pointed at OpenRouter),
  Spring AI MCP client starter, JUnit 5, Mockito
- **MCP server:** Spring Boot 4.1.1, Spring AI 2.0.1 MCP server WebMVC starter
- **Frontend:** React 19, TypeScript, Vite, Vitest

## Documentation

- [docs/PRD.md](docs/PRD.md) - product scope and requirements
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) - components, dependencies, and version decisions
- [docs/IMPLEMENTATION_PLAN.md](docs/IMPLEMENTATION_PLAN.md) - phased delivery plan
