package com.testdataiq.backend.generation.api;

/** Error codes of the data generation API, with the HTTP status each one uses. */
public enum ApiErrorCode {
    MALFORMED_REQUEST(400),
    MISSING_RULE_PLAN(400),
    RULE_PLAN_TOO_LARGE(400),
    INVALID_DATASET_NAME(400),
    INVALID_RECORD_COUNT(400),
    INVALID_CATEGORIES(400),
    INVALID_SEED(400),
    INVALID_RULES(422),
    CONTRADICTORY_RULES(422),
    IMPOSSIBLE_CONSTRAINTS(422),
    NO_FEASIBLE_SCENARIOS(422),
    GENERATION_FAILED(500);

    private final int httpStatus;

    ApiErrorCode(int httpStatus) {
        this.httpStatus = httpStatus;
    }

    public int httpStatus() {
        return httpStatus;
    }
}
