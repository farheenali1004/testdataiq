# TestDataIQ: Observability

What can be observed today, and where. No metrics system, tracing or dashboards are configured.

## 1. Health checks

| Service | Endpoint | Expected result | Verified |
|---------|----------|-----------------|----------|
| Backend (8085) | `GET /actuator/health` | `{"groups":["liveness","readiness"],"status":"UP"}` | Yes, 2026-12-18 |
| MCP server (8086) | `POST /mcp` (MCP session required) | Bare `GET` returns 400; a session is needed. `tools/list` returns both tools | Yes, 2026-12-18 |
| Frontend (5173) | `GET /` | HTTP 200 from Vite | Yes, 2026-12-18 |

The backend's Actuator is included (`spring-boot-starter-actuator`). No `management.*` settings are in
`application.properties`, so only the defaults apply. Other Actuator endpoints are not confirmed exposed.

## 2. Logs

- Spring Boot logs to standard output of each process. The repository writes no log files.
- Key startup lines to check:
  - `Started TestDataIqBackendApplication` (backend ready).
  - `Knowledge index REUSED: 4 documents, 11 chunks` (RAG index loaded without rebuild), or `REBUILT` (embedding calls made).
  - `Started TestDataIqMcpServerApplication` (MCP ready).
- An MCP client line, `Server response with Protocol ... Info: Implementation[name=testdataiq-mcp-server ...]`, appears
  when the first analysis initializes the MCP connection.
- Failure lines: `ERROR` and `APPLICATION FAILED TO START`. The backend test run prints the startup-failure message
  intentionally in one test; it does not indicate a failure.

Three logs were captured during the 2026-12-18 service start: `backend.log`, `mcp.log` and `frontend.log`, in the
session scratch folder. They are not part of the repository, and the earlier three-minute browser run's log was not kept.

## 3. Analysis-level observability

Each analysis response carries its own trace, so a reviewer does not need the logs to see what happened:

| Field | What it shows |
|-------|---------------|
| `rag.status` | `RETRIEVED`, or another status when retrieval did not run |
| `rag.sources` | Source ID, document name, chunk index and similarity score for each chunk used |
| `mcp.status` | `USED` when tools were called |
| `mcp` tool list | Each tool name, outcome (`SUCCESS` or an error) and a detail for errors |
| `model` | The model ID used |
| `warnings` | Non-fatal issues |

Error responses use a stable `error` code (for example `MCP_UNAVAILABLE`, `MCP_TOOLS_NOT_USED`,
`OPENROUTER_RATE_LIMITED`) with a `message` and `details`. The code list is in
[API_CONTRACT.md](API_CONTRACT.md).

## 4. Timing

- The backend does not record per-request latency in a metric. The only timing evidence is the observed wall-clock
  time of a request, taken from the client side. For the 2026-12-18 live analysis: 10 seconds.
- An earlier browser analysis stayed pending for about three minutes. The cause was not confirmed because the
  backend log for that run was not kept. **Gap:** add request timing before relying on latency claims.

## 5. Gaps

| Gap | Effect |
|-----|--------|
| No metrics endpoint or registry configured | Cannot chart request counts, error rates or latency |
| No distributed tracing | Cannot follow a request across backend, MCP and OpenRouter |
| OpenRouter calls not logged individually at INFO | Individual model calls are visible only through the response |
| No log retention | Logs exist only in the terminal or the captured files |
| No alerting | Failures are noticed by the operator, not by the system |

## 6. Recommended minimum before a shared demo

1. Keep the backend and MCP terminals visible, or capture their output to files.
2. Check `/actuator/health` on both services before starting.
3. Record `rag.status`, `mcp.status` and the `model` field for each analysis shown.
