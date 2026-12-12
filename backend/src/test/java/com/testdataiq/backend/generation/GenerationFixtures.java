package com.testdataiq.backend.generation;

import com.testdataiq.backend.validation.Field;
import com.testdataiq.backend.validation.Rule;
import com.testdataiq.backend.validation.RuleSet;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Shared rule sets and helpers for generation tests. */
final class GenerationFixtures {

    private GenerationFixtures() {
    }

    /**
     * Twelve rules covering every operator: name length 3..50, age 18..65, balance >= 0,
     * email format and uniqueness, mobile exactly 10 digits. Every operator and field is exercised.
     */
    static RuleSet standardRules() {
        return RuleSet.of(List.of(
                new Rule.Required(Field.CUSTOMER_NAME),
                new Rule.MinLength(Field.CUSTOMER_NAME, 3),
                new Rule.MaxLength(Field.CUSTOMER_NAME, 50),
                new Rule.Min(Field.AGE, new BigDecimal("18")),
                new Rule.Max(Field.AGE, new BigDecimal("65")),
                new Rule.Min(Field.ACCOUNT_BALANCE, BigDecimal.ZERO),
                new Rule.Required(Field.EMAIL),
                new Rule.EmailFormat(Field.EMAIL),
                new Rule.Unique(Field.EMAIL),
                new Rule.Required(Field.MOBILE_NUMBER),
                new Rule.ExactLength(Field.MOBILE_NUMBER, 10),
                new Rule.DigitsOnly(Field.MOBILE_NUMBER)));
    }

    static GenerationRequest request(RuleSet ruleSet, int count, long seed, ScenarioCategory... categories) {
        return new GenerationRequest(ruleSet, count, seed, new HashSet<>(Arrays.asList(categories)));
    }

    static GenerationResult generate(RuleSet ruleSet, int count, long seed, ScenarioCategory... categories) {
        return new CustomerDataGenerator().generate(request(ruleSet, count, seed, categories));
    }

    /** Catalog ID for a rule in a run's result. */
    static String idOf(GenerationResult result, Rule rule) {
        return result.ruleCatalog().stream()
                .filter(ref -> ref.rule().equals(rule))
                .map(RuleReference::id)
                .findFirst()
                .orElseThrow(() -> new AssertionError("rule not in catalog: " + rule));
    }

    /** The first record whose scenario targets the given rule. */
    static Optional<GeneratedRecord> targeting(GenerationResult result, Rule rule) {
        String id = idOf(result, rule);
        return result.records().stream().filter(r -> r.targetRuleId().equals(Optional.of(id))).findFirst();
    }

    static Set<String> ids(GenerationResult result) {
        return new HashSet<>(result.coveredScenarioIds());
    }

    static BigDecimal money(String amount) {
        return new BigDecimal(amount);
    }
}
