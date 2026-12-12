package com.testdataiq.backend.validation;

import java.util.Objects;

/**
 * One failed rule for one record.
 *
 * @param rowIndex zero-based index of the record in the dataset
 * @param rule     the rule that failed
 * @param message  human-readable description; does not echo the field value
 */
public record Violation(int rowIndex, Rule rule, String message) {

    public Violation {
        if (rowIndex < 0) {
            throw new IllegalArgumentException("rowIndex must be >= 0, was " + rowIndex);
        }
        Objects.requireNonNull(rule, "rule must not be null");
        Objects.requireNonNull(message, "message must not be null");
    }
}
