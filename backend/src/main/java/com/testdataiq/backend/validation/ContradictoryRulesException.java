package com.testdataiq.backend.validation;

import java.util.List;
import java.util.stream.Collectors;

/** Thrown when a rule set cannot be satisfied by any value. Carries every detected conflict. */
public class ContradictoryRulesException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final transient List<RuleConflict> conflicts;

    public ContradictoryRulesException(List<RuleConflict> conflicts) {
        super("Contradictory rules: " + conflicts.stream()
                .map(RuleConflict::toString)
                .collect(Collectors.joining("; ")));
        this.conflicts = List.copyOf(conflicts);
    }

    public List<RuleConflict> conflicts() {
        return conflicts;
    }
}
