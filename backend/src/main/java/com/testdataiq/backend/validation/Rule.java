package com.testdataiq.backend.validation;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * A single, strongly typed validation rule. Each variant carries exactly the argument its
 * operator needs, and its constructor rejects operators that do not apply to the field.
 */
public sealed interface Rule permits
        Rule.Required, Rule.Min, Rule.Max, Rule.MinLength, Rule.MaxLength,
        Rule.ExactLength, Rule.EmailFormat, Rule.Unique, Rule.DigitsOnly {

    Field field();

    Operator operator();

    private static void requireSupported(Field field, Operator operator) {
        Objects.requireNonNull(field, "field must not be null");
        if (!field.supports(operator)) {
            throw new InvalidRuleException("Operator " + operator + " is not supported for field "
                    + field.fieldName() + " (" + field.type() + ")");
        }
    }

    private static int requireNonNegative(int length, Operator operator) {
        if (length < 0) {
            throw new InvalidRuleException(operator + " length must be >= 0, was " + length);
        }
        return length;
    }

    /** The field must be present and, for text, not blank. */
    record Required(Field field) implements Rule {
        public Required {
            requireSupported(field, Operator.REQUIRED);
        }

        @Override
        public Operator operator() {
            return Operator.REQUIRED;
        }
    }

    /** Inclusive lower bound. Numeric fields only. */
    record Min(Field field, BigDecimal bound) implements Rule {
        public Min {
            requireSupported(field, Operator.MIN);
            Objects.requireNonNull(bound, "bound must not be null");
            bound = bound.stripTrailingZeros();
        }

        @Override
        public Operator operator() {
            return Operator.MIN;
        }
    }

    /** Inclusive upper bound. Numeric fields only. */
    record Max(Field field, BigDecimal bound) implements Rule {
        public Max {
            requireSupported(field, Operator.MAX);
            Objects.requireNonNull(bound, "bound must not be null");
            bound = bound.stripTrailingZeros();
        }

        @Override
        public Operator operator() {
            return Operator.MAX;
        }
    }

    /** Minimum number of Unicode code points. Text fields only. */
    record MinLength(Field field, int length) implements Rule {
        public MinLength {
            requireSupported(field, Operator.MIN_LENGTH);
            requireNonNegative(length, Operator.MIN_LENGTH);
        }

        @Override
        public Operator operator() {
            return Operator.MIN_LENGTH;
        }
    }

    /** Maximum number of Unicode code points. Text fields only. */
    record MaxLength(Field field, int length) implements Rule {
        public MaxLength {
            requireSupported(field, Operator.MAX_LENGTH);
            requireNonNegative(length, Operator.MAX_LENGTH);
        }

        @Override
        public Operator operator() {
            return Operator.MAX_LENGTH;
        }
    }

    /** Exact number of Unicode code points. Text fields only. */
    record ExactLength(Field field, int length) implements Rule {
        public ExactLength {
            requireSupported(field, Operator.EXACT_LENGTH);
            requireNonNegative(length, Operator.EXACT_LENGTH);
        }

        @Override
        public Operator operator() {
            return Operator.EXACT_LENGTH;
        }
    }

    /** Text must look like an email address. Email field only. */
    record EmailFormat(Field field) implements Rule {
        public EmailFormat {
            requireSupported(field, Operator.EMAIL_FORMAT);
        }

        @Override
        public Operator operator() {
            return Operator.EMAIL_FORMAT;
        }
    }

    /** No two records in the dataset may share the same non-null value for this field. */
    record Unique(Field field) implements Rule {
        public Unique {
            requireSupported(field, Operator.UNIQUE);
        }

        @Override
        public Operator operator() {
            return Operator.UNIQUE;
        }
    }

    /** Text must consist only of ASCII digits 0-9. Text fields only. */
    record DigitsOnly(Field field) implements Rule {
        public DigitsOnly {
            requireSupported(field, Operator.DIGITS_ONLY);
        }

        @Override
        public Operator operator() {
            return Operator.DIGITS_ONLY;
        }
    }
}
