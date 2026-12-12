package com.testdataiq.backend.generation;

import com.testdataiq.backend.validation.CustomerRecord;
import com.testdataiq.backend.validation.Field;
import com.testdataiq.backend.validation.Rule;
import com.testdataiq.backend.validation.ValidationEngine;
import com.testdataiq.backend.validation.Violation;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Turns a request into scenarios. Each candidate is probed with the existing {@link ValidationEngine}
 * on a single record. A candidate is feasible only when its probe matches its intent: VALID
 * candidates violate nothing, INVALID candidates violate exactly their target rule.
 */
final class ScenarioPlanner {

    /** Longest text the planner will generate for a length-based scenario. */
    static final int MAX_GENERATED_LENGTH = 10_000;

    /** A feasible scenario with the value to place in its target field (null for POSITIVE). */
    record PlannedScenario(Scenario scenario, ValueSpec value) {
    }

    record Plan(List<PlannedScenario> feasible, List<UncoveredScenario> uncovered) {
    }

    /** A boundary point. {@code unavailable} is set when the point cannot be represented. */
    private record Point(String label, ExpectedResult expected, ValueSpec value,
                         String unavailable, BigDecimal parameter) {
    }

    /** One way to realize a candidate. */
    private record Option(String label, ValueSpec value, BigDecimal parameter, String unavailable) {
    }

    private record Candidate(ScenarioCategory category, GenerationStrategy strategy, Field field,
                             Rule rule, ExpectedResult expected, List<Option> options) {
    }

    private final GenerationRequest request;
    private final RuleCatalog catalog;
    private final RecordFactory factory;
    private final ValidationEngine engine = new ValidationEngine();
    private final Map<ScenarioCategory, Integer> sequence = new EnumMap<>(ScenarioCategory.class);
    private final Map<Rule, List<Point>> pointCache = new HashMap<>();

    ScenarioPlanner(GenerationRequest request, RuleCatalog catalog, RecordFactory factory) {
        this.request = request;
        this.catalog = catalog;
        this.factory = factory;
    }

    Plan plan() {
        List<PlannedScenario> feasible = new ArrayList<>();
        List<UncoveredScenario> uncovered = new ArrayList<>();
        for (Candidate candidate : buildCandidates()) {
            String id = nextId(candidate.category());
            Option chosen = null;
            List<String> reasons = new ArrayList<>();
            for (Option option : candidate.options()) {
                String reason = infeasibility(candidate, option);
                if (reason == null) {
                    chosen = option;
                    break;
                }
                reasons.add(option.label() + ": " + reason);
            }
            if (chosen == null) {
                uncovered.add(new UncoveredScenario(id,
                        nameFor(candidate, candidate.options().get(0).label()),
                        String.join("; ", reasons)));
                continue;
            }
            Scenario scenario = new Scenario(
                    id,
                    nameFor(candidate, chosen.label()),
                    candidate.category(),
                    candidate.rule() == null ? Optional.empty() : Optional.of(catalog.idOf(candidate.rule())),
                    Optional.ofNullable(candidate.field()),
                    candidate.expected(),
                    candidate.strategy(),
                    Optional.ofNullable(chosen.parameter()));
            feasible.add(new PlannedScenario(scenario, chosen.value()));
        }
        return new Plan(List.copyOf(feasible), List.copyOf(uncovered));
    }

    private List<Candidate> buildCandidates() {
        List<Candidate> out = new ArrayList<>();
        Set<ScenarioCategory> categories = request.categories();
        if (categories.contains(ScenarioCategory.POSITIVE)) {
            out.add(new Candidate(ScenarioCategory.POSITIVE, GenerationStrategy.SATISFY_ALL, null, null,
                    ExpectedResult.VALID, List.of(new Option("all configured rules satisfied", null, null, null))));
        }
        if (categories.contains(ScenarioCategory.NEGATIVE)) {
            for (Rule rule : request.ruleSet().rules()) {
                out.add(negativeCandidate(rule));
            }
        }
        if (categories.contains(ScenarioCategory.BOUNDARY)) {
            for (Rule rule : request.ruleSet().rules()) {
                for (Point point : pointsFor(rule)) {
                    out.add(new Candidate(ScenarioCategory.BOUNDARY, GenerationStrategy.boundaryOf(rule.operator()),
                            rule.field(), rule, point.expected(),
                            List.of(new Option(point.label(), point.value(), point.parameter(), point.unavailable()))));
                }
            }
        }
        return out;
    }

    private Candidate negativeCandidate(Rule rule) {
        Field field = rule.field();
        List<Option> options = new ArrayList<>();
        switch (rule) {
            case Rule.Required r -> options.add(option("missing value", new ValueSpec.Absent(), null));
            case Rule.EmailFormat e -> options.add(option("malformed address",
                    new ValueSpec.Text(ValueSpec.TextShape.INVALID_EMAIL, factory.baseLength(field)), null));
            case Rule.DigitsOnly d -> options.add(option("embedded letter",
                    new ValueSpec.Text(ValueSpec.TextShape.DIGITS_WITH_LETTER, factory.baseLength(field)), null));
            case Rule.Unique u -> options.add(option("copy of an earlier value", new ValueSpec.Duplicate(), null));
            default -> {
                // Numeric and length rules use their failing boundary points below.
            }
        }
        for (Point point : pointsFor(rule)) {
            if (point.expected() == ExpectedResult.INVALID) {
                options.add(new Option(point.label(), point.value(), point.parameter(), point.unavailable()));
            }
        }
        if (options.isEmpty()) {
            options.add(new Option("no value can violate it", null, null,
                    "no value can violate " + catalog.idOf(rule)));
        }
        return new Candidate(ScenarioCategory.NEGATIVE, GenerationStrategy.violationOf(rule.operator()),
                field, rule, ExpectedResult.INVALID, options);
    }

    private static Option option(String label, ValueSpec value, BigDecimal parameter) {
        return new Option(label, value, parameter, null);
    }

    private List<Point> pointsFor(Rule rule) {
        return pointCache.computeIfAbsent(rule, this::computePoints);
    }

    private List<Point> computePoints(Rule rule) {
        Field field = rule.field();
        return switch (rule) {
            case Rule.Min m -> field.type() == Field.FieldType.INTEGER
                    ? wholeMinPoints(field, m.bound()) : centMinPoints(field, m.bound());
            case Rule.Max m -> field.type() == Field.FieldType.INTEGER
                    ? wholeMaxPoints(field, m.bound()) : centMaxPoints(field, m.bound());
            case Rule.MinLength m -> minLengthPoints(field, m.length());
            case Rule.MaxLength m -> maxLengthPoints(field, m.length());
            case Rule.ExactLength e -> exactLengthPoints(field, e.length());
            case Rule.Required r -> List.of();
            case Rule.EmailFormat e -> List.of();
            case Rule.Unique u -> List.of();
            case Rule.DigitsOnly d -> List.of();
        };
    }

    // ---- Numeric boundary points -------------------------------------------------

    private static List<Point> wholeMinPoints(Field field, BigDecimal bound) {
        Long low = FieldConstraints.ceilWhole(bound);
        String name = "MIN " + bound.toPlainString();
        if (low == null) {
            return List.of(unavailable(name, "bound is outside the supported range"));
        }
        return List.of(
                wholePoint(low - 1, ExpectedResult.INVALID, "just below " + name),
                wholePoint(low, ExpectedResult.VALID, "at " + name),
                wholePoint(low + 1, ExpectedResult.VALID, "just above " + name));
    }

    private static List<Point> wholeMaxPoints(Field field, BigDecimal bound) {
        Long high = FieldConstraints.floorWhole(bound);
        String name = "MAX " + bound.toPlainString();
        if (high == null) {
            return List.of(unavailable(name, "bound is outside the supported range"));
        }
        return List.of(
                wholePoint(high - 1, ExpectedResult.VALID, "just below " + name),
                wholePoint(high, ExpectedResult.VALID, "at " + name),
                wholePoint(high + 1, ExpectedResult.INVALID, "just above " + name));
    }

    private static List<Point> centMinPoints(Field field, BigDecimal bound) {
        Long cents = FieldConstraints.ceilCents(bound);
        String name = "MIN " + bound.toPlainString();
        if (cents == null) {
            return List.of(unavailable(name, "bound is outside the supported money range"));
        }
        return List.of(
                centPoint(cents - 1, ExpectedResult.INVALID, "just below " + name),
                centPoint(cents, ExpectedResult.VALID, "at " + name),
                centPoint(cents + 1, ExpectedResult.VALID, "just above " + name));
    }

    private static List<Point> centMaxPoints(Field field, BigDecimal bound) {
        Long cents = FieldConstraints.floorCents(bound);
        String name = "MAX " + bound.toPlainString();
        if (cents == null) {
            return List.of(unavailable(name, "bound is outside the supported money range"));
        }
        return List.of(
                centPoint(cents - 1, ExpectedResult.VALID, "just below " + name),
                centPoint(cents, ExpectedResult.VALID, "at " + name),
                centPoint(cents + 1, ExpectedResult.INVALID, "just above " + name));
    }

    private static Point wholePoint(long value, ExpectedResult expected, String label) {
        BigDecimal parameter = BigDecimal.valueOf(value);
        if (value < Integer.MIN_VALUE || value > Integer.MAX_VALUE) {
            return new Point(label + " (value " + value + ")", expected, null,
                    "value " + value + " is outside the 32-bit integer range", parameter);
        }
        return new Point(label + " (value " + value + ")", expected,
                new ValueSpec.Whole((int) value), null, parameter);
    }

    private static Point centPoint(long cents, ExpectedResult expected, String label) {
        BigDecimal amount = BigDecimal.valueOf(cents, 2);
        return new Point(label + " (value " + amount.toPlainString() + ")", expected,
                new ValueSpec.Cents(cents), null, amount);
    }

    private static Point unavailable(String label, String reason) {
        return new Point(label, ExpectedResult.INVALID, null, reason, null);
    }

    // ---- Length boundary points --------------------------------------------------

    private List<Point> minLengthPoints(Field field, int minLength) {
        List<Point> out = new ArrayList<>();
        if (minLength >= 1) {
            out.add(textPoint(field, minLength - 1L, ExpectedResult.INVALID, "just below MIN_LENGTH " + minLength));
        }
        out.add(textPoint(field, minLength, ExpectedResult.VALID, "at MIN_LENGTH " + minLength));
        out.add(textPoint(field, minLength + 1L, ExpectedResult.VALID, "just above MIN_LENGTH " + minLength));
        return out;
    }

    private List<Point> maxLengthPoints(Field field, int maxLength) {
        List<Point> out = new ArrayList<>();
        if (maxLength >= 1) {
            out.add(textPoint(field, maxLength - 1L, ExpectedResult.VALID, "just below MAX_LENGTH " + maxLength));
        }
        out.add(textPoint(field, maxLength, ExpectedResult.VALID, "at MAX_LENGTH " + maxLength));
        out.add(textPoint(field, maxLength + 1L, ExpectedResult.INVALID, "just above MAX_LENGTH " + maxLength));
        return out;
    }

    private List<Point> exactLengthPoints(Field field, int length) {
        List<Point> out = new ArrayList<>();
        if (length >= 1) {
            out.add(textPoint(field, length - 1L, ExpectedResult.INVALID, "just below EXACT_LENGTH " + length));
        }
        out.add(textPoint(field, length, ExpectedResult.VALID, "at EXACT_LENGTH " + length));
        out.add(textPoint(field, length + 1L, ExpectedResult.INVALID, "just above EXACT_LENGTH " + length));
        return out;
    }

    private static Point textPoint(Field field, long length, ExpectedResult expected, String label) {
        String named = label + " (length " + length + ")";
        if (length < 0 || length > MAX_GENERATED_LENGTH) {
            return new Point(named, expected, null,
                    "length " + length + " is outside 0.." + MAX_GENERATED_LENGTH, BigDecimal.valueOf(length));
        }
        return new Point(named, expected, new ValueSpec.Text(ValueSpec.TextShape.RANDOM, (int) length),
                null, BigDecimal.valueOf(length));
    }

    // ---- Feasibility -------------------------------------------------------------

    /** Returns null when the option is feasible, otherwise the reason it is not. */
    private String infeasibility(Candidate candidate, Option option) {
        if (option.unavailable() != null) {
            return option.unavailable();
        }
        if (candidate.category() == ScenarioCategory.POSITIVE) {
            Set<Rule> violated = violatedBy(null, null);
            if (!violated.isEmpty()) {
                throw GenerationException.of(GenerationErrorCode.IMPOSSIBLE_CONSTRAINTS,
                        "the base record cannot satisfy every rule",
                        violated.stream().map(catalog::idOf).toList());
            }
            return null;
        }
        if (option.value() instanceof ValueSpec.Duplicate) {
            return request.recordCount() >= 2 ? null : "needs at least two records";
        }
        Set<Rule> violated = violatedBy(candidate.field(), option.value());
        if (candidate.expected() == ExpectedResult.VALID) {
            return violated.isEmpty() ? null : "the record also violates " + ids(violated);
        }
        if (violated.equals(Set.of(candidate.rule()))) {
            return null;
        }
        return violated.isEmpty()
                ? "no rule was violated"
                : "violates " + ids(violated) + " instead of only " + catalog.idOf(candidate.rule());
    }

    private Set<Rule> violatedBy(Field field, ValueSpec spec) {
        CustomerRecord record = factory.probeRecord(field, spec);
        Set<Rule> violated = new LinkedHashSet<>();
        for (Violation violation : engine.validate(request.ruleSet(), List.of(record)).violations()) {
            violated.add(violation.rule());
        }
        return violated;
    }

    private String ids(Set<Rule> rules) {
        return rules.stream().map(catalog::idOf).collect(Collectors.joining(", ", "[", "]"));
    }

    private String nextId(ScenarioCategory category) {
        int number = sequence.merge(category, 1, Integer::sum);
        String prefix = switch (category) {
            case POSITIVE -> "POS";
            case NEGATIVE -> "NEG";
            case BOUNDARY -> "BND";
        };
        return String.format("%s-%03d", prefix, number);
    }

    private String nameFor(Candidate candidate, String label) {
        return switch (candidate.category()) {
            case POSITIVE -> "Positive: all configured rules satisfied";
            case NEGATIVE -> "Negative: " + RuleCatalog.describe(candidate.rule()) + " violated (" + label + ")";
            case BOUNDARY -> "Boundary: " + RuleCatalog.describe(candidate.rule()) + " (" + label + ")";
        };
    }
}
