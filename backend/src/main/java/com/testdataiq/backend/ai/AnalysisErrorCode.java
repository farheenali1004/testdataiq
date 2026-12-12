package com.testdataiq.backend.ai;

/** Structured error codes for requirement analysis, with the HTTP status the API uses for each. */
public enum AnalysisErrorCode {
    INVALID_REQUIREMENTS(400),
    AI_NOT_CONFIGURED(503),
    MCP_UNAVAILABLE(503),
    TOOL_CALLING_UNSUPPORTED(422),
    OPENROUTER_MODEL_UNAVAILABLE(422),
    MCP_TOOLS_NOT_USED(502),
    OPENROUTER_AUTH_FAILED(502),
    OPENROUTER_RATE_LIMITED(429),
    OPENROUTER_UNREACHABLE(502),
    OPENROUTER_FAILURE(502),
    INVALID_LLM_RESPONSE(502),
    INVALID_RULES(422),
    CONTRADICTORY_RULES(422),
    NO_RULES_EXTRACTED(422),
    UNSATISFIABLE_RULES(422);

    private final int httpStatus;

    AnalysisErrorCode(int httpStatus) {
        this.httpStatus = httpStatus;
    }

    public int httpStatus() {
        return httpStatus;
    }
}
