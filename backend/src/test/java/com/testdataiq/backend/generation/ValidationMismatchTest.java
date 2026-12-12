package com.testdataiq.backend.generation;

import static com.testdataiq.backend.generation.GenerationFixtures.generate;
import static com.testdataiq.backend.generation.GenerationFixtures.idOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.testdataiq.backend.validation.Field;
import com.testdataiq.backend.validation.Rule;
import com.testdataiq.backend.validation.RuleSet;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ValidationMismatchTest {

    @Test
    void repeatedBoundaryValueOnUniqueFieldIsFlaggedAsMismatchWithAReason() {
        // Six boundary values, eight records. Records 6 and 7 repeat ages 17 and 18 from records 0 and 1,
        // so the engine reports UNIQUE on them. That violation is not intended, so both are mismatches.
        RuleSet rules = RuleSet.of(List.of(
                new Rule.Min(Field.AGE, new BigDecimal("18")),
                new Rule.Max(Field.AGE, new BigDecimal("65")),
                new Rule.Unique(Field.AGE)));
        GenerationResult result = generate(rules, 8, 12L, ScenarioCategory.BOUNDARY);

        String unique = idOf(result, new Rule.Unique(Field.AGE));
        GeneratedRecord repeatedFail = result.records().get(6);
        GeneratedRecord repeatedPass = result.records().get(7);

        assertEquals(17, repeatedFail.record().age());
        assertEquals(MatchStatus.MISMATCH, repeatedFail.scenarioMatch());
        assertTrue(repeatedFail.violatedRuleIds().contains(unique), repeatedFail.violatedRuleIds().toString());
        assertTrue(repeatedFail.mismatchReason().orElseThrow().contains(unique));

        assertEquals(18, repeatedPass.record().age());
        assertEquals(MatchStatus.MISMATCH, repeatedPass.scenarioMatch());
        assertEquals(List.of(unique), repeatedPass.violatedRuleIds());
        assertEquals(2, result.mismatchCount());
        assertEquals(6, result.matchedCount());
    }

    @Test
    void mismatchesAreStillReportedWithTheActualViolations() {
        RuleSet rules = RuleSet.of(List.of(
                new Rule.Min(Field.AGE, new BigDecimal("18")),
                new Rule.Max(Field.AGE, new BigDecimal("65")),
                new Rule.Unique(Field.AGE)));
        GenerationResult result = generate(rules, 8, 12L, ScenarioCategory.BOUNDARY);
        GeneratedRecord mismatch = result.records().get(6);
        assertEquals(mismatch.violatedRuleIds().size(), mismatch.violationMessages().size());
        assertFalse(mismatch.violationMessages().isEmpty());
        assertTrue(mismatch.mismatchReason().isPresent());
    }

    @Test
    void uniqueBoundaryMismatchesAreDetectedByTheEngineNotAssumed() {
        RuleSet rules = RuleSet.of(List.of(
                new Rule.Min(Field.AGE, new BigDecimal("18")),
                new Rule.Max(Field.AGE, new BigDecimal("65")),
                new Rule.Unique(Field.AGE)));
        GenerationResult result = generate(rules, 8, 12L, ScenarioCategory.BOUNDARY);
        long uniqueViolations = result.validation().violations().stream()
                .filter(v -> v.rule() instanceof Rule.Unique).count();
        assertEquals(2, uniqueViolations);
        assertEquals(2, result.mismatchCount());
    }

    @Test
    void assessorMatchesValidRecordsWithNoViolations() {
        ScenarioAssessor.Assessment a = ScenarioAssessor.assess(ExpectedResult.VALID, Optional.empty(), List.of());
        assertEquals(MatchStatus.MATCH, a.status());
        assertTrue(a.reason().isEmpty());
    }

    @Test
    void assessorFlagsValidExpectationWithAViolation() {
        ScenarioAssessor.Assessment a = ScenarioAssessor.assess(ExpectedResult.VALID, Optional.empty(), List.of("R2"));
        assertEquals(MatchStatus.MISMATCH, a.status());
        assertTrue(a.reason().orElseThrow().contains("R2"));
    }

    @Test
    void assessorMatchesInvalidRecordWhenOnlyTheTargetIsViolated() {
        ScenarioAssessor.Assessment a = ScenarioAssessor.assess(ExpectedResult.INVALID, Optional.of("R4"), List.of("R4"));
        assertEquals(MatchStatus.MATCH, a.status());
    }

    @Test
    void assessorFlagsExtraViolationsOnAnInvalidRecord() {
        ScenarioAssessor.Assessment a = ScenarioAssessor.assess(ExpectedResult.INVALID, Optional.of("R4"),
                List.of("R4", "R7"));
        assertEquals(MatchStatus.MISMATCH, a.status());
        assertTrue(a.reason().orElseThrow().contains("R7"));
    }

    @Test
    void assessorFlagsAnInvalidExpectationThatViolatedNothing() {
        ScenarioAssessor.Assessment a = ScenarioAssessor.assess(ExpectedResult.INVALID, Optional.of("R4"), Set.of());
        assertEquals(MatchStatus.MISMATCH, a.status());
        assertTrue(a.reason().orElseThrow().contains("no rule"));
    }

    @Test
    void assessorFlagsAnInvalidExpectationWithoutATargetRule() {
        ScenarioAssessor.Assessment a = ScenarioAssessor.assess(ExpectedResult.INVALID, Optional.empty(), List.of("R1"));
        assertEquals(MatchStatus.MISMATCH, a.status());
    }

    @Test
    void assessorDoesNotCountRepeatedViolationsOfTheSameRuleTwice() {
        ScenarioAssessor.Assessment a = ScenarioAssessor.assess(ExpectedResult.INVALID, Optional.of("R4"),
                List.of("R4", "R4"));
        assertEquals(MatchStatus.MATCH, a.status());
    }
}
