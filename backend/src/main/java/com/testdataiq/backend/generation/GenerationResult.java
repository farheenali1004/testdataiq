package com.testdataiq.backend.generation;

import com.testdataiq.backend.validation.ValidationResult;
import java.util.List;

/**
 * Output of one generation run.
 *
 * @param seed            seed used
 * @param requestedCount  record count requested
 * @param ruleCatalog     rule IDs used in this run
 * @param scenarios       feasible scenarios, in plan order
 * @param uncoveredScenarios scenarios that produced no record, with reasons
 * @param records         generated records, in index order
 * @param validation      dataset-level result from the existing {@code ValidationEngine}
 */
public record GenerationResult(
        long seed,
        int requestedCount,
        List<RuleReference> ruleCatalog,
        List<Scenario> scenarios,
        List<UncoveredScenario> uncoveredScenarios,
        List<GeneratedRecord> records,
        ValidationResult validation) {

    public GenerationResult {
        ruleCatalog = List.copyOf(ruleCatalog);
        scenarios = List.copyOf(scenarios);
        uncoveredScenarios = List.copyOf(uncoveredScenarios);
        records = List.copyOf(records);
    }

    public long matchedCount() {
        return records.stream().filter(r -> r.scenarioMatch() == MatchStatus.MATCH).count();
    }

    public long mismatchCount() {
        return records.size() - matchedCount();
    }

    /** IDs of scenarios that produced at least one record, in first-seen order. */
    public List<String> coveredScenarioIds() {
        return records.stream().map(GeneratedRecord::scenarioId).distinct().toList();
    }
}
