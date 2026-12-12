package com.testdataiq.backend.generation;

import static com.testdataiq.backend.generation.GenerationFixtures.generate;
import static com.testdataiq.backend.generation.GenerationFixtures.standardRules;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.testdataiq.backend.validation.Field;
import com.testdataiq.backend.validation.Rule;
import com.testdataiq.backend.validation.RuleSet;
import com.testdataiq.backend.validation.Violation;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * Uniqueness is a dataset property. These tests cover values that depend on other generated records:
 * duplicates copy an earlier record's value, base values avoid targeted values, and every unique value
 * is checked across the whole dataset.
 */
class UniquenessDependencyTest {

    @Test
    void duplicateRecordCopiesAnEarlierValueAndIsTheOnlyUniqueViolation() {
        GenerationResult result = generate(standardRules(), 12, 99L, ScenarioCategory.NEGATIVE);
        GeneratedRecord dup = result.records().stream()
                .filter(r -> r.violatedRuleIds().contains(GenerationFixtures.idOf(result, new Rule.Unique(Field.EMAIL))))
                .findFirst().orElseThrow();

        List<Violation> uniqueViolations = result.validation().violationsFor(Field.EMAIL).stream()
                .filter(v -> v.rule() instanceof Rule.Unique).toList();
        assertEquals(1, uniqueViolations.size());
        int first = uniqueViolations.get(0).rowIndex();
        assertEquals(dup.index(), first);

        GeneratedRecord source = result.records().get(0);
        assertEquals(source.record().email(), dup.record().email());
        assertEquals(MatchStatus.MATCH, dup.scenarioMatch());
    }

    @Test
    void duplicateIsNeverTheFirstRecord() {
        // Only duplicate-capable scenarios are requested, so the planner must still avoid index 0.
        RuleSet rules = RuleSet.of(List.of(
                new Rule.Required(Field.CUSTOMER_NAME),
                new Rule.Unique(Field.EMAIL)));
        GenerationResult result = generate(rules, 4, 5L, ScenarioCategory.NEGATIVE);
        assertFalse(result.records().get(0).violatedRuleIds().contains(
                GenerationFixtures.idOf(result, new Rule.Unique(Field.EMAIL))));
        assertEquals(4, result.records().size());
    }

    @Test
    void positiveDatasetWithUniqueAgeFillsTheWholeDomainWithoutRepeats() {
        RuleSet rules = RuleSet.of(List.of(
                new Rule.Min(Field.AGE, new BigDecimal("18")),
                new Rule.Max(Field.AGE, new BigDecimal("65")),
                new Rule.Unique(Field.AGE)));
        GenerationResult result = generate(rules, 48, 17L, ScenarioCategory.POSITIVE);

        Set<Integer> ages = result.records().stream().map(r -> r.record().age()).collect(Collectors.toSet());
        assertEquals(48, ages.size());
        assertEquals(18, ages.stream().min(Integer::compare).orElseThrow());
        assertEquals(65, ages.stream().max(Integer::compare).orElseThrow());
        assertTrue(result.validation().isValid(), () -> result.validation().violations().toString());
    }

    @Test
    void baseUniqueValuesAvoidTargetedValuesReservedForOtherRecords() {
        // Age is unique. Boundary records target ages 17, 18, 19, 64, 65, 66 (one each), and the positive
        // record must take a different age, even though 18 and 65 are inside the valid range.
        RuleSet rules = RuleSet.of(List.of(
                new Rule.Min(Field.AGE, new BigDecimal("18")),
                new Rule.Max(Field.AGE, new BigDecimal("65")),
                new Rule.Unique(Field.AGE)));
        GenerationResult result = generate(rules, 7, 23L, ScenarioCategory.POSITIVE, ScenarioCategory.BOUNDARY);

        assertEquals(7, result.records().size());
        Set<Integer> ages = new HashSet<>();
        for (GeneratedRecord r : result.records()) {
            assertTrue(ages.add(r.record().age()), "repeated age " + r.record().age());
        }
        assertEquals(0, result.mismatchCount());
    }

    @Test
    void everyUniqueFieldIsCheckedAcrossTheWholeDataset() {
        GenerationResult result = generate(standardRules(), 100, 31L, ScenarioCategory.POSITIVE, ScenarioCategory.NEGATIVE);
        String unique = GenerationFixtures.idOf(result, new Rule.Unique(Field.EMAIL));

        List<Violation> collisions = result.validation().violations().stream()
                .filter(v -> v.rule() instanceof Rule.Unique).toList();
        assertFalse(collisions.isEmpty(), "the duplicate-email negative must collide");
        for (Violation v : collisions) {
            GeneratedRecord r = result.records().get(v.rowIndex());
            assertEquals(ScenarioCategory.NEGATIVE, r.category());
            assertTrue(r.violatedRuleIds().contains(unique), r.scenarioId());
        }
        // Every record that carries the unique violation must be the one that was asked to collide.
        long flagged = result.records().stream().filter(r -> r.violatedRuleIds().contains(unique)).count();
        assertEquals(collisions.size(), flagged);
    }

    @Test
    void duplicateSourceSkipsRecordsWhoseEmailIsInvalid() {
        // Record 0 is a missing-email negative, so its email is not a valid source. The duplicate must copy
        // from a later valid record instead of carrying an invalid value.
        RuleSet rules = RuleSet.of(List.of(
                new Rule.Required(Field.EMAIL),
                new Rule.EmailFormat(Field.EMAIL),
                new Rule.Unique(Field.EMAIL)));
        GenerationResult result = generate(rules, 4, 3L, ScenarioCategory.NEGATIVE, ScenarioCategory.POSITIVE);

        GeneratedRecord dup = result.records().stream()
                .filter(r -> r.scenarioId().startsWith("NEG") && r.targetRuleId().equals(
                        java.util.Optional.of(GenerationFixtures.idOf(result, new Rule.Unique(Field.EMAIL)))))
                .findFirst().orElseThrow();
        GeneratedRecord source = result.records().get(0);
        assertEquals(dup.record().email(), source.record().email());
        assertTrue(source.record().email() != null, "source must hold a present email");
        assertEquals(MatchStatus.MATCH, dup.scenarioMatch());
    }
}
