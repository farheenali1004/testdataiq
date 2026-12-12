package com.testdataiq.backend.generation;

import static com.testdataiq.backend.generation.GenerationFixtures.generate;
import static com.testdataiq.backend.generation.GenerationFixtures.standardRules;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.testdataiq.backend.validation.CustomerRecord;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class ReproducibilityTest {

    private static final ScenarioCategory[] ALL = ScenarioCategory.values();

    @Test
    void sameRuleSetCountSeedAndCategoriesGiveIdenticalResults() {
        GenerationResult first = generate(standardRules(), 100, 20260101L, ALL);
        GenerationResult second = generate(standardRules(), 100, 20260101L, ALL);

        assertEquals(first.records(), second.records());
        assertEquals(first.scenarios(), second.scenarios());
        assertEquals(first.uncoveredScenarios(), second.uncoveredScenarios());
        assertEquals(first.validation(), second.validation());
        assertEquals(first, second);
    }

    @Test
    void repeatedRunsInOneJvmAreIdentical() {
        GenerationResult reference = generate(standardRules(), 30, 1L, ScenarioCategory.POSITIVE, ScenarioCategory.NEGATIVE);
        for (int i = 0; i < 3; i++) {
            assertEquals(reference, generate(standardRules(), 30, 1L, ScenarioCategory.POSITIVE, ScenarioCategory.NEGATIVE));
        }
    }

    @Test
    void differentSeedsChangeTheRecordsButNotTheScenarioPlan() {
        GenerationResult a = generate(standardRules(), 40, 1L, ScenarioCategory.POSITIVE);
        GenerationResult b = generate(standardRules(), 40, 2L, ScenarioCategory.POSITIVE);

        assertEquals(a.scenarios(), b.scenarios(), "plan does not depend on the seed");
        assertEquals(a.coveredScenarioIds(), b.coveredScenarioIds());
        assertNotEquals(names(a), names(b), "different seeds should produce different data");
    }

    @Test
    void recordsDoNotDependOnTheRequestedCategoryOrder() {
        GenerationResult a = generate(standardRules(), 20, 9L, ScenarioCategory.NEGATIVE, ScenarioCategory.POSITIVE);
        GenerationResult b = generate(standardRules(), 20, 9L, ScenarioCategory.POSITIVE, ScenarioCategory.NEGATIVE);
        assertEquals(a.records(), b.records());
    }

    @Test
    void outputContainsNoTimestampsOrRandomIdentifiers() {
        GenerationResult result = generate(standardRules(), 15, 77L, ALL);
        for (GeneratedRecord r : result.records()) {
            assertTrue(r.scenarioId().matches("(POS|NEG|BND)-\\d{3}"), r.scenarioId());
            CustomerRecord c = r.record();
            assertTrue(c.customerId().matches("[A-Z0-9]+"), c.customerId());
        }
    }

    private static List<String> names(GenerationResult result) {
        return result.records().stream().map(r -> r.record().customerName()).collect(Collectors.toList());
    }
}
