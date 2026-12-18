# TestDataIQ: Governance

This document describes what the code enforces today. Items marked **not implemented** are gaps, not policies.

## 1. Scope of data

- The generator produces **synthetic** records only. Names, emails and numbers are generated, not copied from real
  people. The Indian-name list used for readable test names is a fixed list in the source.
- No customer data is loaded, stored or sent by the generator. `/api/generate` reports `provenance.usesLlm = false`
  and `usesMcp = false`.
- The analysis path sends the **requirement text** the user typed, the system prompt, and retrieved knowledge chunks
  to OpenRouter. Users should not paste real customer data into requirements.

## 2. Secrets

| Item | Handling |
|------|----------|
| `OPENROUTER_API_KEY` | Read from the environment (Spring property `spring.ai.openai.api-key`). Not in source. |
| `.env` files | Git-ignored (`.gitignore` contains `*.env`). Only `.env.example` is tracked. |
| Errors returned to callers | Messages pass through a redaction pattern for `sk-...` keys and `Bearer` tokens (`SpringAiLlmGateway`). |
| Log audit | Not performed. The redaction pattern covers the gateway's error path only. |

**Action required:** the local `.env` (not tracked) still contains variables that the code does not read:
`GITHUB_PAT`, `GEMINI_API_KEY`, `ADMIN_TOKEN`, and several `COACH_*` settings from another project. A GitHub
token is a real credential. Remove the unused entries from the local `.env` and rotate the token if it was ever
shared. This document does not change `.env`.

## 3. Access control

- **Not implemented.** The backend and MCP server have no authentication or authorization. There is no
  `spring-boot-starter-security` dependency in either module.
- **No CORS configuration** is present in code. The browser reaches the backend through the Vite dev proxy.
- **No admin endpoints** exist. The `ADMIN_TOKEN` variable in the local `.env` is unused.
- Consequence: anyone who can reach port 8085 or 8086 can run analyses, which spend OpenRouter credit.
  Run the services on a trusted machine or network only.

## 4. Model governance

- The chat model is set by `CHAT_MODEL` and must support tool calling. The code maps OpenRouter responses to explicit
  error codes:
  - Tool calling unsupported: `OPENROUTER_MODEL_UNAVAILABLE` with guidance.
  - Guardrail or data-policy block: `OPENROUTER_MODEL_UNAVAILABLE` with guidance to change the account setting.
  - HTTP 401/403 style auth failure: `OPENROUTER_AUTH_FAILED`.
  - HTTP 429: `OPENROUTER_RATE_LIMITED`.
- Temperature defaults to 0.0 (`CHAT_TEMPERATURE`), and output is capped at 2,000 tokens (`CHAT_MAX_TOKENS`).
- A model change is a configuration change. It is not recorded in the application. Record the model used with each
  demonstration or evaluation result (the analysis response includes a `model` field).
- Free-tier models carry no service commitment. The verified model
  (`nvidia/nemotron-3-ultra-550b-a55b:free`) was used for one request only.

## 5. Cost controls

- Each live analysis makes at least one chat call and one embedding call (embedding only when retrieval runs).
- There is **no automatic retry** in the analysis path, and no budget limit or spend alert in the application.
- Indexing is off by default (`RAG_INDEX_ON_STARTUP=false`), so startup makes no embedding calls.
- The index is rebuilt only when its manifest does not match (model, dimensions, chunk size or document digest).

## 6. Auditability of an analysis

The analysis response records what happened, so a reviewer can check it:
- `rules`: the structured rules accepted by Java.
- `mcp`: the status (`USED`, and others) and every tool call with its outcome.
- `rag`: the status and the source IDs of retrieved chunks.
- `model`: the model used.
- `warnings`, `unsupportedRequirements`, `clarificationQuestions`.

The generator response records `seed`, `rules`, `categories`, and `provenance`.

## 7. Change control

- Code changes are tracked in git. At the time of writing the working tree has uncommitted changes (see
  [EVALUATION_REPORT.md](EVALUATION_REPORT.md)).
- No review or approval workflow is configured in the repository.

## 8. Known governance gaps

| Gap | Risk | Suggested owner action |
|-----|------|------------------------|
| No authentication | Unauthorized use and cost | Add authentication before any shared deployment |
| No spend limit | Runaway cost | Set an OpenRouter budget limit |
| Unused secrets in local `.env` | Credential exposure | Remove and rotate |
| No log audit | Unknown whether any secret reached a log | Review logs before sharing |
| Free model without SLA | Stalls during a demo | Use a paid model for production |
