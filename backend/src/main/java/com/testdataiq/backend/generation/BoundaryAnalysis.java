package com.testdataiq.backend.generation;

import com.testdataiq.backend.validation.Field;
import com.testdataiq.backend.validation.RuleSet;
import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Public read-only view of the boundary scenarios for a rule set, without generating records.
 *
 * <p>Uses the same planner as {@link CustomerDataGenerator}, so the boundary values reported here are
 * the ones the generator would use, each already checked against the validation engine.
 */
public final class BoundaryAnalysis {

    private BoundaryAnalysis() {
    }

    /** One feasible boundary value. {@code kind} is VALUE for numbers and money, LENGTH for text. */
    public record BoundaryValue(String scenarioId, String description, String ruleId, String field,
                                String expectedResult, String kind, BigDecimal parameter) {
    }

    /** A boundary point that cannot be produced, with the reason. */
    public record UnavailableBoundary(String scenarioId, String description, String reason) {
    }

    public record Report(List<BoundaryValue> boundaries, List<UnavailableBoundary> unavailable) {
    }

    public static Report analyze(RuleSet ruleSet) {
        Objects.requireNonNull(ruleSet, "ruleSet must not be null");
        GenerationRequest request = new GenerationRequest(ruleSet, GenerationRequest.MIN_RECORD_COUNT, 0L,
                EnumSet.of(ScenarioCategory.BOUNDARY));
        RuleCatalog catalog = RuleCatalog.of(ruleSet);
        Map<Field, FieldConstraints> constraints = FieldConstraints.deriveAll(ruleSet);
        RecordFactory factory = new RecordFactory(constraints, request.recordCount());

        ScenarioPlanner.Plan plan = new ScenarioPlanner(request, catalog, factory).plan();

        List<BoundaryValue> boundaries = plan.feasible().stream()
                .map(ScenarioPlanner.PlannedScenario::scenario)
                .map(s -> new BoundaryValue(
                        s.id(),
                        s.name(),
                        s.targetRuleId().orElse(null),
                        s.targetField().map(Field::fieldName).orElse(null),
                        s.expectedResult().name(),
                        s.targetField().map(f -> f.type() == Field.FieldType.TEXT ? "LENGTH" : "VALUE").orElse(null),
                        s.parameter().orElse(null)))
                .toList();
        List<UnavailableBoundary> unavailable = plan.uncovered().stream()
                .map(u -> new UnavailableBoundary(u.scenarioId(), u.name(), u.reason()))
                .toList();
        return new Report(boundaries, unavailable);
    }
}
