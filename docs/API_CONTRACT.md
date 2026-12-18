# TestDataIQ - API Contract

Written for: engineers and the React developer building the MVP screens.

Base URL: `http://localhost:8085` (backend). All bodies are JSON. The backend validates every request;
the frontend is not trusted.

## 1. `POST /api/analysis/requirements` (Milestone 5)

Turns natural-language requirements into proposed rules and a scenario summary. The LLM calls the MCP
tools; Java validates the proposal. Calls the configured OpenRouter model (`CHAT_MODEL`).

Request:

```json
{"requirements": "Customer age must be between 18 and 65. Email must be unique. Account balance cannot be negative."}
```

Response `200`: `datasetName`, `rules` (`ruleId`, `field`, `operator`, `value`, `description`),
`scenarioSummary`, `unsupportedRequirements`, `clarificationQuestions`, `warnings`, `mcp`
(`status` USED or NOT_USED, `invocations`), `model`, and `rag` (added in Milestone 9).

`rag` reports the reference knowledge used for the analysis:
- `status`: `RETRIEVED`, `NO_MATCHES`, `CONTEXT_LIMIT` (passages were found but none fit the prompt limit),
  `INDEX_UNAVAILABLE`, `RETRIEVAL_FAILED`, or `EMPTY_QUERY`.
- `sources`: only the passages placed in the LLM prompt, in rank order. Each has `sourceId`,
  `documentName`, `chunkIndex`, and `similarityScore` (a number, or `null` when the store reports none).
  `sources` is empty for every status except `RETRIEVED` and `CONTEXT_LIMIT`.

```json
"rag": {
  "status": "RETRIEVED",
  "sources": [
    { "sourceId": "testdataiq-boundary-testing-v1", "documentName": "boundary-testing.md",
      "chunkIndex": 2, "similarityScore": 0.5878 }
  ]
}
```

Problems are also listed in `warnings`: `INDEX_UNAVAILABLE`, `RETRIEVAL_FAILED`, and `CONTEXT_LIMIT` each add a
warning. A successful retrieval and a plain `NO_MATCHES` add no warning. The analysis continues in every case.
The `rag` field is additive: clients that ignore it keep working.

The **approved plan** that the frontend submits to section 2 is the `rules` array from this response
(only `field`, `operator` and `value` are used).

Errors use the body in section 3. Codes: `INVALID_REQUIREMENTS` 400, `AI_NOT_CONFIGURED` 503,
`MCP_UNAVAILABLE` 503, `OPENROUTER_MODEL_UNAVAILABLE` 422, `TOOL_CALLING_UNSUPPORTED` 422,
`MCP_TOOLS_NOT_USED` 502, `INVALID_LLM_RESPONSE` 502, `INVALID_RULES` 422, `CONTRADICTORY_RULES` 422,
`NO_RULES_EXTRACTED` 422, `UNSATISFIABLE_RULES` 422, and provider codes `OPENROUTER_*` (502/429).

## 2. `POST /api/generate` (Milestone 6)

Generates validated synthetic customer records from an approved rule plan. **No LLM and no MCP tool is
called.** The response is deterministic: the same request gives byte-identical output.

### Request

```json
{
  "datasetName": "Customer Registration",
  "rules": [
    {
      "field": "age",
      "operator": "MIN",
      "value": "18"
    },
    {
      "field": "age",
      "operator": "MAX",
      "value": "65"
    },
    {
      "field": "email",
      "operator": "UNIQUE"
    },
    {
      "field": "accountBalance",
      "operator": "MIN",
      "value": "0"
    }
  ],
  "recordCount": 12,
  "categories": [
    "POSITIVE",
    "NEGATIVE",
    "BOUNDARY"
  ],
  "seed": 2026
}
```

| Field | Type | Required | Rules |
|---|---|---|---|
| `datasetName` | string | no | at most 120 characters; blank gives `Untitled dataset` |
| `rules` | array | yes | 1 to 50 items; each has `field`, `operator`, and `value` (string, only for MIN, MAX, MIN_LENGTH, MAX_LENGTH, EXACT_LENGTH; omit or null otherwise). Extra properties such as `ruleId` are ignored; IDs are assigned by the backend (R1, R2, ...) |
| `recordCount` | integer | yes | 1 to 100. Fractional numbers are rejected |
| `categories` | array of strings | yes | at least one of `POSITIVE`, `NEGATIVE`, `BOUNDARY`; exact, case-sensitive; duplicates collapse |
| `seed` | integer (64-bit) | yes | any value; the same seed gives the same output |

Supported fields: `customerId`, `customerName`, `age`, `email`, `mobileNumber`, `accountBalance`.
Supported operators: `REQUIRED`, `MIN`, `MAX`, `MIN_LENGTH`, `MAX_LENGTH`, `EXACT_LENGTH`, `EMAIL_FORMAT`,
`UNIQUE`, `DIGITS_ONLY`. Field and operator names are exact and case-sensitive.

### Response `200`

```json
{
  "datasetName": "Customer Registration",
  "recordCount": 12,
  "seed": 2026,
  "categories": [
    "POSITIVE",
    "NEGATIVE",
    "BOUNDARY"
  ],
  "summary": {
    "totalRecords": 12,
    "validRecords": 5,
    "invalidRecords": 7,
    "matchedRecords": 12,
    "mismatchedRecords": 0,
    "recordsByCategory": {
      "POSITIVE": 1,
      "NEGATIVE": 4,
      "BOUNDARY": 7
    },
    "violationsByRuleId": {
      "R1": 2,
      "R2": 2,
      "R3": 1,
      "R4": 2
    }
  },
  "rules": [
    {
      "ruleId": "R1",
      "field": "age",
      "operator": "MIN",
      "value": "18",
      "description": "age MIN 18"
    },
    {
      "ruleId": "R2",
      "field": "age",
      "operator": "MAX",
      "value": "65",
      "description": "age MAX 65"
    },
    {
      "ruleId": "R3",
      "field": "email",
      "operator": "UNIQUE",
      "value": null,
      "description": "email UNIQUE"
    },
    {
      "ruleId": "R4",
      "field": "accountBalance",
      "operator": "MIN",
      "value": "0",
      "description": "accountBalance MIN 0"
    }
  ],
  "records": [
    {
      "index": 0,
      "scenarioId": "POS-001",
      "category": "POSITIVE",
      "expectedResult": "VALID",
      "targetRuleId": null,
      "targetField": null,
      "scenarioMatch": "MATCH",
      "actualValid": true,
      "violatedRuleIds": [],
      "violationMessages": [],
      "mismatchReason": null,
      "customerId": "IZIYO6SA",
      "customerName": "Xzkdghsafntq",
      "age": 48,
      "email": "xsh4sc09a@x.io",
      "mobileNumber": "1692986279",
      "accountBalance": "4939.66"
    },
    {
      "index": 1,
      "scenarioId": "NEG-001",
      "category": "NEGATIVE",
      "expectedResult": "INVALID",
      "targetRuleId": "R1",
      "targetField": "age",
      "scenarioMatch": "MATCH",
      "actualValid": false,
      "violatedRuleIds": [
        "R1"
      ],
      "violationMessages": [
        "age must be >= 18"
      ],
      "mismatchReason": null,
      "customerId": "LB8XER9B",
      "customerName": "Ybyzcyrbdpbs",
      "age": 17,
      "email": "xgpkxefeb@x.io",
      "mobileNumber": "1261254127",
      "accountBalance": "2161.26"
    }
  ],
  "coverage": {
    "complete": false,
    "feasibleScenarios": 14,
    "coveredScenarios": 12,
    "uncovered": [
      {
        "scenarioId": "BND-008",
        "name": "Boundary: accountBalance MIN 0 (at MIN 0 (value 0.00))",
        "reason": "not covered: requested count 12 is smaller than the 14 feasible scenarios"
      },
      {
        "scenarioId": "BND-009",
        "name": "Boundary: accountBalance MIN 0 (just above MIN 0 (value 0.01))",
        "reason": "not covered: requested count 12 is smaller than the 14 feasible scenarios"
      }
    ]
  },
  "mismatches": [],
  "provenance": {
    "usesLlm": false,
    "usesMcp": false,
    "generator": "CustomerDataGenerator"
  }
}
```

Field notes:

- `records[]` holds one customer per row, with flat string/number values suitable for a table.
  `accountBalance` is a plain decimal string (for example `"4939.66"`), never a float.
- `scenarioMatch` is `MATCH` when the actual validation outcome equals the scenario's expectation;
  `MISMATCH` otherwise, with `mismatchReason`.
- `summary.violationsByRuleId` counts actual violations per rule ID, including rules with 0.
- `coverage.complete` is `true` only when nothing is uncovered. `uncovered` explains why each scenario
  was skipped: the planner cannot produce it, or the record count was smaller than the scenario count.
- `provenance.usesLlm` and `provenance.usesMcp` are `false`. They are set by the service design, not measured per request.

### Errors

Every error uses this body:

```json
{"error": "INVALID_RECORD_COUNT", "message": "recordCount must be between 1 and 100 (got 0)", "details": []}
```

Codes and status:

- `400`: `MALFORMED_REQUEST`, `MISSING_RULE_PLAN`, `RULE_PLAN_TOO_LARGE`, `INVALID_DATASET_NAME`,
  `INVALID_RECORD_COUNT`, `INVALID_CATEGORIES`, `INVALID_SEED`
- `422`: `INVALID_RULES`, `CONTRADICTORY_RULES`, `IMPOSSIBLE_CONSTRAINTS`, `NO_FEASIBLE_SCENARIOS`
- `500`: `GENERATION_FAILED`

Observed responses from the live backend:

| Case | HTTP | `error` | Example `details` |
|---|---|---|---|
| `recordCount` 0 or 101 | 400 | `INVALID_RECORD_COUNT` | `[]` (message: `recordCount must be between 1 and 100 (got 0)`) |
| `recordCount` 5.5 or `"five"` | 400 | `MALFORMED_REQUEST` | `[]` |
| no `rules` (or empty) | 400 | `MISSING_RULE_PLAN` | `[]` |
| unknown field `loyaltyTier` | 422 | `INVALID_RULES` | `["rules[0]: Unsupported field 'loyaltyTier'. Supported fields: customerId, customerName, age, email, mobileNumber, accountBalance"]` |
| `MIN 70` with `MAX 65` | 422 | `CONTRADICTORY_RULES` | `["age: MIN 70 is greater than MAX 65"]` |
| category `MAYBE` or `positive` | 400 | `INVALID_CATEGORIES` | `["Supported categories (case-sensitive): POSITIVE, NEGATIVE, BOUNDARY"]` |
| no `seed` | 400 | `INVALID_SEED` | `[]` |

### Approval

The MVP approval happens in React: the user reviews the plan and clicks Approve, then the frontend
submits the plan. **The backend cannot verify that a human approved it.** There is no approval record,
token, or authentication, so the approval is a UI step only.

## 5. Client-side export (no endpoint)

CSV and JSON downloads are built in the browser from the `POST /api/generate` response that is on screen. No
request is made, the LLM and MCP are not called, and nothing is regenerated. The backend contract is unchanged.

**CSV** (`text/csv;charset=utf-8`, filename `<dataset-slug>-seed-<seed>.csv`)

- Header, in this order: `customerId,customerName,age,email,mobileNumber,accountBalance,scenarioId,testCategory,expectedResult,actualResult,violatedRuleIds,matchStatus`
- One line per record in `records`, in generation order. `testCategory` is the record's `category`; `actualResult` is `VALID` or `INVALID` from `actualValid`; `violatedRuleIds` is joined with `;`; `matchStatus` is `MATCH` or `MISMATCH`.
- Fields follow RFC 4180: values containing commas, quotes, or line breaks are quoted with doubled quotes. Lines end with CRLF.
- The file starts with a UTF-8 byte order mark so spreadsheet applications read it as UTF-8.
- Null values are empty fields.
- Formula protection: a text value that begins with `=`, `+`, `-`, `@`, a tab, or a carriage return (after optional spaces) is prefixed with `'`. Plain numbers such as `-12.50` are not changed.

**JSON** (`application/json;charset=utf-8`, filename `<dataset-slug>-seed-<seed>.json`)

```json
{
  "datasetName": "Customer Registration",
  "seed": 2026,
  "recordCount": 12,
  "categories": ["POSITIVE", "NEGATIVE", "BOUNDARY"],
  "rules": [{ "ruleId": "R1", "field": "age", "operator": "MIN", "value": "18", "description": "..." }],
  "records": [{ "index": 0, "customerId": "...", "customerName": "...", "age": 48, "email": "...",
                "mobileNumber": "...", "accountBalance": "4939.66", "scenarioId": "POS-001", "testCategory": "POSITIVE" }],
  "validationResults": [{ "index": 0, "scenarioId": "POS-001", "expectedResult": "VALID", "actualResult": "VALID",
                          "actualValid": true, "matchStatus": "MATCH", "violatedRuleIds": [],
                          "violationMessages": [], "mismatchReason": null }],
  "summary": { "...": "as in the response" },
  "coverage": { "...": "as in the response" },
  "mismatches": [],
  "provenance": { "usesLlm": false, "usesMcp": false, "generator": "CustomerDataGenerator" }
}
```

- Every value comes from the generation response. No timestamps, request IDs, API keys, prompts, or model names are added.
- `index` is the zero-based record index from the response.
- Re-exporting the same response gives byte-identical files.

**Staleness.** Export is available only while the results for the current inputs are on screen. Changing the
requirements, the dataset name, the record count, the categories, or the seed clears the results, and the export
buttons disappear with them.

## 3. Common error body

`{"error": CODE, "message": string, "details": [string]}`. `error` is stable and safe to branch on;
`message` is for display; `details` lists each problem. The API never returns the OpenRouter key or
raw provider text (provider messages are sanitized).

## 4. Known limitations of the contract

- Numeric strings such as `"recordCount": "5"` are accepted (Jackson coerces them). The value is still
  range-checked. Fractional numbers and non-numeric strings are rejected.
- Unknown request properties are ignored, not rejected.
- Only 50 rules and 100 records are accepted per request.
- Output is generated values, not tied to a stored dataset: there is no ID or persistence. Export is done in the browser from this response (section 5); the backend has no export endpoint.
- No authentication, authorization, or rate limiting.
