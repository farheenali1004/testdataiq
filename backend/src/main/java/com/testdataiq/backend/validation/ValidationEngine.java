package com.testdataiq.backend.validation;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Deterministic, stateless rule evaluator. Has no dependency on Spring, AI, or MCP.
 *
 * <p>Semantics:
 * <ul>
 *   <li>{@link Rule.Required} fails when the value is null or, for text, blank.</li>
 *   <li>Every other rule is skipped when the value is null: absence is reported only by REQUIRED.</li>
 *   <li>Length rules count Unicode code points. Bounds are inclusive.</li>
 *   <li>{@link Rule.Unique} ignores null values. Numeric values compare by numeric value, so
 *       {@code 10.0} and {@code 10.00} are duplicates. Text compares exactly (case-sensitive).</li>
 * </ul>
 */
public final class ValidationEngine {

    // Local part, '@', one or more domain labels (each starting and ending with a letter or digit,
    // each followed by a dot), then a top-level label of 2+ letters.
    private static final Pattern EMAIL = Pattern.compile(
            "[A-Za-z0-9._%+-]+@(?:[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?\\.)+[A-Za-z]{2,}");
    private static final Pattern DIGITS = Pattern.compile("[0-9]+");

    public ValidationResult validate(RuleSet ruleSet, List<CustomerRecord> records) {
        Objects.requireNonNull(ruleSet, "ruleSet must not be null");
        Objects.requireNonNull(records, "records must not be null");

        List<Violation> violations = new ArrayList<>();
        Map<Field, Map<Object, Integer>> firstSeenByField = new EnumMap<>(Field.class);

        for (int row = 0; row < records.size(); row++) {
            CustomerRecord record = Objects.requireNonNull(records.get(row), "record must not be null");
            for (Rule rule : ruleSet.rules()) {
                if (rule instanceof Rule.Unique unique) {
                    checkUnique(unique, record, row, firstSeenByField, violations);
                    continue;
                }
                String message = check(rule, record);
                if (message != null) {
                    violations.add(new Violation(row, rule, message));
                }
            }
        }
        return new ValidationResult(records.size(), violations);
    }

    private static void checkUnique(Rule.Unique rule, CustomerRecord record, int row,
                                    Map<Field, Map<Object, Integer>> firstSeenByField, List<Violation> out) {
        Object value = record.valueOf(rule.field());
        if (value == null) {
            return;
        }
        Object key = value instanceof BigDecimal decimal ? decimal.stripTrailingZeros() : value;
        Map<Object, Integer> seen = firstSeenByField.computeIfAbsent(rule.field(), f -> new HashMap<>());
        Integer firstRow = seen.putIfAbsent(key, row);
        if (firstRow != null) {
            out.add(new Violation(row, rule, rule.field().fieldName()
                    + " must be unique; duplicate of row " + firstRow));
        }
    }

    /** Returns the violation message, or null when the rule passes. */
    private static String check(Rule rule, CustomerRecord record) {
        String name = rule.field().fieldName();
        Object value = record.valueOf(rule.field());

        if (rule instanceof Rule.Required) {
            return isMissing(value) ? name + " is required" : null;
        }
        if (value == null) {
            return null;
        }
        return switch (rule) {
            case Rule.Min min -> decimal(value).compareTo(min.bound()) < 0
                    ? name + " must be >= " + min.bound().toPlainString() : null;
            case Rule.Max max -> decimal(value).compareTo(max.bound()) > 0
                    ? name + " must be <= " + max.bound().toPlainString() : null;
            case Rule.MinLength min -> length(value) < min.length()
                    ? name + " must be at least " + characters(min.length()) : null;
            case Rule.MaxLength max -> length(value) > max.length()
                    ? name + " must be at most " + characters(max.length()) : null;
            case Rule.ExactLength exact -> length(value) != exact.length()
                    ? name + " must be exactly " + characters(exact.length()) : null;
            case Rule.EmailFormat email -> EMAIL.matcher((String) value).matches()
                    ? null : name + " must be a valid email address";
            case Rule.DigitsOnly digits -> DIGITS.matcher((String) value).matches()
                    ? null : name + " must contain only digits 0-9";
            case Rule.Required required -> null;   // handled above
            case Rule.Unique unique -> null;       // dataset-level, handled in checkUnique
        };
    }

    private static boolean isMissing(Object value) {
        return value == null || (value instanceof String text && text.isBlank());
    }

    private static BigDecimal decimal(Object value) {
        if (value instanceof Integer integer) {
            return BigDecimal.valueOf(integer);
        }
        return (BigDecimal) value;
    }

    private static int length(Object value) {
        String text = (String) value;
        return text.codePointCount(0, text.length());
    }

    private static String characters(int count) {
        return count + (count == 1 ? " character" : " characters");
    }
}
