package com.testdataiq.backend.generation;

import com.testdataiq.backend.validation.Rule;
import com.testdataiq.backend.validation.RuleSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Assigns stable IDs ({@code R1}, {@code R2}, ...) to the rules of one {@link RuleSet}, in the
 * set's order. The IDs are used in scenarios, records and violation reports.
 */
public final class RuleCatalog {

    private final List<RuleReference> references;
    private final Map<Rule, String> idByRule;

    private RuleCatalog(List<RuleReference> references, Map<Rule, String> idByRule) {
        this.references = references;
        this.idByRule = idByRule;
    }

    public static RuleCatalog of(RuleSet ruleSet) {
        List<RuleReference> references = new ArrayList<>();
        Map<Rule, String> idByRule = new HashMap<>();
        int next = 1;
        for (Rule rule : ruleSet.rules()) {
            String id = "R" + next++;
            references.add(new RuleReference(id, rule, describe(rule)));
            idByRule.put(rule, id);
        }
        return new RuleCatalog(List.copyOf(references), Map.copyOf(idByRule));
    }

    public String idOf(Rule rule) {
        String id = idByRule.get(rule);
        if (id == null) {
            throw new IllegalArgumentException("rule is not part of this catalog: " + rule);
        }
        return id;
    }

    public List<RuleReference> references() {
        return references;
    }

    /** Human-readable description such as {@code age MIN 18}. */
    public static String describe(Rule rule) {
        String field = rule.field().fieldName();
        return switch (rule) {
            case Rule.Required r -> field + " REQUIRED";
            case Rule.Min m -> field + " MIN " + m.bound().toPlainString();
            case Rule.Max m -> field + " MAX " + m.bound().toPlainString();
            case Rule.MinLength m -> field + " MIN_LENGTH " + m.length();
            case Rule.MaxLength m -> field + " MAX_LENGTH " + m.length();
            case Rule.ExactLength e -> field + " EXACT_LENGTH " + e.length();
            case Rule.EmailFormat e -> field + " EMAIL_FORMAT";
            case Rule.Unique u -> field + " UNIQUE";
            case Rule.DigitsOnly d -> field + " DIGITS_ONLY";
        };
    }
}
