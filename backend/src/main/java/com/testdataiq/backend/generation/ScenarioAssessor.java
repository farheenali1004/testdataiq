package com.testdataiq.backend.generation;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;

/**
 * Compares a record's actual violations against the scenario's intent.
 *
 * <p>VALID scenarios match only when no rule is violated. INVALID scenarios match only when the
 * target rule is the sole violated rule. Any other outcome is a generation mismatch.
 */
public final class ScenarioAssessor {

    /** Outcome of comparing intent with actual validation. */
    public record Assessment(MatchStatus status, Optional<String> reason) {
    }

    private ScenarioAssessor() {
    }

    public static Assessment assess(ExpectedResult expected, Optional<String> targetRuleId,
                                    Collection<String> violatedRuleIds) {
        Set<String> actual = new LinkedHashSet<>(violatedRuleIds);
        if (expected == ExpectedResult.VALID) {
            return actual.isEmpty()
                    ? new Assessment(MatchStatus.MATCH, Optional.empty())
                    : mismatch("expected a valid record but it violated " + actual);
        }
        if (targetRuleId.isEmpty()) {
            return mismatch("expected an invalid record but the scenario has no target rule");
        }
        String target = targetRuleId.get();
        if (actual.equals(Set.of(target))) {
            return new Assessment(MatchStatus.MATCH, Optional.empty());
        }
        return mismatch("expected only " + target + " to be violated, but actually violated "
                + (actual.isEmpty() ? "no rule" : actual.toString()));
    }

    private static Assessment mismatch(String reason) {
        return new Assessment(MatchStatus.MISMATCH, Optional.of(reason));
    }
}
