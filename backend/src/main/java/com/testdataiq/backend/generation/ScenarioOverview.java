package com.testdataiq.backend.generation;

import com.testdataiq.backend.validation.Field;
import com.testdataiq.backend.validation.RuleSet;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Public read-only view of the scenarios the existing {@link ScenarioPlanner} would plan for a rule
 * set, across all categories, without generating records.
 *
 * <p>This is a thin facade. The planning itself (feasibility probes through the validation engine)
 * is done by the planner, the same one {@link CustomerDataGenerator} uses.
 *
 * @throws GenerationException from {@link #plan(RuleSet)} when the rules cannot be satisfied at all
 *         (for example IMPOSSIBLE_CONSTRAINTS)
 */
public final class ScenarioOverview {

    private ScenarioOverview() {
    }

    /** Feasible scenarios, plus scenarios that cannot be produced for these rules (with reasons). */
    public record Overview(List<Scenario> scenarios, List<UncoveredScenario> infeasible) {
    }

    /**
     * Plans for the largest supported record count, so that scenarios which need several records
     * (such as a duplicate for a UNIQUE rule) are reported as feasible.
     */
    public static Overview plan(RuleSet ruleSet) {
        Objects.requireNonNull(ruleSet, "ruleSet must not be null");
        GenerationRequest request = new GenerationRequest(ruleSet, GenerationRequest.MAX_RECORD_COUNT, 0L,
                EnumSet.allOf(ScenarioCategory.class));
        RuleCatalog catalog = RuleCatalog.of(ruleSet);
        Map<Field, FieldConstraints> constraints = FieldConstraints.deriveAll(ruleSet);
        RecordFactory factory = new RecordFactory(constraints, request.recordCount());

        ScenarioPlanner.Plan plan = new ScenarioPlanner(request, catalog, factory).plan();
        return new Overview(
                plan.feasible().stream().map(ScenarioPlanner.PlannedScenario::scenario).toList(),
                plan.uncovered());
    }
}
