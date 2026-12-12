package com.testdataiq.backend.validation;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Finds rule combinations on the same field that no value can satisfy. Checks are per field and
 * deterministic: fields are visited in declaration order and conflicts are returned in that order.
 */
final class ContradictionDetector {

    /** Shortest string matched by {@link ValidationEngine}'s email pattern, e.g. {@code a@b.cc}. */
    static final int MIN_EMAIL_LENGTH = 6;

    private ContradictionDetector() {
    }

    static List<RuleConflict> detect(Collection<Rule> rules) {
        List<RuleConflict> conflicts = new ArrayList<>();
        for (Field field : Field.values()) {
            List<Rule> fieldRules = rules.stream().filter(r -> r.field() == field).toList();
            if (fieldRules.isEmpty()) {
                continue;
            }
            if (field.type() == Field.FieldType.TEXT) {
                checkText(field, fieldRules, conflicts);
            } else {
                checkNumeric(field, fieldRules, conflicts);
            }
        }
        return List.copyOf(conflicts);
    }

    private static void checkNumeric(Field field, List<Rule> rules, List<RuleConflict> out) {
        BigDecimal lower = null;
        BigDecimal upper = null;
        for (Rule rule : rules) {
            if (rule instanceof Rule.Min min) {
                lower = lower == null ? min.bound() : lower.max(min.bound());
            } else if (rule instanceof Rule.Max max) {
                upper = upper == null ? max.bound() : upper.min(max.bound());
            }
        }
        if (lower == null || upper == null) {
            return;
        }
        if (lower.compareTo(upper) > 0) {
            out.add(new RuleConflict(field,
                    "MIN " + lower.toPlainString() + " is greater than MAX " + upper.toPlainString()));
            return;
        }
        if (field.type() == Field.FieldType.INTEGER) {
            BigDecimal smallestWhole = lower.setScale(0, RoundingMode.CEILING);
            BigDecimal largestWhole = upper.setScale(0, RoundingMode.FLOOR);
            if (smallestWhole.compareTo(largestWhole) > 0) {
                out.add(new RuleConflict(field, "no whole number lies between MIN "
                        + lower.toPlainString() + " and MAX " + upper.toPlainString()));
            }
        }
    }

    private static void checkText(Field field, List<Rule> rules, List<RuleConflict> out) {
        int minLength = 0;
        Integer maxLength = null;
        boolean required = false;
        boolean email = false;
        Set<Integer> exactLengths = new TreeSet<>();

        for (Rule rule : rules) {
            switch (rule) {
                case Rule.Required r -> required = true;
                case Rule.EmailFormat e -> email = true;
                case Rule.MinLength m -> minLength = Math.max(minLength, m.length());
                case Rule.MaxLength m -> maxLength = smaller(maxLength, m.length());
                case Rule.ExactLength e -> {
                    exactLengths.add(e.length());
                    minLength = Math.max(minLength, e.length());
                    maxLength = smaller(maxLength, e.length());
                }
                default -> {
                    // Numeric, unique and digits rules do not constrain length.
                }
            }
        }
        // A REQUIRED text field must be non-blank, so it needs at least one code point.
        if (required) {
            minLength = Math.max(minLength, 1);
        }

        if (exactLengths.size() > 1) {
            out.add(new RuleConflict(field, "EXACT_LENGTH values disagree: " + exactLengths));
        } else if (maxLength != null && minLength > maxLength) {
            out.add(new RuleConflict(field, "minimum length " + minLength + " exceeds maximum length "
                    + maxLength + (required && minLength == 1 ? " (REQUIRED implies at least 1)" : "")));
        }

        if (email && maxLength != null && maxLength < MIN_EMAIL_LENGTH) {
            out.add(new RuleConflict(field, "EMAIL_FORMAT needs at least " + MIN_EMAIL_LENGTH
                    + " characters (e.g. a@b.cc) but the length rules allow at most " + maxLength));
        }
    }

    private static int smaller(Integer current, int candidate) {
        return current == null ? candidate : Math.min(current, candidate);
    }
}
