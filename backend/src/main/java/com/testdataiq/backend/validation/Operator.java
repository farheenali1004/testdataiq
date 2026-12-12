package com.testdataiq.backend.validation;

import java.util.Arrays;
import java.util.Optional;
import java.util.stream.Collectors;

/** Operators supported by the validation engine. Names are matched exactly (case-sensitive). */
public enum Operator {

    REQUIRED(false),
    MIN(true),
    MAX(true),
    MIN_LENGTH(true),
    MAX_LENGTH(true),
    EXACT_LENGTH(true),
    EMAIL_FORMAT(false),
    UNIQUE(false),
    DIGITS_ONLY(false);

    private final boolean takesArgument;

    Operator(boolean takesArgument) {
        this.takesArgument = takesArgument;
    }

    /** Whether this operator requires an argument (a bound or a length). */
    public boolean takesArgument() {
        return takesArgument;
    }

    public static Optional<Operator> findByName(String name) {
        if (name == null) {
            return Optional.empty();
        }
        return Arrays.stream(values()).filter(o -> o.name().equals(name)).findFirst();
    }

    public static String supportedNames() {
        return Arrays.stream(values()).map(Enum::name).collect(Collectors.joining(", "));
    }
}
