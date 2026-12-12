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

## Testing strategy

- Backend: JUnit 5 + Spring Boot Test; Mockito for unit tests.
- MCP server: Spring Boot Test.
- Frontend: Vitest.
