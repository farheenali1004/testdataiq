package com.testdataiq.backend.generation;

import com.testdataiq.backend.validation.CustomerRecord;
import com.testdataiq.backend.validation.Field;
import com.testdataiq.backend.validation.ValidationEngine;
import com.testdataiq.backend.validation.ValidationResult;
import com.testdataiq.backend.validation.Violation;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

/**
 * Deterministic generator of fictional customer records for positive, negative and boundary testing.
 *
 * <p>Pipeline: plan scenarios (each probed through the existing {@link ValidationEngine}), distribute
 * the requested record count across feasible scenarios round-robin, generate records, validate the
 * whole dataset once, then assess every record against its scenario.
 *
 * <p>Determinism: all randomness comes from {@link Random} instances seeded from the request seed
 * and the record index. No timestamps, UUIDs, or hash-iteration order affect the output.
 */
public final class CustomerDataGenerator {

    /** Salt that keeps record seeds apart from any other use of the same seed. */
    private static final long RECORD_SALT = 1_000_000L;

    private final ValidationEngine engine = new ValidationEngine();

    public GenerationResult generate(GenerationRequest request) {
        Objects.requireNonNull(request, "request must not be null");
        RuleCatalog catalog = RuleCatalog.of(request.ruleSet());
        Map<Field, FieldConstraints> constraints = FieldConstraints.deriveAll(request.ruleSet());
        RecordFactory factory = new RecordFactory(constraints, request.recordCount());

        ScenarioPlanner.Plan plan = new ScenarioPlanner(request, catalog, factory).plan();
        if (plan.feasible().isEmpty()) {
            throw GenerationException.of(GenerationErrorCode.NO_FEASIBLE_SCENARIOS,
                    "no scenario in the requested categories can be generated",
                    plan.uncovered().stream().map(u -> u.scenarioId() + ": " + u.reason()).toList());
        }

        int count = request.recordCount();
        List<ScenarioPlanner.PlannedScenario> feasible = plan.feasible();
        List<ScenarioPlanner.PlannedScenario> assigned = assign(feasible, count);

        List<UncoveredScenario> uncovered = new ArrayList<>(plan.uncovered());
        for (int k = Math.min(count, feasible.size()); k < feasible.size(); k++) {
            Scenario scenario = feasible.get(k).scenario();
            uncovered.add(new UncoveredScenario(scenario.id(), scenario.name(),
                    "not covered: requested count " + count + " is smaller than the "
                            + feasible.size() + " feasible scenarios"));
        }

        checkUniqueCapacity(constraints, assigned);
        List<CustomerRecord> records = generateRecords(request, factory, constraints, assigned);
        ValidationResult validation = engine.validate(request.ruleSet(), records);
        List<GeneratedRecord> generated = assess(records, validation, assigned, catalog);

        return new GenerationResult(
                request.seed(),
                count,
                catalog.references(),
                feasible.stream().map(ScenarioPlanner.PlannedScenario::scenario).toList(),
                uncovered,
                generated,
                validation);
    }

    /**
     * Round-robin over feasible scenarios, so counts differ by at most one. If the first record would be
     * a duplicate, it is swapped with the first record that is not, because a duplicate needs an earlier
     * value to copy.
     */
    static List<ScenarioPlanner.PlannedScenario> assign(List<ScenarioPlanner.PlannedScenario> feasible, int count) {
        List<ScenarioPlanner.PlannedScenario> out = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            out.add(feasible.get(i % feasible.size()));
        }
        if (!out.isEmpty() && isDuplicate(out.get(0))) {
            for (int k = 1; k < out.size(); k++) {
                if (!isDuplicate(out.get(k))) {
                    java.util.Collections.swap(out, 0, k);
                    break;
                }
            }
        }
        return out;
    }

    private static boolean isDuplicate(ScenarioPlanner.PlannedScenario planned) {
        return planned.value() instanceof ValueSpec.Duplicate;
    }

    /**
     * Fails fast when a numeric unique field cannot hold the distinct values the run needs. Base records
     * that do not target the field each need a fresh value, and each explicit target value needs one too.
     */
    private static void checkUniqueCapacity(Map<Field, FieldConstraints> constraints,
                                            List<ScenarioPlanner.PlannedScenario> assigned) {
        for (Field field : Field.values()) {
            FieldConstraints c = constraints.get(field);
            if (!c.mustBeUnique() || field.type() == Field.FieldType.TEXT) {
                continue;
            }
            FieldConstraints.Range range = field.type() == Field.FieldType.INTEGER
                    ? c.wholeRange() : c.centRange();
            long fresh = 0;
            Set<Long> explicit = new HashSet<>();
            for (ScenarioPlanner.PlannedScenario planned : assigned) {
                boolean targets = planned.scenario().targetField().equals(Optional.of(field));
                if (!targets) {
                    fresh++;
                } else if (planned.value() instanceof ValueSpec.Whole whole) {
                    explicit.add((long) whole.value());
                } else if (planned.value() instanceof ValueSpec.Cents cents) {
                    explicit.add(cents.cents());
                }
            }
            long needed = fresh + explicit.size();
            if (needed > range.size()) {
                throw GenerationException.of(GenerationErrorCode.IMPOSSIBLE_CONSTRAINTS,
                        field.fieldName() + " must be unique, but " + needed
                                + " distinct values are needed and only " + range.size() + " are available",
                        List.of("domain " + range.low() + ".." + range.high()));
            }
        }
    }

    private static List<CustomerRecord> generateRecords(GenerationRequest request, RecordFactory factory,
                                                        Map<Field, FieldConstraints> constraints,
                                                        List<ScenarioPlanner.PlannedScenario> assigned) {
        UniqueState state = new UniqueState();
        Random probe = new Random(0L);
        // Reserve explicit numeric target values first, so base values never take them.
        for (ScenarioPlanner.PlannedScenario planned : assigned) {
            Optional<Field> target = planned.scenario().targetField();
            if (target.isPresent() && constraints.get(target.get()).mustBeUnique()
                    && (planned.value() instanceof ValueSpec.Whole || planned.value() instanceof ValueSpec.Cents)) {
                state.reserve(target.get(), factory.materialize(planned.value(), target.get(), probe));
            }
        }

        List<CustomerRecord> built = new ArrayList<>(assigned.size());
        for (int i = 0; i < assigned.size(); i++) {
            ScenarioPlanner.PlannedScenario planned = assigned.get(i);
            Optional<Field> target = planned.scenario().targetField();
            Random rng = new Random(mix(request.seed(), RECORD_SALT + i));
            EnumMap<Field, Object> values = new EnumMap<>(Field.class);
            for (Field field : Field.values()) {
                Object value;
                if (target.isPresent() && target.get() == field) {
                    value = targetValue(planned.value(), field, i, built, assigned, factory, constraints, state, rng);
                } else if (constraints.get(field).mustBeUnique()) {
                    value = factory.uniqueValue(field, rng, state);
                } else {
                    value = factory.baseValue(field, rng);
                }
                values.put(field, value);
            }
            built.add(factory.assemble(values));
        }
        return built;
    }

    private static Object targetValue(ValueSpec spec, Field field, int index, List<CustomerRecord> built,
                                      List<ScenarioPlanner.PlannedScenario> assigned, RecordFactory factory,
                                      Map<Field, FieldConstraints> constraints, UniqueState state, Random rng) {
        if (spec instanceof ValueSpec.Duplicate) {
            return duplicateSource(field, index, built, assigned);
        }
        if (spec instanceof ValueSpec.Text && constraints.get(field).mustBeUnique()) {
            // Text targets can vary in content, so retry until the value is unused.
            for (int attempt = 0; attempt < RecordFactory.MAX_UNIQUE_ATTEMPTS; attempt++) {
                Object value = factory.materialize(spec, field, rng);
                if (state.tryTake(field, value)) {
                    return value;
                }
            }
            throw GenerationException.of(GenerationErrorCode.GENERATION_FAILED,
                    "could not find an unused " + field.fieldName() + " value for a targeted record",
                    List.of("attempts limited to " + RecordFactory.MAX_UNIQUE_ATTEMPTS));
        }
        return factory.materialize(spec, field, rng);
    }

    /**
     * The earliest earlier record whose value for {@code field} is valid. A value from a record that
     * itself violates {@code field} would carry that violation into the duplicate.
     */
    private static Object duplicateSource(Field field, int index, List<CustomerRecord> built,
                                          List<ScenarioPlanner.PlannedScenario> assigned) {
        for (int j = 0; j < index; j++) {
            Scenario earlier = assigned.get(j).scenario();
            boolean invalidForField = earlier.targetField().equals(Optional.of(field))
                    && earlier.expectedResult() == ExpectedResult.INVALID;
            if (!invalidForField) {
                return built.get(j).valueOf(field);
            }
        }
        throw GenerationException.of(GenerationErrorCode.GENERATION_FAILED,
                "no earlier record holds a valid " + field.fieldName() + " value to duplicate",
                List.of("record " + index + " is a duplicate scenario"));
    }

    private static List<GeneratedRecord> assess(List<CustomerRecord> records, ValidationResult validation,
                                                List<ScenarioPlanner.PlannedScenario> assigned,
                                                RuleCatalog catalog) {
        Map<Integer, List<Violation>> byRow = new HashMap<>();
        for (Violation violation : validation.violations()) {
            byRow.computeIfAbsent(violation.rowIndex(), k -> new ArrayList<>()).add(violation);
        }
        List<GeneratedRecord> out = new ArrayList<>(records.size());
        for (int i = 0; i < records.size(); i++) {
            Scenario scenario = assigned.get(i).scenario();
            List<Violation> violations = byRow.getOrDefault(i, List.of());
            List<String> ids = violations.stream().map(v -> catalog.idOf(v.rule())).distinct().toList();
            List<String> messages = violations.stream().map(Violation::message).toList();
            ScenarioAssessor.Assessment assessment =
                    ScenarioAssessor.assess(scenario.expectedResult(), scenario.targetRuleId(), ids);
            out.add(new GeneratedRecord(i, records.get(i), scenario.id(), scenario.category(),
                    scenario.expectedResult(), scenario.targetRuleId(), ids, messages,
                    assessment.status(), assessment.reason()));
        }
        return out;
    }

    /** SplitMix64-style mix of a seed and a salt. Deterministic and well spread. */
    static long mix(long seed, long salt) {
        long z = seed + 0x9E3779B97F4A7C15L * (salt + 1);
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
}
