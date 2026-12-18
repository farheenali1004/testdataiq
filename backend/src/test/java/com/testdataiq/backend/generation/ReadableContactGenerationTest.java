package com.testdataiq.backend.generation;

import static com.testdataiq.backend.generation.GenerationFixtures.generate;
import static com.testdataiq.backend.generation.GenerationFixtures.standardRules;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.testdataiq.backend.validation.Field;
import com.testdataiq.backend.validation.Rule;
import com.testdataiq.backend.validation.RuleSet;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Focused tests for readable email and mobile generation. */
class ReadableContactGenerationTest {

    private static final String READABLE_EMAIL = "[a-z][a-z.]*[0-9]*@example\\.(com|org|net)";

    @Test
    void emailsUseReservedDomainsAndNameBasedLocalParts() {
        GenerationResult result = generate(standardRules(), 100, 21L, ScenarioCategory.POSITIVE);
        for (GeneratedRecord r : result.records()) {
            String email = r.record().email();
            assertTrue(email.matches(READABLE_EMAIL), email);
        }
    }

    @Test
    void tightLengthLimitFallsBackToShortDomainAndStaysValid() {
        RuleSet tight = RuleSet.of(List.of(
                new Rule.Required(Field.EMAIL),
                new Rule.EmailFormat(Field.EMAIL),
                new Rule.Unique(Field.EMAIL),
                new Rule.MaxLength(Field.EMAIL, 12)));
        GenerationResult result = generate(tight, 30, 8L, ScenarioCategory.POSITIVE);

        assertTrue(result.validation().isValid(), () -> "violations: " + result.validation().violations());
        Set<String> emails = new HashSet<>();
        for (GeneratedRecord r : result.records()) {
            String email = r.record().email();
            assertTrue(email.length() <= 12 && email.length() >= 6, email);
            assertTrue(emails.add(email), "duplicate " + email);
        }
    }

    @Test
    void mobileNumbersAreTenDigitsStartingWithSixToNine() {
        GenerationResult result = generate(standardRules(), 100, 17L, ScenarioCategory.POSITIVE);
        for (GeneratedRecord r : result.records()) {
            String mobile = r.record().mobileNumber();
            assertTrue(mobile.matches("[6-9][0-9]{9}"), mobile);
        }
    }

    @Test
    void uniqueMobileNumbersStayReadableAndDistinct() {
        List<Rule> rules = new ArrayList<>(standardRules().rules());
        rules.add(new Rule.Unique(Field.MOBILE_NUMBER));
        GenerationResult result = generate(RuleSet.of(rules), 100, 4L, ScenarioCategory.POSITIVE);

        Set<String> mobiles = new HashSet<>();
        for (GeneratedRecord r : result.records()) {
            String mobile = r.record().mobileNumber();
            assertTrue(mobile.matches("[6-9][0-9]{9}"), mobile);
            assertTrue(mobiles.add(mobile), "duplicate mobile " + mobile);
        }
        assertEquals(100, mobiles.size());
    }

    @Test
    void sameSeedGivesIdenticalRecords() {
        List<GeneratedRecord> first = generate(standardRules(), 12, 2026L,
                ScenarioCategory.POSITIVE, ScenarioCategory.NEGATIVE, ScenarioCategory.BOUNDARY).records();
        List<GeneratedRecord> second = generate(standardRules(), 12, 2026L,
                ScenarioCategory.POSITIVE, ScenarioCategory.NEGATIVE, ScenarioCategory.BOUNDARY).records();
        assertEquals(first, second);
    }

    @Test
    void twelveMixedRecordsMatchTheirScenarios() {
        GenerationResult result = generate(standardRules(), 12, 2026L,
                ScenarioCategory.POSITIVE, ScenarioCategory.NEGATIVE, ScenarioCategory.BOUNDARY);
        assertEquals(12, result.records().size());
        for (GeneratedRecord r : result.records()) {
            assertEquals(MatchStatus.MATCH, r.scenarioMatch(), () -> r.scenarioId() + ": " + r.mismatchReason());
        }
    }
}
