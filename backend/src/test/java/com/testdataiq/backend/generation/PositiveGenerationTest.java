package com.testdataiq.backend.generation;

import static com.testdataiq.backend.generation.GenerationFixtures.generate;
import static com.testdataiq.backend.generation.GenerationFixtures.standardRules;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.testdataiq.backend.validation.CustomerRecord;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PositiveGenerationTest {

    @Test
    void everyPositiveRecordSatisfiesEveryRule() {
        GenerationResult result = generate(standardRules(), 25, 42L, ScenarioCategory.POSITIVE);

        assertEquals(25, result.records().size());
        assertTrue(result.validation().isValid(), () -> "violations: " + result.validation().violations());
        for (GeneratedRecord r : result.records()) {
            assertTrue(r.actualValid());
            assertEquals(ExpectedResult.VALID, r.expectedResult());
            assertEquals(MatchStatus.MATCH, r.scenarioMatch());
            assertEquals(ScenarioCategory.POSITIVE, r.category());
            assertTrue(r.targetRuleId().isEmpty());
        }
    }

    @Test
    void agesStayInsideTheConfiguredRange() {
        GenerationResult result = generate(standardRules(), 60, 9L, ScenarioCategory.POSITIVE);
        for (GeneratedRecord r : result.records()) {
            int age = r.record().age();
            assertTrue(age >= 18 && age <= 65, "age " + age);
        }
    }

    @Test
    void balancesAreNonNegativeMonetaryValuesWithTwoDecimals() {
        GenerationResult result = generate(standardRules(), 60, 9L, ScenarioCategory.POSITIVE);
        for (GeneratedRecord r : result.records()) {
            BigDecimal balance = r.record().accountBalance();
            assertTrue(balance.signum() >= 0, "balance " + balance);
            assertTrue(balance.scale() <= 2, "balance scale " + balance);
        }
    }

    @Test
    void emailsAreValidAndDistinctAcrossTheDataset() {
        GenerationResult result = generate(standardRules(), 100, 3L, ScenarioCategory.POSITIVE);
        Set<String> emails = new HashSet<>();
        for (GeneratedRecord r : result.records()) {
            assertTrue(r.record().email().matches("[a-z0-9.]+@example\\.(com|org|net)"), r.record().email());
            assertTrue(emails.add(r.record().email()), "duplicate email " + r.record().email());
        }
        assertEquals(100, emails.size());
    }

    @Test
    void customerIdsAreDistinctAcrossTheDataset() {
        GenerationResult result = generate(standardRules(), 100, 5L, ScenarioCategory.POSITIVE);
        Set<String> ids = new HashSet<>();
        for (GeneratedRecord r : result.records()) {
            assertTrue(ids.add(r.record().customerId()), "duplicate id " + r.record().customerId());
        }
    }

    @Test
    void mobileNumbersHaveExactlyTenDigitsAndNamesRespectLengthBounds() {
        GenerationResult result = generate(standardRules(), 40, 11L, ScenarioCategory.POSITIVE);
        for (GeneratedRecord r : result.records()) {
            CustomerRecord c = r.record();
            assertTrue(c.mobileNumber().matches("[0-9]{10}"), c.mobileNumber());
            int nameLength = c.customerName().codePointCount(0, c.customerName().length());
            assertTrue(nameLength >= 3 && nameLength <= 50, "name length " + nameLength);
            assertFalse(c.customerName().isBlank());
        }
    }

    @Test
    void positiveDatasetValidatesCleanlyWithTheExistingEngine() {
        GenerationResult result = generate(standardRules(), 30, 1L, ScenarioCategory.POSITIVE);
        assertEquals(30, result.validation().recordCount());
        assertTrue(result.validation().isValid());
        assertEquals(0, result.mismatchCount());
        assertEquals(30, result.matchedCount());
    }
}
