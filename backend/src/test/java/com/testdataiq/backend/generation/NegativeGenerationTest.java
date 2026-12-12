package com.testdataiq.backend.generation;

import static com.testdataiq.backend.generation.GenerationFixtures.generate;
import static com.testdataiq.backend.generation.GenerationFixtures.idOf;
import static com.testdataiq.backend.generation.GenerationFixtures.standardRules;
import static com.testdataiq.backend.generation.GenerationFixtures.targeting;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.testdataiq.backend.validation.Field;
import com.testdataiq.backend.validation.Rule;
import com.testdataiq.backend.validation.Violation;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Each negative scenario targets one rule. The record must violate that rule and nothing else.
 * The standard rule set has 12 rules, so 12 records give one negative record per rule.
 */
class NegativeGenerationTest {

    private static final GenerationResult RESULT = generate(standardRules(), 12, 2024L, ScenarioCategory.NEGATIVE);

    private static GeneratedRecord recordFor(Rule rule) {
        Optional<GeneratedRecord> found = targeting(RESULT, rule);
        assertTrue(found.isPresent(), "no negative record for " + rule);
        return found.get();
    }

    private static void assertOnlyViolated(GeneratedRecord r, Rule rule) {
        assertEquals(List.of(idOf(RESULT, rule)), r.violatedRuleIds(), "violations of record " + r.index());
        assertEquals(MatchStatus.MATCH, r.scenarioMatch(), () -> String.valueOf(r.mismatchReason()));
        assertEquals(ExpectedResult.INVALID, r.expectedResult());
        assertEquals(ScenarioCategory.NEGATIVE, r.category());
    }

    @Test
    void twelveRecordsCoverTwelveNegativeScenariosOnePerRule() {
        assertEquals(12, RESULT.records().size());
        assertEquals(12, RESULT.scenarios().size());
        assertEquals(12, RESULT.coveredScenarioIds().stream().distinct().count());
        assertEquals(12, RESULT.matchedCount());
        assertEquals(0, RESULT.mismatchCount());
    }

    @Test
    void ageBelowMinimumViolatesOnlyTheMinRule() {
        GeneratedRecord r = recordFor(new Rule.Min(Field.AGE, new BigDecimal("18")));
        assertTrue(r.record().age() < 18, "age " + r.record().age());
        assertOnlyViolated(r, new Rule.Min(Field.AGE, new BigDecimal("18")));
    }

    @Test
    void ageAboveMaximumViolatesOnlyTheMaxRule() {
        GeneratedRecord r = recordFor(new Rule.Max(Field.AGE, new BigDecimal("65")));
        assertTrue(r.record().age() > 65, "age " + r.record().age());
        assertOnlyViolated(r, new Rule.Max(Field.AGE, new BigDecimal("65")));
    }

    @Test
    void missingRequiredNameViolatesOnlyRequired() {
        GeneratedRecord r = recordFor(new Rule.Required(Field.CUSTOMER_NAME));
        assertNull(r.record().customerName());
        assertOnlyViolated(r, new Rule.Required(Field.CUSTOMER_NAME));
    }

    @Test
    void invalidEmailViolatesOnlyEmailFormat() {
        GeneratedRecord r = recordFor(new Rule.EmailFormat(Field.EMAIL));
        assertFalse(r.record().email().contains("@") && r.record().email().matches(".+@.+\\..+"),
                r.record().email());
        assertOnlyViolated(r, new Rule.EmailFormat(Field.EMAIL));
    }

    @Test
    void duplicateEmailViolatesUniqueOnlyAndPointsAtAnEarlierRecord() {
        Rule unique = new Rule.Unique(Field.EMAIL);
        GeneratedRecord r = recordFor(unique);
        assertOnlyViolated(r, unique);

        GeneratedRecord source = RESULT.records().get(0);
        assertTrue(r.index() > 0, "duplicate must come after its source");
        assertEquals(source.record().email(), r.record().email());

        List<Violation> uniqueViolations = RESULT.validation().violationsFor(Field.EMAIL).stream()
                .filter(v -> v.rule() instanceof Rule.Unique).toList();
        assertEquals(1, uniqueViolations.size());
        assertEquals(r.index(), uniqueViolations.get(0).rowIndex());
        assertEquals("email must be unique; duplicate of row 0", uniqueViolations.get(0).message());
    }

    @Test
    void negativeBalanceViolatesOnlyTheMinRule() {
        Rule minBalance = new Rule.Min(Field.ACCOUNT_BALANCE, BigDecimal.ZERO);
        GeneratedRecord r = recordFor(minBalance);
        assertTrue(r.record().accountBalance().signum() < 0, "balance " + r.record().accountBalance());
        assertEquals(new BigDecimal("-0.01"), r.record().accountBalance());
        assertOnlyViolated(r, minBalance);
    }

    @Test
    void invalidMobileLengthViolatesOnlyExactLength() {
        Rule exact = new Rule.ExactLength(Field.MOBILE_NUMBER, 10);
        GeneratedRecord r = recordFor(exact);
        // The planner takes the first feasible INVALID option, "just below EXACT_LENGTH 10", so length is 9.
        assertEquals(9, r.record().mobileNumber().length());
        assertOnlyViolated(r, exact);
    }

    @Test
    void missingRequiredMobileAndEmailAreReportedAsRequiredOnly() {
        GeneratedRecord mobile = recordFor(new Rule.Required(Field.MOBILE_NUMBER));
        assertNull(mobile.record().mobileNumber());
        assertOnlyViolated(mobile, new Rule.Required(Field.MOBILE_NUMBER));

        GeneratedRecord email = recordFor(new Rule.Required(Field.EMAIL));
        assertNull(email.record().email());
        assertOnlyViolated(email, new Rule.Required(Field.EMAIL));
    }

    @Test
    void digitsOnlyViolationKeepsTheRequiredLength() {
        Rule digits = new Rule.DigitsOnly(Field.MOBILE_NUMBER);
        GeneratedRecord r = recordFor(digits);
        assertEquals(10, r.record().mobileNumber().length());
        assertFalse(r.record().mobileNumber().matches("[0-9]+"), r.record().mobileNumber());
        assertOnlyViolated(r, digits);
    }

    @Test
    void violationMessagesNameTheFieldAndNeverEchoTheValue() {
        GeneratedRecord r = recordFor(new Rule.Min(Field.AGE, new BigDecimal("18")));
        assertEquals(List.of("age must be >= 18"), r.violationMessages());
        assertFalse(r.violationMessages().get(0).contains(String.valueOf(r.record().age())));
    }

    @Test
    void negativeRecordsLeaveEveryOtherFieldValid() {
        for (GeneratedRecord r : RESULT.records()) {
            assertEquals(1, r.violatedRuleIds().size(), "record " + r.index());
        }
    }

    @Test
    void negativeScenariosAreFeasibleOnlyWhenTheyViolateTheirTargetAlone() {
        for (Scenario s : RESULT.scenarios()) {
            assertEquals(ExpectedResult.INVALID, s.expectedResult(), s.id());
            assertTrue(s.targetRuleId().isPresent(), s.id());
            assertTrue(s.strategy().operator().isPresent(), s.id());
        }
    }
}
