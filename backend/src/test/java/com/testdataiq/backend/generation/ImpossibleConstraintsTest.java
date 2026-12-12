package com.testdataiq.backend.generation;

import static com.testdataiq.backend.generation.GenerationFixtures.generate;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.testdataiq.backend.validation.ContradictoryRulesException;
import com.testdataiq.backend.validation.Field;
import com.testdataiq.backend.validation.Rule;
import com.testdataiq.backend.validation.RuleSet;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class ImpossibleConstraintsTest {

    private static GenerationException generationFailure(RuleSet rules, int count, ScenarioCategory... categories) {
        return assertThrows(GenerationException.class, () -> generate(rules, count, 1L, categories));
    }

    @Test
    void contradictoryRulesAreRejectedBeforeGenerationStarts() {
        // Email must be at least 6 characters to match the format, but must be at most 5.
        assertThrows(ContradictoryRulesException.class, () -> RuleSet.of(List.of(
                new Rule.EmailFormat(Field.EMAIL),
                new Rule.MaxLength(Field.EMAIL, 5))));
    }

    @Test
    void balanceRangeWithoutAnyCentValueIsImpossible() {
        RuleSet rules = RuleSet.of(List.of(
                new Rule.Min(Field.ACCOUNT_BALANCE, new BigDecimal("10.001")),
                new Rule.Max(Field.ACCOUNT_BALANCE, new BigDecimal("10.009"))));
        GenerationException e = generationFailure(rules, 5, ScenarioCategory.POSITIVE);
        assertEquals(GenerationErrorCode.IMPOSSIBLE_CONSTRAINTS, e.error().code());
        assertTrue(e.getMessage().contains("no cent value"), e.getMessage());
    }

    @Test
    void ageBoundOutsideThe32BitIntegerRangeIsImpossibleAndDoesNotOverflow() {
        RuleSet rules = RuleSet.of(List.of(new Rule.Min(Field.AGE, new BigDecimal("3000000000"))));
        GenerationException e = generationFailure(rules, 3, ScenarioCategory.POSITIVE);
        assertEquals(GenerationErrorCode.IMPOSSIBLE_CONSTRAINTS, e.error().code());
    }

    @Test
    void hugeBoundsThatDoNotFitALongAreRejectedSafely() {
        RuleSet rules = RuleSet.of(List.of(new Rule.Min(Field.ACCOUNT_BALANCE, new BigDecimal("1E+30"))));
        GenerationException e = generationFailure(rules, 2, ScenarioCategory.POSITIVE);
        assertEquals(GenerationErrorCode.IMPOSSIBLE_CONSTRAINTS, e.error().code());
    }

    @Test
    void uniqueAgesCannotExceedTheSizeOfTheirDomain() {
        // Ages 18..65 offer 48 distinct values, so 60 unique records cannot be generated.
        RuleSet rules = RuleSet.of(List.of(
                new Rule.Min(Field.AGE, new BigDecimal("18")),
                new Rule.Max(Field.AGE, new BigDecimal("65")),
                new Rule.Unique(Field.AGE)));
        GenerationException e = generationFailure(rules, 60, ScenarioCategory.POSITIVE);
        assertEquals(GenerationErrorCode.IMPOSSIBLE_CONSTRAINTS, e.error().code());
        assertTrue(e.getMessage().contains("distinct values are needed"), e.getMessage());
    }

    @Test
    void uniqueEmailsCannotFitInAnEmailThatIsTooShort() {
        // Uniqueness for 100 records needs at least 2 suffix characters, and an email of length 6 has room for 1.
        RuleSet rules = RuleSet.of(List.of(new Rule.MaxLength(Field.EMAIL, 6)));
        GenerationException e = generationFailure(rules, 100, ScenarioCategory.POSITIVE);
        assertEquals(GenerationErrorCode.IMPOSSIBLE_CONSTRAINTS, e.error().code());
    }

    @Test
    void noFeasibleScenarioIsAStructuredFailure() {
        RuleSet nameOnly = RuleSet.of(List.of(new Rule.Required(Field.CUSTOMER_NAME)));
        GenerationException e = generationFailure(nameOnly, 5, ScenarioCategory.BOUNDARY);
        assertEquals(GenerationErrorCode.NO_FEASIBLE_SCENARIOS, e.error().code());
        assertTrue(e.error().details().isEmpty()
                || e.error().details().stream().allMatch(d -> d.contains("no value can violate")),
                e.error().details().toString());
    }

    @Test
    void noFeasibleNegativeScenarioForAnEmptyRuleSet() {
        RuleSet empty = RuleSet.of(List.of());
        GenerationException e = generationFailure(empty, 3, ScenarioCategory.NEGATIVE);
        assertEquals(GenerationErrorCode.NO_FEASIBLE_SCENARIOS, e.error().code());
    }

    @Test
    void emptyRuleSetStillGeneratesPositiveRecords() {
        GenerationResult result = generate(RuleSet.of(List.of()), 4, 1L, ScenarioCategory.POSITIVE);
        assertEquals(4, result.records().size());
        assertTrue(result.validation().isValid());
    }

    @Test
    void impossibleCountOfUniqueValuesStillTerminates() {
        // Exact capacity is valid; one more is not. This checks the run finishes rather than looping.
        RuleSet rules = RuleSet.of(List.of(
                new Rule.Min(Field.AGE, new BigDecimal("18")),
                new Rule.Max(Field.AGE, new BigDecimal("65")),
                new Rule.Unique(Field.AGE)));
        assertThrows(GenerationException.class, () -> generate(rules, 100, 3L, ScenarioCategory.POSITIVE));
    }
}
