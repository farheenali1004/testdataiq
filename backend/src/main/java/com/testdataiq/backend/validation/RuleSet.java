package com.testdataiq.backend.validation;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;

/**
 * An immutable, contradiction-free set of rules. Exact duplicates are removed and the remaining
 * rules keep their original order, which determines the order of violations.
 */
public final class RuleSet {

    private final List<Rule> rules;

    private RuleSet(List<Rule> rules) {
        this.rules = rules;
    }

    /**
     * @throws ContradictoryRulesException if any combination of rules cannot be satisfied
     */
    public static RuleSet of(Collection<Rule> rules) {
        Objects.requireNonNull(rules, "rules must not be null");
        List<Rule> distinct = List.copyOf(new LinkedHashSet<>(rules));
        List<RuleConflict> conflicts = ContradictionDetector.detect(distinct);
        if (!conflicts.isEmpty()) {
            throw new ContradictoryRulesException(conflicts);
        }
        return new RuleSet(distinct);
    }

    /** Reports contradictions without throwing. Returns an empty list when the rules are consistent. */
    public static List<RuleConflict> findConflicts(Collection<Rule> rules) {
        Objects.requireNonNull(rules, "rules must not be null");
        return ContradictionDetector.detect(List.copyOf(new LinkedHashSet<>(rules)));
    }

    public List<Rule> rules() {
        return rules;
    }

    public int size() {
        return rules.size();
    }
}
