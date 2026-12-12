package com.testdataiq.backend.generation;

import com.testdataiq.backend.validation.RuleSet;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * A typed request to generate customer records.
 *
 * @param ruleSet    the validated rule set every record is checked against
 * @param recordCount number of records, 1 to 100 inclusive
 * @param seed       random seed; the same request always produces the same output
 * @param categories scenario categories to draw from
 */
public record GenerationRequest(RuleSet ruleSet, int recordCount, long seed, Set<ScenarioCategory> categories) {

    public static final int MIN_RECORD_COUNT = 1;
    public static final int MAX_RECORD_COUNT = 100;

    public GenerationRequest {
        if (ruleSet == null) {
            throw GenerationException.of(GenerationErrorCode.MISSING_PARAMETER,
                    "ruleSet is required", List.of());
        }
        if (categories == null || categories.isEmpty()) {
            throw GenerationException.of(GenerationErrorCode.MISSING_PARAMETER,
                    "at least one scenario category is required",
                    List.of("Supported categories: POSITIVE, NEGATIVE, BOUNDARY"));
        }
        if (recordCount < MIN_RECORD_COUNT || recordCount > MAX_RECORD_COUNT) {
            throw GenerationException.of(GenerationErrorCode.INVALID_RECORD_COUNT,
                    "recordCount must be between " + MIN_RECORD_COUNT + " and " + MAX_RECORD_COUNT
                            + ", was " + recordCount, List.of());
        }
        categories = Collections.unmodifiableSet(EnumSet.copyOf(categories));
    }
}
