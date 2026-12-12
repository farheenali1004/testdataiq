package com.testdataiq.backend.generation;

import com.testdataiq.backend.validation.Operator;
import java.util.Optional;

/**
 * How a scenario builds its target value. Each strategy names the validation operator it targets.
 * Strategies are data, not executable expressions.
 */
public enum GenerationStrategy {

    SATISFY_ALL(null),

    VIOLATE_REQUIRED(Operator.REQUIRED),
    VIOLATE_MIN(Operator.MIN),
    VIOLATE_MAX(Operator.MAX),
    VIOLATE_MIN_LENGTH(Operator.MIN_LENGTH),
    VIOLATE_MAX_LENGTH(Operator.MAX_LENGTH),
    VIOLATE_EXACT_LENGTH(Operator.EXACT_LENGTH),
    VIOLATE_EMAIL_FORMAT(Operator.EMAIL_FORMAT),
    VIOLATE_DIGITS_ONLY(Operator.DIGITS_ONLY),
    VIOLATE_UNIQUE(Operator.UNIQUE),

    BOUNDARY_MIN(Operator.MIN),
    BOUNDARY_MAX(Operator.MAX),
    BOUNDARY_MIN_LENGTH(Operator.MIN_LENGTH),
    BOUNDARY_MAX_LENGTH(Operator.MAX_LENGTH),
    BOUNDARY_EXACT_LENGTH(Operator.EXACT_LENGTH);

    private final Operator operator;

    GenerationStrategy(Operator operator) {
        this.operator = operator;
    }

    /** The validation operator this strategy targets; empty for {@link #SATISFY_ALL}. */
    public Optional<Operator> operator() {
        return Optional.ofNullable(operator);
    }

    static GenerationStrategy violationOf(Operator operator) {
        return switch (operator) {
            case REQUIRED -> VIOLATE_REQUIRED;
            case MIN -> VIOLATE_MIN;
            case MAX -> VIOLATE_MAX;
            case MIN_LENGTH -> VIOLATE_MIN_LENGTH;
            case MAX_LENGTH -> VIOLATE_MAX_LENGTH;
            case EXACT_LENGTH -> VIOLATE_EXACT_LENGTH;
            case EMAIL_FORMAT -> VIOLATE_EMAIL_FORMAT;
            case DIGITS_ONLY -> VIOLATE_DIGITS_ONLY;
            case UNIQUE -> VIOLATE_UNIQUE;
        };
    }

    static GenerationStrategy boundaryOf(Operator operator) {
        return switch (operator) {
            case MIN -> BOUNDARY_MIN;
            case MAX -> BOUNDARY_MAX;
            case MIN_LENGTH -> BOUNDARY_MIN_LENGTH;
            case MAX_LENGTH -> BOUNDARY_MAX_LENGTH;
            case EXACT_LENGTH -> BOUNDARY_EXACT_LENGTH;
            case REQUIRED, EMAIL_FORMAT, DIGITS_ONLY, UNIQUE ->
                    throw new IllegalArgumentException(operator + " has no boundary strategy");
        };
    }
}
