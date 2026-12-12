package com.testdataiq.backend.validation;

import java.math.BigDecimal;

/**
 * Converts raw rule text (field name, operator name, optional argument) into a typed {@link Rule}.
 * Anything unsupported is rejected with an {@link InvalidRuleException} that lists what is accepted.
 */
public final class RuleParser {

    private RuleParser() {
    }

    /**
     * @param fieldName external field name, e.g. {@code customerId}
     * @param operatorName operator name, e.g. {@code MIN_LENGTH}
     * @param argument argument for operators that take one ({@code MIN}, {@code MAX},
     *                 {@code MIN_LENGTH}, {@code MAX_LENGTH}, {@code EXACT_LENGTH}); must be null otherwise
     */
    public static Rule parse(String fieldName, String operatorName, String argument) {
        Field field = Field.findByName(fieldName).orElseThrow(() -> new InvalidRuleException(
                "Unsupported field '" + fieldName + "'. Supported fields: " + Field.supportedNames()));
        Operator operator = Operator.findByName(operatorName).orElseThrow(() -> new InvalidRuleException(
                "Unsupported operator '" + operatorName + "'. Supported operators: " + Operator.supportedNames()));
        if (!field.supports(operator)) {
            throw new InvalidRuleException("Operator " + operator + " is not supported for field "
                    + field.fieldName() + " (" + field.type() + "). Supported operators for this field: "
                    + field.supportedOperators());
        }

        if (operator.takesArgument()) {
            requireArgument(operator, argument);
        } else if (argument != null) {
            throw new InvalidRuleException("Operator " + operator + " takes no argument, but got '" + argument + "'");
        }

        return switch (operator) {
            case REQUIRED -> new Rule.Required(field);
            case EMAIL_FORMAT -> new Rule.EmailFormat(field);
            case UNIQUE -> new Rule.Unique(field);
            case DIGITS_ONLY -> new Rule.DigitsOnly(field);
            case MIN -> new Rule.Min(field, parseDecimal(operator, argument));
            case MAX -> new Rule.Max(field, parseDecimal(operator, argument));
            case MIN_LENGTH -> new Rule.MinLength(field, parseLength(operator, argument));
            case MAX_LENGTH -> new Rule.MaxLength(field, parseLength(operator, argument));
            case EXACT_LENGTH -> new Rule.ExactLength(field, parseLength(operator, argument));
        };
    }

    private static void requireArgument(Operator operator, String argument) {
        if (argument == null || argument.isBlank()) {
            throw new InvalidRuleException("Operator " + operator + " requires an argument");
        }
    }

    private static BigDecimal parseDecimal(Operator operator, String argument) {
        try {
            return new BigDecimal(argument.strip());
        } catch (NumberFormatException e) {
            throw new InvalidRuleException(operator + " argument must be a decimal number, was '" + argument + "'");
        }
    }

    private static int parseLength(Operator operator, String argument) {
        try {
            return Integer.parseInt(argument.strip());
        } catch (NumberFormatException e) {
            throw new InvalidRuleException(operator + " argument must be a whole number, was '" + argument + "'");
        }
    }
}
