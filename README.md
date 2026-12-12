# TestDataIQ - MCP-Enabled Synthetic Test Data Generator

TestDataIQ is an AI-assisted engineering capstone project. It generates synthetic,
test-oriented data from user-described schemas, using an LLM (via OpenRouter) and an
MCP server that exposes schema and boundary-value tools.

> Status: **project initialization only.** No scenario generation, synthetic data
> generation, or UI features are implemented yet. See [docs/IMPLEMENTATION_PLAN.md](docs/IMPLEMENTATION_PLAN.md).

## Repository layout

| Path          | Purpose                                                        |
|---------------|----------------------------------------------------------------|
| `backend/`    | Spring Boot 4.1.1 REST API (Spring Web MVC, Spring AI, OpenRouter) |
| `mcp-server/` | Separate Spring Boot MCP server (Spring AI MCP server starter) |
| `frontend/`   | React 19 + TypeScript + Vite app (Vitest for tests)            |
| `docs/`       | PRD, architecture, and implementation plan                     |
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

The backend will not start without this variable, because Spring AI's OpenAI-compatible
starter requires a credential at startup. Tests use a dummy placeholder instead.

## Build and verify

```bash
# Backend (installs the engine library that mcp-server depends on)
cd backend && mvn install

# MCP server (requires the backend installed above)
cd mcp-server && mvn verify

# Frontend
cd frontend && npm install && npx tsc -b && npm run build && npm test
```

## Run locally (development)

```bash
# Terminal 1 - backend on :8085 (requires OPENROUTER_API_KEY)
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
