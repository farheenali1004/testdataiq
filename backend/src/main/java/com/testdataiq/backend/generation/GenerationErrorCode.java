package com.testdataiq.backend.generation;

/** Machine-readable reasons a generation request was rejected or could not complete. */
public enum GenerationErrorCode {
    /** A required parameter (rule set or categories) was not supplied. */
    MISSING_PARAMETER,
    /** The requested record count was outside 1..100. */
    INVALID_RECORD_COUNT,
    /** A scenario category name is not supported. */
    UNSUPPORTED_SCENARIO,
    /** The rule set cannot be satisfied for the requested record count, or a domain is empty. */
    IMPOSSIBLE_CONSTRAINTS,
    /** Every scenario in the requested categories is infeasible. */
    NO_FEASIBLE_SCENARIOS,
    /** A bounded generation step could not produce a value. */
    GENERATION_FAILED
}
