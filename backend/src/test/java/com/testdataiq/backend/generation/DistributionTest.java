package com.testdataiq.backend.generation;

import static com.testdataiq.backend.generation.GenerationFixtures.generate;
import static com.testdataiq.backend.generation.GenerationFixtures.standardRules;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DistributionTest {

    private static Map<String, Integer> countsPerScenario(GenerationResult result) {
        Map<String, Integer> counts = new HashMap<>();
        for (GeneratedRecord r : result.records()) {
            counts.merge(r.scenarioId(), 1, Integer::sum);
        }
        return counts;
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 7, 13, 31, 50, 100})
    void recordsAreSpreadAcrossFeasibleScenariosWithCountsWithinOne(int count) {
        GenerationResult result = generate(standardRules(), count, 42L,
                ScenarioCategory.POSITIVE, ScenarioCategory.NEGATIVE, ScenarioCategory.BOUNDARY);
        Map<String, Integer> counts = countsPerScenario(result);

        assertEquals(count, result.records().size());
        int min = counts.values().stream().min(Integer::compare).orElseThrow();
        int max = counts.values().stream().max(Integer::compare).orElseThrow();
        assertTrue(max - min <= 1, "counts " + counts);
    }

    @Test
    void fullCoverageIsReportedOnlyWhenEveryFeasibleScenarioGotRecords() {
        GenerationResult result = generate(standardRules(), 100, 42L,
                ScenarioCategory.POSITIVE, ScenarioCategory.NEGATIVE, ScenarioCategory.BOUNDARY);
        Set<String> covered = new HashSet<>(result.coveredScenarioIds());
        Set<String> planned = new HashSet<>();
        result.scenarios().forEach(s -> planned.add(s.id()));

        assertEquals(planned, covered);
        assertTrue(result.uncoveredScenarios().isEmpty(), result.uncoveredScenarios().toString());
    }

    @Test
    void whenCountIsSmallerThanScenarioCountOnlyTheFirstScenariosAreCoveredAndTheRestAreReported() {
        GenerationResult result = generate(standardRules(), 5, 42L, ScenarioCategory.BOUNDARY);
        int feasible = result.scenarios().size();
        assertTrue(feasible > 5, "the boundary plan has " + feasible + " scenarios");

        assertEquals(5, result.records().size());
        assertEquals(5, result.coveredScenarioIds().size());
        assertEquals(feasible - 5, result.uncoveredScenarios().stream()
                .filter(u -> u.reason().startsWith("not covered: requested count 5")).count());

        Set<String> covered = new HashSet<>(result.coveredScenarioIds());
        for (UncoveredScenario u : result.uncoveredScenarios()) {
            assertFalse(covered.contains(u.scenarioId()), "reported as uncovered but also covered: " + u.scenarioId());
        }
    }

    @Test
    void everyFeasibleScenarioIsEitherCoveredOrReportedAsUncovered() {
        GenerationResult result = generate(standardRules(), 4, 42L, ScenarioCategory.values());
        Set<String> accounted = new HashSet<>(result.coveredScenarioIds());
        result.uncoveredScenarios().forEach(u -> accounted.add(u.scenarioId()));
        Set<String> planned = new HashSet<>();
        result.scenarios().forEach(s -> planned.add(s.id()));
        assertTrue(accounted.containsAll(planned));
    }

    @Test
    void scenarioCategoriesAreEachRepresentedWhenCountAllows() {
        GenerationResult result = generate(standardRules(), 50, 42L, ScenarioCategory.values());
        Set<ScenarioCategory> seen = new HashSet<>();
        result.records().forEach(r -> seen.add(r.category()));
        assertEquals(Set.of(ScenarioCategory.values()), seen);
    }

    @Test
    void scenarioIdsFollowTheirCategoryPrefix() {
        GenerationResult result = generate(standardRules(), 50, 42L, ScenarioCategory.values());
        for (GeneratedRecord r : result.records()) {
            String prefix = switch (r.category()) {
                case POSITIVE -> "POS-";
                case NEGATIVE -> "NEG-";
                case BOUNDARY -> "BND-";
            };
            assertTrue(r.scenarioId().startsWith(prefix), r.scenarioId());
        }
    }

    @Test
    void recordsReferenceOnlyScenariosThatWerePlanned() {
        GenerationResult result = generate(standardRules(), 60, 42L, ScenarioCategory.values());
        Set<String> planned = new HashSet<>();
        result.scenarios().forEach(s -> planned.add(s.id()));
        for (GeneratedRecord r : result.records()) {
            assertTrue(planned.contains(r.scenarioId()), r.scenarioId());
        }
        List<String> ids = result.records().stream().map(GeneratedRecord::scenarioId).toList();
        assertEquals(60, ids.size());
    }
}
