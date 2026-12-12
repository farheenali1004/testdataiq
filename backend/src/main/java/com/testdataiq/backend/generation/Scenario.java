package com.testdataiq.backend.generation;

import com.testdataiq.backend.validation.Field;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;

/**
 * A typed description of one kind of record to generate.
 *
 * @param id             stable identifier, e.g. {@code NEG-003}
 * @param name           human-readable name
 * @param category       POSITIVE, NEGATIVE or BOUNDARY
 * @param targetRuleId   rule the scenario targets; empty for POSITIVE
 * @param targetField    field the scenario targets; empty for POSITIVE
 * @param expectedResult VALID or INVALID
 * @param strategy       how the target value is produced
 * @param parameter      the boundary value or length the scenario uses, when applicable
 */
public record Scenario(
        String id,
        String name,
        ScenarioCategory category,
        Optional<String> targetRuleId,
        Optional<Field> targetField,
        ExpectedResult expectedResult,
        GenerationStrategy strategy,
        Optional<BigDecimal> parameter) {

    public Scenario {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(category, "category");
        Objects.requireNonNull(targetRuleId, "targetRuleId");
        Objects.requireNonNull(targetField, "targetField");
        Objects.requireNonNull(expectedResult, "expectedResult");
        Objects.requireNonNull(strategy, "strategy");
        Objects.requireNonNull(parameter, "parameter");
    }
}
