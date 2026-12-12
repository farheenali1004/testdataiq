package com.testdataiq.backend.generation.api;

import com.testdataiq.backend.generation.GeneratedRecord;
import com.testdataiq.backend.generation.GenerationResult;
import com.testdataiq.backend.generation.MatchStatus;
import com.testdataiq.backend.generation.RuleReference;
import com.testdataiq.backend.generation.Scenario;
import com.testdataiq.backend.generation.ScenarioCategory;
import com.testdataiq.backend.generation.UncoveredScenario;
import com.testdataiq.backend.validation.Violation;
import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Response of {@code POST /api/generate}. Flat rows and string values so that the React table can show
 * them directly. The response holds no timestamps, so the same request always produces the same bytes.
 */
public record GenerationApiResponse(
        String datasetName,
        int recordCount,
        long seed,
        List<String> categories,
        Summary summary,
        List<RuleItem> rules,
        List<RecordRow> records,
        Coverage coverage,
        List<Mismatch> mismatches,
        Provenance provenance) {

    public record Summary(int totalRecords, int validRecords, int invalidRecords,
                          int matchedRecords, int mismatchedRecords,
                          Map<String, Integer> recordsByCategory, Map<String, Integer> violationsByRuleId) {
    }

    /** A rule of the plan with the id the generator uses (R1, R2, ...). */
    public record RuleItem(String ruleId, String field, String operator, String value, String description) {
    }

    /**
     * One generated customer. {@code scenarioMatch} is MATCH when the actual validation outcome equals the
     * scenario's expectation, MISMATCH otherwise. Money is a plain decimal string.
     */
    public record RecordRow(int index, String scenarioId, String category, String expectedResult,
                            String targetRuleId, String targetField, String scenarioMatch,
                            boolean actualValid, List<String> violatedRuleIds, List<String> violationMessages,
                            String mismatchReason,
                            String customerId, String customerName, Integer age, String email,
                            String mobileNumber, String accountBalance) {
    }

    /**
     * {@code complete} is true only when nothing was left uncovered. Uncovered entries include scenarios
     * the planner cannot produce and scenarios skipped because the record count was too small.
     */
    public record Coverage(boolean complete, int feasibleScenarios, int coveredScenarios,
                           List<UncoveredItem> uncovered) {
    }

    public record UncoveredItem(String scenarioId, String name, String reason) {
    }

    public record Mismatch(int index, String scenarioId, String expectedResult,
                           List<String> violatedRuleIds, String reason) {
    }

    /** Facts about how the data was produced. Both flags are false by construction, see DataGenerationService. */
    public record Provenance(boolean usesLlm, boolean usesMcp, String generator) {
    }

    static GenerationApiResponse from(String datasetName, Set<ScenarioCategory> categories, GenerationResult result) {
        Objects.requireNonNull(result, "result must not be null");
        Map<String, Scenario> scenarioById = result.scenarios().stream()
                .collect(Collectors.toMap(Scenario::id, s -> s, (a, b) -> a, LinkedHashMap::new));
        List<RecordRow> rows = result.records().stream().map(r -> row(r, scenarioById)).toList();
        List<Mismatch> mismatches = result.records().stream()
                .filter(r -> r.scenarioMatch() == MatchStatus.MISMATCH)
                .map(r -> new Mismatch(r.index(), r.scenarioId(), r.expectedResult().name(),
                        r.violatedRuleIds(), r.mismatchReason().orElse("")))
                .toList();

        long valid = result.records().stream().filter(GeneratedRecord::actualValid).count();
        int feasible = result.scenarios().size();
        int covered = (int) result.coveredScenarioIds().stream().distinct().count();
        List<UncoveredItem> uncovered = result.uncoveredScenarios().stream()
                .map(u -> new UncoveredItem(u.scenarioId(), u.name(), u.reason()))
                .toList();

        Summary summary = new Summary(
                result.records().size(),
                (int) valid,
                result.records().size() - (int) valid,
                (int) result.matchedCount(),
                (int) result.mismatchCount(),
                countByCategory(result),
                violationsByRule(result));

        return new GenerationApiResponse(
                datasetName,
                result.requestedCount(),
                result.seed(),
                categories.stream().map(Enum::name).toList(),
                summary,
                result.ruleCatalog().stream().map(GenerationApiResponse::ruleItem).toList(),
                rows,
                new Coverage(uncovered.isEmpty(), feasible, covered, uncovered),
                mismatches,
                new Provenance(false, false, "CustomerDataGenerator"));
    }

    private static RecordRow row(GeneratedRecord r, Map<String, Scenario> scenarioById) {
        Scenario scenario = scenarioById.get(r.scenarioId());
        return new RecordRow(
                r.index(),
                r.scenarioId(),
                r.category().name(),
                r.expectedResult().name(),
                r.targetRuleId().orElse(null),
                scenario == null ? null : scenario.targetField().map(f -> f.fieldName()).orElse(null),
                r.scenarioMatch().name(),
                r.actualValid(),
                r.violatedRuleIds(),
                r.violationMessages(),
                r.mismatchReason().orElse(null),
                r.record().customerId(),
                r.record().customerName(),
                r.record().age(),
                r.record().email(),
                r.record().mobileNumber(),
                r.record().accountBalance() == null ? null : r.record().accountBalance().toPlainString());
    }

    private static RuleItem ruleItem(RuleReference reference) {
        var rule = reference.rule();
        return new RuleItem(reference.id(), rule.field().fieldName(), rule.operator().name(),
                RuleValues.argumentOf(rule), reference.description());
    }

    private static Map<String, Integer> countByCategory(GenerationResult result) {
        Map<ScenarioCategory, Integer> counts = new EnumMap<>(ScenarioCategory.class);
        for (ScenarioCategory c : ScenarioCategory.values()) {
            counts.put(c, 0);
        }
        result.records().forEach(r -> counts.merge(r.category(), 1, Integer::sum));
        Map<String, Integer> out = new LinkedHashMap<>();
        counts.forEach((c, n) -> out.put(c.name(), n));
        return out;
    }

    /** Violation counts per rule id, in rule order. Rules with no violations are listed with 0. */
    private static Map<String, Integer> violationsByRule(GenerationResult result) {
        List<Violation> violations = result.validation().violations();
        Map<String, Integer> out = new LinkedHashMap<>();
        for (RuleReference reference : result.ruleCatalog()) {
            out.put(reference.id(), (int) violations.stream().filter(v -> v.rule().equals(reference.rule())).count());
        }
        return out;
    }
}
