package com.testdataiq.backend.generation;

import static com.testdataiq.backend.generation.GenerationFixtures.generate;
import static com.testdataiq.backend.generation.GenerationFixtures.idOf;
import static com.testdataiq.backend.generation.GenerationFixtures.standardRules;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.testdataiq.backend.validation.CustomerRecord;
import com.testdataiq.backend.validation.Field;
import com.testdataiq.backend.validation.Rule;
import com.testdataiq.backend.validation.RuleSet;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class BoundaryGenerationTest {

    /** The standard rules have 18 boundary points: 3 each for age MIN/MAX, balance MIN, name min/max length, mobile exact. */
    private static final GenerationResult RESULT = generate(standardRules(), 18, 77L, ScenarioCategory.BOUNDARY);

    private static final Rule AGE_MIN = new Rule.Min(Field.AGE, new BigDecimal("18"));
    private static final Rule AGE_MAX = new Rule.Max(Field.AGE, new BigDecimal("65"));
    private static final Rule NAME_MIN_LENGTH = new Rule.MinLength(Field.CUSTOMER_NAME, 3);
    private static final Rule NAME_MAX_LENGTH = new Rule.MaxLength(Field.CUSTOMER_NAME, 50);
    private static final Rule MOBILE_EXACT = new Rule.ExactLength(Field.MOBILE_NUMBER, 10);
    private static final Rule BALANCE_MIN = new Rule.Min(Field.ACCOUNT_BALANCE, BigDecimal.ZERO);

    private static List<GeneratedRecord> recordsTargeting(Rule rule) {
        String id = idOf(RESULT, rule);
        return RESULT.records().stream()
                .filter(r -> r.targetRuleId().equals(Optional.of(id)))
                .toList();
    }

    private static Set<Integer> agesOf(List<GeneratedRecord> records) {
        return records.stream().map(r -> r.record().age()).collect(Collectors.toSet());
    }

    private static Set<Integer> lengthsOf(List<GeneratedRecord> records, Field field) {
        return records.stream().map(r -> textOf(r.record(), field).length()).collect(Collectors.toSet());
    }

    private static String textOf(CustomerRecord c, Field field) {
        return switch (field) {
            case CUSTOMER_ID -> c.customerId();
            case CUSTOMER_NAME -> c.customerName();
            case EMAIL -> c.email();
            case MOBILE_NUMBER -> c.mobileNumber();
            case AGE, ACCOUNT_BALANCE -> throw new IllegalArgumentException(field + " is not textual");
        };
    }

    @Test
    void ageBoundariesAreSeventeenEighteenNineteenAndSixtyFourSixtyFiveSixtySix() {
        Set<Integer> ages = agesOf(RESULT.records().stream()
                .filter(r -> r.targetRuleId().equals(Optional.of(idOf(RESULT, AGE_MIN)))
                        || r.targetRuleId().equals(Optional.of(idOf(RESULT, AGE_MAX))))
                .toList());
        assertEquals(Set.of(17, 18, 19, 64, 65, 66), ages);
    }

    @Test
    void ageMinBoundaryOutcomesMatchTheIntent() {
        for (GeneratedRecord r : recordsTargeting(AGE_MIN)) {
            int age = r.record().age();
            if (age == 17) {
                assertEquals(ExpectedResult.INVALID, r.expectedResult());
                assertEquals(List.of(idOf(RESULT, AGE_MIN)), r.violatedRuleIds());
            } else {
                assertEquals(ExpectedResult.VALID, r.expectedResult());
                assertTrue(r.violatedRuleIds().isEmpty(), "age " + age + " should be valid");
            }
            assertEquals(MatchStatus.MATCH, r.scenarioMatch(), () -> String.valueOf(r.mismatchReason()));
        }
        assertEquals(Set.of(17, 18, 19), agesOf(recordsTargeting(AGE_MIN)));
    }

    @Test
    void ageMaxBoundaryOutcomesMatchTheIntent() {
        assertEquals(Set.of(64, 65, 66), agesOf(recordsTargeting(AGE_MAX)));
        for (GeneratedRecord r : recordsTargeting(AGE_MAX)) {
            assertEquals(r.record().age() == 66, !r.violatedRuleIds().isEmpty(), "age " + r.record().age());
            assertEquals(MatchStatus.MATCH, r.scenarioMatch(), () -> String.valueOf(r.mismatchReason()));
        }
    }

    @Test
    void nameLengthBoundariesAreTwoThreeFourAndFortyNineFiftyFiftyOne() {
        assertEquals(Set.of(2, 3, 4), lengthsOf(recordsTargeting(NAME_MIN_LENGTH), Field.CUSTOMER_NAME));
        assertEquals(Set.of(49, 50, 51), lengthsOf(recordsTargeting(NAME_MAX_LENGTH), Field.CUSTOMER_NAME));
    }

    @Test
    void nameLengthBoundaryOutcomesMatchTheRules() {
        for (GeneratedRecord r : recordsTargeting(NAME_MIN_LENGTH)) {
            int len = r.record().customerName().length();
            assertEquals(len >= 3, r.violatedRuleIds().isEmpty(), "name length " + len);
            assertEquals(MatchStatus.MATCH, r.scenarioMatch(), () -> String.valueOf(r.mismatchReason()));
        }
        for (GeneratedRecord r : recordsTargeting(NAME_MAX_LENGTH)) {
            int len = r.record().customerName().length();
            assertEquals(len <= 50, r.violatedRuleIds().isEmpty(), "name length " + len);
            assertEquals(MatchStatus.MATCH, r.scenarioMatch(), () -> String.valueOf(r.mismatchReason()));
        }
    }

    @Test
    void balanceBoundariesAreMinusOneCentZeroAndOneCent() {
        List<BigDecimal> balances = recordsTargeting(BALANCE_MIN).stream()
                .map(r -> r.record().accountBalance()).toList();
        assertEquals(3, balances.size());
        assertTrue(balances.stream().anyMatch(b -> b.compareTo(new BigDecimal("-0.01")) == 0), balances.toString());
        assertTrue(balances.stream().anyMatch(b -> b.compareTo(BigDecimal.ZERO) == 0), balances.toString());
        assertTrue(balances.stream().anyMatch(b -> b.compareTo(new BigDecimal("0.01")) == 0), balances.toString());
        for (GeneratedRecord r : recordsTargeting(BALANCE_MIN)) {
            assertEquals(MatchStatus.MATCH, r.scenarioMatch(), () -> String.valueOf(r.mismatchReason()));
        }
    }

    @Test
    void exactLengthBoundariesAreNineTenAndEleven() {
        assertEquals(Set.of(9, 10, 11), lengthsOf(recordsTargeting(MOBILE_EXACT), Field.MOBILE_NUMBER));
    }

    @Test
    void everyBoundaryScenarioMatchesItsIntentAndNothingIsUncovered() {
        assertEquals(18, RESULT.records().size());
        assertEquals(18, RESULT.scenarios().size());
        assertEquals(0, RESULT.mismatchCount(), () -> RESULT.records().stream()
                .filter(r -> r.scenarioMatch() == MatchStatus.MISMATCH)
                .map(GeneratedRecord::mismatchReason).toList().toString());
        assertTrue(RESULT.uncoveredScenarios().isEmpty(), RESULT.uncoveredScenarios().toString());
    }

    @Test
    void boundariesExistOnlyForConfiguredRules() {
        RuleSet onlyAgeMin = RuleSet.of(List.of(new Rule.Min(Field.AGE, new BigDecimal("21"))));
        GenerationResult result = generate(onlyAgeMin, 3, 5L, ScenarioCategory.BOUNDARY);
        assertEquals(Set.of(20, 21, 22), result.records().stream()
                .map(r -> r.record().age()).collect(Collectors.toSet()));
        assertFalse(result.records().stream().anyMatch(r -> r.targetRuleId().isEmpty()));
    }

    @Test
    void fractionalIntegerBoundsUseTheNearestWholeNumbersInside() {
        RuleSet fractional = RuleSet.of(List.of(
                new Rule.Min(Field.AGE, new BigDecimal("17.5")),
                new Rule.Max(Field.AGE, new BigDecimal("18.5"))));
        GenerationResult result = generate(fractional, 6, 8L, ScenarioCategory.BOUNDARY);
        // ceil(17.5) = 18 is the first whole age in range; floor(18.5) = 18 is the last.
        assertEquals(Set.of(17, 18, 19), result.records().stream()
                .map(r -> r.record().age()).collect(Collectors.toSet()));
        assertTrue(result.records().stream().allMatch(r -> r.scenarioMatch() == MatchStatus.MATCH));
    }

    @Test
    void lengthBoundariesThatCannotStayValidEmailsAreNotGenerated() {
        // An email is at least 6 characters, so "just below MIN_LENGTH 3" (length 2) can only be
        // an invalid email, and so cannot violate MIN_LENGTH alone. Nothing is feasible.
        RuleSet email = RuleSet.of(List.of(
                new Rule.EmailFormat(Field.EMAIL),
                new Rule.MinLength(Field.EMAIL, 3)));
        GenerationException e = assertThrows(GenerationException.class,
                () -> generate(email, 3, 4L, ScenarioCategory.BOUNDARY));
        assertEquals(GenerationErrorCode.NO_FEASIBLE_SCENARIOS, e.error().code());
        assertFalse(e.error().details().isEmpty());
        assertTrue(e.error().details().stream().allMatch(d -> d.contains("violates")), e.error().details().toString());
    }
}
