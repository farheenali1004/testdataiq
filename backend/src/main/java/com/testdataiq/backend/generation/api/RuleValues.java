package com.testdataiq.backend.generation.api;

import com.testdataiq.backend.validation.Rule;

/** The operator argument of a rule as text, or null for operators that take none. */
final class RuleValues {

    private RuleValues() {
    }

    static String argumentOf(Rule rule) {
        return switch (rule) {
            case Rule.Min m -> m.bound().toPlainString();
            case Rule.Max m -> m.bound().toPlainString();
            case Rule.MinLength m -> String.valueOf(m.length());
            case Rule.MaxLength m -> String.valueOf(m.length());
            case Rule.ExactLength e -> String.valueOf(e.length());
            case Rule.Required r -> null;
            case Rule.EmailFormat e -> null;
            case Rule.Unique u -> null;
            case Rule.DigitsOnly d -> null;
        };
    }
}
