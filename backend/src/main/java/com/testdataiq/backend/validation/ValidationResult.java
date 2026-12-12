package com.testdataiq.backend.validation;

import java.util.List;
import java.util.Objects;

/**
 * Structured outcome of validating a dataset. Violations are ordered by record index, then by
 * the order of rules in the {@link RuleSet}, so identical inputs always give identical output.
 */
public record ValidationResult(int recordCount, List<Violation> violations) {

    public ValidationResult {
        if (recordCount < 0) {
            throw new IllegalArgumentException("recordCount must be >= 0, was " + recordCount);
        }
        Objects.requireNonNull(violations, "violations must not be null");
        violations = List.copyOf(violations);
    }

    public boolean isValid() {
        return violations.isEmpty();
    }

    /** Violations that failed for a given field. */
    public List<Violation> violationsFor(Field field) {
        return violations.stream().filter(v -> v.rule().field() == field).toList();
    }
}
