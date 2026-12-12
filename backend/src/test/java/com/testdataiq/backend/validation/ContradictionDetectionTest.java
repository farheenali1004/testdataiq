package com.testdataiq.backend.validation;

import static com.testdataiq.backend.validation.CustomerFixtures.rules;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.Arguments;

class ContradictionDetectionTest {

    static List<Arguments> contradictorySets() {
        return List.of(
                Arguments.of("MIN above MAX (age)", List.of(
                        new Rule.Min(Field.AGE, new BigDecimal("50")),
                        new Rule.Max(Field.AGE, new BigDecimal("40")))),
                Arguments.of("MIN above MAX (balance)", List.of(
                        new Rule.Min(Field.ACCOUNT_BALANCE, new BigDecimal("100.01")),
                        new Rule.Max(Field.ACCOUNT_BALANCE, new BigDecimal("100.00")))),
                Arguments.of("no whole age between 17.5 and 17.9", List.of(
                        new Rule.Min(Field.AGE, new BigDecimal("17.5")),
                        new Rule.Max(Field.AGE, new BigDecimal("17.9")))),
                Arguments.of("MIN_LENGTH above MAX_LENGTH", List.of(
                        new Rule.MinLength(Field.CUSTOMER_NAME, 10),
                        new Rule.MaxLength(Field.CUSTOMER_NAME, 4))),
                Arguments.of("EXACT_LENGTH below MIN_LENGTH", List.of(
                        new Rule.MinLength(Field.MOBILE_NUMBER, 10),
                        new Rule.ExactLength(Field.MOBILE_NUMBER, 5))),
                Arguments.of("EXACT_LENGTH above MAX_LENGTH", List.of(
                        new Rule.ExactLength(Field.MOBILE_NUMBER, 10),
                        new Rule.MaxLength(Field.MOBILE_NUMBER, 9))),
                Arguments.of("two different EXACT_LENGTH values", List.of(
                        new Rule.ExactLength(Field.CUSTOMER_ID, 4),
                        new Rule.ExactLength(Field.CUSTOMER_ID, 6))),
                Arguments.of("REQUIRED with MAX_LENGTH 0", List.of(
                        new Rule.Required(Field.CUSTOMER_NAME),
                        new Rule.MaxLength(Field.CUSTOMER_NAME, 0))),
                Arguments.of("REQUIRED with EXACT_LENGTH 0", List.of(
                        new Rule.Required(Field.CUSTOMER_ID),
                        new Rule.ExactLength(Field.CUSTOMER_ID, 0))),
                Arguments.of("EMAIL_FORMAT with MAX_LENGTH 5", List.of(
                        new Rule.EmailFormat(Field.EMAIL),
                        new Rule.MaxLength(Field.EMAIL, 5))),
                Arguments.of("EMAIL_FORMAT with EXACT_LENGTH 3", List.of(
                        new Rule.EmailFormat(Field.EMAIL),
                        new Rule.ExactLength(Field.EMAIL, 3)))
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("contradictorySets")
    void detectsContradictions(String description, List<Rule> rules) {
        List<RuleConflict> conflicts = RuleSet.findConflicts(rules);
        assertFalse(conflicts.isEmpty(), description);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("contradictorySets")
    void ruleSetRefusesContradictoryRules(String description, List<Rule> rules) {
        ContradictoryRulesException e = assertThrows(ContradictoryRulesException.class,
                () -> RuleSet.of(rules), description);
        assertFalse(e.conflicts().isEmpty());
        assertTrue(e.getMessage().startsWith("Contradictory rules: "), e.getMessage());
    }

    static List<Arguments> consistentSets() {
        return List.of(
                Arguments.of("MIN equals MAX (single allowed value)", List.of(
                        new Rule.Min(Field.AGE, new BigDecimal("30")),
                        new Rule.Max(Field.AGE, new BigDecimal("30")))),
                Arguments.of("whole age range", List.of(
                        new Rule.Min(Field.AGE, new BigDecimal("17.5")),
                        new Rule.Max(Field.AGE, new BigDecimal("18.5")))),
                Arguments.of("MIN_LENGTH equals MAX_LENGTH", List.of(
                        new Rule.MinLength(Field.CUSTOMER_NAME, 4),
                        new Rule.MaxLength(Field.CUSTOMER_NAME, 4))),
                Arguments.of("EXACT_LENGTH within bounds", List.of(
                        new Rule.MinLength(Field.MOBILE_NUMBER, 5),
                        new Rule.ExactLength(Field.MOBILE_NUMBER, 10),
                        new Rule.MaxLength(Field.MOBILE_NUMBER, 12))),
                Arguments.of("MAX_LENGTH 0 without REQUIRED", List.of(
                        new Rule.MaxLength(Field.CUSTOMER_NAME, 0))),
                Arguments.of("EMAIL_FORMAT with MAX_LENGTH 6 (a@b.cc fits)", List.of(
                        new Rule.EmailFormat(Field.EMAIL),
                        new Rule.MaxLength(Field.EMAIL, 6))),
                Arguments.of("REQUIRED with MIN_LENGTH and MAX_LENGTH", List.of(
                        new Rule.Required(Field.CUSTOMER_ID),
                        new Rule.MinLength(Field.CUSTOMER_ID, 3),
                        new Rule.MaxLength(Field.CUSTOMER_ID, 8))),
                Arguments.of("UNIQUE with bounds on a different field", List.of(
                        new Rule.Unique(Field.CUSTOMER_ID),
                        new Rule.Max(Field.AGE, new BigDecimal("120"))))
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("consistentSets")
    void acceptsConsistentRules(String description, List<Rule> rules) {
        assertEquals(List.of(), RuleSet.findConflicts(rules), description);
        assertEquals(rules.size(), RuleSet.of(rules).size(), description);
    }

    @Test
    void reportsEveryConflictAcrossFieldsInFieldOrder() {
        List<RuleConflict> conflicts = RuleSet.findConflicts(List.of(
                new Rule.Min(Field.ACCOUNT_BALANCE, new BigDecimal("10")),
                new Rule.Max(Field.ACCOUNT_BALANCE, new BigDecimal("1")),
                new Rule.MinLength(Field.EMAIL, 9),
                new Rule.MaxLength(Field.EMAIL, 2)));

        assertEquals(2, conflicts.size());
        assertEquals(Field.EMAIL, conflicts.get(0).field());
        assertEquals(Field.ACCOUNT_BALANCE, conflicts.get(1).field());
    }

    @Test
    void conflictStringNamesTheFieldAndReason() {
        RuleConflict conflict = RuleSet.findConflicts(List.of(
                new Rule.Min(Field.AGE, new BigDecimal("50")),
                new Rule.Max(Field.AGE, new BigDecimal("40")))).get(0);
        assertEquals("age: MIN 50 is greater than MAX 40", conflict.toString());
    }

    @Test
    void exactDuplicateRulesAreNotContradictions() {
        assertEquals(1, rules(new Rule.Required(Field.EMAIL), new Rule.Required(Field.EMAIL)).size());
    }

    @Test
    void ruleSetPreservesDeclarationOrderAfterDeduplication() {
        RuleSet set = rules(
                new Rule.Required(Field.EMAIL),
                new Rule.EmailFormat(Field.EMAIL),
                new Rule.Required(Field.EMAIL));
        assertEquals(List.of(new Rule.Required(Field.EMAIL), new Rule.EmailFormat(Field.EMAIL)), set.rules());
    }

    @Test
    void ruleSetRejectsNullCollection() {
        assertThrows(NullPointerException.class, () -> RuleSet.of(null));
        assertThrows(NullPointerException.class, () -> RuleSet.findConflicts(null));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 5})
    void singleRuleIsNeverContradictory(int length) {
        assertTrue(RuleSet.findConflicts(List.of(new Rule.MaxLength(Field.CUSTOMER_NAME, length))).isEmpty());
    }
}
