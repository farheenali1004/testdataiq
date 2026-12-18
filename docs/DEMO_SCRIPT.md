# TestDataIQ: Demo Script

Length: the 6-minute live demonstration (slide 6 of the capstone deck). Overview, architecture and technical
highlights are presented from slides 1 to 5, and the panel Q&A uses the reference slides and [PANEL_QA.md](PANEL_QA.md).

The demo makes one live model call, with a fallback that makes no model call.

## Before the demo

1. Start the services (see [DEPLOYMENT_GUIDE.md](DEPLOYMENT_GUIDE.md)). Check health:
   - `http://localhost:8085/actuator/health` shows `UP`.
   - `http://localhost:5173` loads.
   - MCP server on port 8086 is listening.
2. Confirm the backend log shows `Knowledge index REUSED: 4 documents, 11 chunks`.
3. Confirm the model in use (`CHAT_MODEL`) and state it when showing the response.
4. Have the fallback request ready (step 5 below) in a second window.
5. **Do not** send the live analysis more than once. Free-tier calls may be slow or rate-limited.

## Script (6 minutes)

### 1. Check services (0.5 min)
Show the health result and the loaded frontend. Say: the index is loaded from disk, with no rebuild.

### 2. Analyse one requirement (1.5 min)
Type into the UI: *"Generate customer test data where age must be at least 18 and email must be valid."*
Point out in the response:
- Rules R1 (`age MIN 18`) and R2 (`email EMAIL_FORMAT`).
- `mcp.status = USED` and both tool calls with `SUCCESS`.
- `rag.status = RETRIEVED` with source IDs.
- `model`.

If the request is still pending after 60 seconds, **stop waiting** and go to step 5. Do not resend.

*Earlier verified run, for reference (not this demo):* the same request returned in 10 seconds on 2026-12-18.
See [EVALUATION_REPORT.md](EVALUATION_REPORT.md).

### 3. Approve the plan (1 min)
Review R1 and R2 in the UI and approve. Say: Generate stays disabled until a person approves. The approval is
held in the browser; the backend does not verify it (see [GOVERNANCE.md](GOVERNANCE.md)).

### 4. Generate 50 records (1.5 min)
Generate with rules age MIN 18, age MAX 65, email UNIQUE, accountBalance MIN 0, categories POSITIVE, NEGATIVE,
BOUNDARY, seed 2026, 50 records. Show:
- Coverage: 14 of 14 feasible scenarios.
- Mismatches: 0.
- Provenance: `usesLlm = false`.

Then run the same request again with seed 2026 and say the output is identical. Show `ReproducibilityTest` only if asked.

### 5. Fallback, if the live model stalls (1 min)
Skip analysis. Generate from the same rules through `POST /api/generate` (no model call). It shows the same coverage
and reproducibility. Say: the deterministic path keeps working when the model is unavailable.

Command:
```bash
curl -s -H 'Content-Type: application/json' localhost:8085/api/generate -d '{
  "datasetName": "Customer Registration",
  "rules": [{"field":"age","operator":"MIN","value":"18"},{"field":"age","operator":"MAX","value":"65"},
            {"field":"email","operator":"UNIQUE"},{"field":"accountBalance","operator":"MIN","value":"0"}],
  "recordCount": 50, "categories": ["POSITIVE","NEGATIVE","BOUNDARY"], "seed": 2026 }'
```

## After the demo

- Record which model, the time taken, and whether the live step succeeded. Do not present the earlier verified run as this demo.
- Stop the services if the machine is shared.

## Presenter notes

- Do not claim the browser demonstration was verified until it has been run and recorded.
- Quote test numbers as: backend 383 run (382 passed, 1 skipped), frontend 73 passed.
