package com.testdataiq.backend.validation;

import java.util.Objects;

/** A contradiction between rules on the same field, with a plain-language reason. */
public record RuleConflict(Field field, String reason) {

    public RuleConflict {
        Objects.requireNonNull(field, "field must not be null");
        Objects.requireNonNull(reason, "reason must not be null");
    }

    @Override
    public String toString() {
        return field.fieldName() + ": " + reason;
    }
}
