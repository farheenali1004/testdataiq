package com.testdataiq.backend.generation.api;

import static com.testdataiq.backend.generation.api.DataGenerationFixtures.request;
import static com.testdataiq.backend.generation.api.DataGenerationFixtures.service;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.testdataiq.backend.generation.CustomerDataGenerator;
import com.testdataiq.backend.generation.GenerationError;
import com.testdataiq.backend.generation.GenerationErrorCode;
import com.testdataiq.backend.generation.GenerationException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class DataGenerationServiceTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static GenerationApiException rejected(GenerationApiRequest request) {
        return assertThrows(GenerationApiException.class, () -> service().generate(request));
    }

    // 1. Valid generation request ----------------------------------------------------

    @Test
    void validRequestReturnsRecordsRulesSummaryAndCoverage() {
        GenerationApiResponse response = service().generate(request(10, 42L, "POSITIVE", "NEGATIVE", "BOUNDARY"));

        assertEquals("Customer Registration", response.datasetName());
        assertEquals(10, response.recordCount());
        assertEquals(42L, response.seed());
        assertEquals(List.of("POSITIVE", "NEGATIVE", "BOUNDARY"), response.categories());
        assertEquals(10, response.records().size());
        assertEquals(List.of("R1", "R2", "R3", "R4"), response.rules().stream().map(r -> r.ruleId()).toList());
        assertEquals(10, response.summary().totalRecords());
        assertEquals(10, response.summary().matchedRecords() + response.summary().mismatchedRecords());
        assertEquals(10, response.summary().validRecords() + response.summary().invalidRecords());
        assertNotNull(response.coverage());
        assertEquals(false, response.provenance().usesLlm());
        assertEquals(false, response.provenance().usesMcp());
    }

    @Test
    void blankDatasetNameGetsADefaultAndLongNamesAreRejected() {
        var noName = new GenerationApiRequest("  ", DataGenerationFixtures.approvedPlan(), 1, List.of("POSITIVE"), 1L);
        assertEquals("Untitled dataset", service().generate(noName).datasetName());

        var tooLong = new GenerationApiRequest("x".repeat(121), DataGenerationFixtures.approvedPlan(), 1, List.of("POSITIVE"), 1L);
        assertEquals(ApiErrorCode.INVALID_DATASET_NAME, rejected(tooLong).code());
    }

    // 2. Invalid record count ---------------------------------------------------------

    @Test
    void recordCountOutsideOneToOneHundredIsRejected() {
        for (Integer bad : new Integer[] {0, -3, 101, null}) {
            var r = new GenerationApiRequest("x", DataGenerationFixtures.approvedPlan(), bad, List.of("POSITIVE"), 1L);
            assertEquals(ApiErrorCode.INVALID_RECORD_COUNT, rejected(r).code(), "count " + bad);
        }
    }

    @Test
    void boundaryCountsOneAndOneHundredAreAccepted() {
        assertEquals(1, service().generate(request(1, 1L, "POSITIVE")).records().size());
        assertEquals(100, service().generate(request(100, 1L, "POSITIVE")).records().size());
    }

    // 3. Missing rule plan --------------------------------------------------------------

    @Test
    void missingOrEmptyRulePlanIsRejected() {
        var nullRules = new GenerationApiRequest("x", null, 5, List.of("POSITIVE"), 1L);
        var emptyRules = new GenerationApiRequest("x", List.of(), 5, List.of("POSITIVE"), 1L);
        assertEquals(ApiErrorCode.MISSING_RULE_PLAN, rejected(nullRules).code());
        assertEquals(ApiErrorCode.MISSING_RULE_PLAN, rejected(emptyRules).code());
    }

    @Test
    void missingRequestBodyIsMalformed() {
        assertEquals(ApiErrorCode.MALFORMED_REQUEST, assertThrows(GenerationApiException.class,
                () -> service().generate(null)).code());
    }

    @Test
    void rulePlanLargerThanTheLimitIsRejected() {
        List<PlanRule> many = java.util.Collections.nCopies(DataGenerationService.MAX_RULES + 1,
                new PlanRule("email", "UNIQUE", null));
        var r = new GenerationApiRequest("x", many, 5, List.of("POSITIVE"), 1L);
        assertEquals(ApiErrorCode.RULE_PLAN_TOO_LARGE, rejected(r).code());
    }

    // 4. Unsupported fields and operators -------------------------------------------------

    @Test
    void unsupportedFieldsAndOperatorsAreRejectedWithEveryProblemListed() {
        var plan = List.of(
                new PlanRule("nickname", "MIN", "1"),
                new PlanRule("age", "BETWEEN", "18"),
                new PlanRule("age", "EMAIL_FORMAT", null),
                new PlanRule("age", "MIN", "18"));
        GenerationApiException e = rejected(new GenerationApiRequest("x", plan, 5, List.of("POSITIVE"), 1L));

        assertEquals(ApiErrorCode.INVALID_RULES, e.code());
        assertEquals(3, e.details().size(), e.details().toString());
        assertTrue(e.details().get(0).contains("Unsupported field 'nickname'"));
        assertTrue(e.details().get(1).contains("Unsupported operator 'BETWEEN'"));
        assertTrue(e.details().get(2).contains("not supported for field age"));
    }

    @Test
    void nullRuleEntryIsRejected() {
        var plan = java.util.Arrays.asList(new PlanRule("age", "MIN", "18"), null);
        assertEquals(ApiErrorCode.INVALID_RULES,
                rejected(new GenerationApiRequest("x", plan, 5, List.of("POSITIVE"), 1L)).code());
    }

    // 5. Contradictory rules ----------------------------------------------------------------

    @Test
    void contradictoryRulesAreRejectedWithTheConflicts() {
        var plan = List.of(new PlanRule("age", "MIN", "70"), new PlanRule("age", "MAX", "65"));
        GenerationApiException e = rejected(new GenerationApiRequest("x", plan, 5, List.of("POSITIVE"), 1L));

        assertEquals(ApiErrorCode.CONTRADICTORY_RULES, e.code());
        assertTrue(e.details().get(0).startsWith("age:"), e.details().toString());
    }

    // 6. Positive generation ----------------------------------------------------------------

    @Test
    void positiveGenerationProducesOnlyValidMatchingRecords() {
        GenerationApiResponse response = service().generate(request(8, 7L, "POSITIVE"));

        assertTrue(response.records().stream().allMatch(r -> r.actualValid()));
        assertTrue(response.records().stream().allMatch(r -> r.expectedResult().equals("VALID")));
        assertTrue(response.records().stream().allMatch(r -> r.scenarioMatch().equals("MATCH")));
        assertTrue(response.records().stream().allMatch(r -> r.violatedRuleIds().isEmpty()));
        assertEquals(8, response.summary().recordsByCategory().get("POSITIVE"));
        assertTrue(response.mismatches().isEmpty());
        // Money is a plain decimal string, not a float.
        assertTrue(response.records().stream().allMatch(r -> r.accountBalance().matches("\\d+\\.\\d{2}")),
                response.records().get(0).accountBalance());
    }

    // 7. Negative generation ----------------------------------------------------------------

    @Test
    void negativeGenerationProducesInvalidRecordsEachTargetingARule() {
        GenerationApiResponse response = service().generate(request(4, 7L, "NEGATIVE"));

        assertTrue(response.records().stream().noneMatch(r -> r.actualValid()));
        assertTrue(response.records().stream().allMatch(r -> r.expectedResult().equals("INVALID")));
        assertTrue(response.records().stream().allMatch(r -> r.targetRuleId() != null));
        assertTrue(response.records().stream().allMatch(r -> r.scenarioMatch().equals("MATCH")),
                response.mismatches().toString());
        assertEquals(Set.of("R1", "R2", "R3", "R4"),
                response.records().stream().map(r -> r.targetRuleId()).collect(Collectors.toSet()));
        assertTrue(response.coverage().complete(), "all 4 negative scenarios fit in 4 records");
    }

    // 8. Boundary generation ----------------------------------------------------------------

    @Test
    void boundaryGenerationCoversTheAgeAndBalanceEdges() {
        GenerationApiResponse response = service().generate(request(9, 7L, "BOUNDARY"));

        Set<Integer> ages = response.records().stream()
                .filter(r -> "age".equals(r.targetField())).map(r -> r.age()).collect(Collectors.toSet());
        assertEquals(Set.of(17, 18, 19, 64, 65, 66), ages);
        assertTrue(response.records().stream().anyMatch(r -> "-0.01".equals(r.accountBalance())),
                "the balance just below zero must be generated");
        assertTrue(response.records().stream().allMatch(r -> r.scenarioMatch().equals("MATCH")),
                response.mismatches().toString());
        assertEquals(9, response.summary().recordsByCategory().get("BOUNDARY"));
    }

    // 9. Fixed-seed reproducibility ---------------------------------------------------------

    @Test
    void sameSeedGivesIdenticalSerializedOutputAndADifferentSeedDoesNot() throws Exception {
        String first = JSON.writeValueAsString(service().generate(request(25, 2026L, "POSITIVE", "NEGATIVE", "BOUNDARY")));
        String second = JSON.writeValueAsString(service().generate(request(25, 2026L, "POSITIVE", "NEGATIVE", "BOUNDARY")));
        String other = JSON.writeValueAsString(service().generate(request(25, 2027L, "POSITIVE", "NEGATIVE", "BOUNDARY")));

        assertEquals(first, second, "same request must produce byte-identical output");
        assertNotEquals(first, other, "a different seed should change the generated values");
    }

    // 10. Validation mismatch reporting ----------------------------------------------------

    @Test
    void repeatedBoundaryValueOnAUniqueFieldIsReportedAsAMismatch() {
        var plan = List.of(
                new PlanRule("age", "MIN", "18"),
                new PlanRule("age", "MAX", "65"),
                new PlanRule("age", "UNIQUE", null));
        GenerationApiResponse response = service().generate(
                new GenerationApiRequest("x", plan, 8, List.of("BOUNDARY"), 12L));

        assertEquals(2, response.mismatches().size(), response.mismatches().toString());
        assertEquals(Set.of(6, 7), response.mismatches().stream().map(m -> m.index()).collect(Collectors.toSet()));
        assertTrue(response.mismatches().stream().allMatch(m -> m.violatedRuleIds().contains("R3")));
        assertTrue(response.mismatches().stream().allMatch(m -> !m.reason().isBlank()));
        assertEquals(2, response.summary().mismatchedRecords());
        assertEquals(2, response.summary().violationsByRuleId().get("R3"));
    }

    // 11. Uncovered scenario reporting ------------------------------------------------------

    @Test
    void recordCountSmallerThanTheScenarioCountReportsUncoveredScenarios() {
        GenerationApiResponse response = service().generate(request(6, 7L, "POSITIVE", "NEGATIVE", "BOUNDARY"));

        assertEquals(14, response.coverage().feasibleScenarios());
        assertEquals(6, response.coverage().coveredScenarios());
        assertFalse(response.coverage().complete(), "must not claim full coverage");
        assertEquals(8, response.coverage().uncovered().size());
        assertTrue(response.coverage().uncovered().stream()
                .allMatch(u -> u.reason().contains("not covered")), response.coverage().uncovered().toString());
    }

    // 12. Invalid scenario categories ---------------------------------------------------------

    @Test
    void invalidCategoriesAreRejected() {
        for (List<String> bad : Arrays.<List<String>>asList(null, List.of(), List.of("positive"), List.of("MAYBE"),
                List.of("POSITIVE", " NEGATIVE"))) {
            var r = new GenerationApiRequest("x", DataGenerationFixtures.approvedPlan(), 5, bad, 1L);
            assertEquals(ApiErrorCode.INVALID_CATEGORIES, rejected(r).code(), String.valueOf(bad));
        }
    }

    @Test
    void duplicateCategoriesAreCollapsed() {
        assertEquals(List.of("POSITIVE"), service().generate(request(2, 1L, "POSITIVE", "POSITIVE")).categories());
    }

    // Seed ---------------------------------------------------------------------------------

    @Test
    void missingSeedIsRejected() {
        var r = new GenerationApiRequest("x", DataGenerationFixtures.approvedPlan(), 5, List.of("POSITIVE"), null);
        assertEquals(ApiErrorCode.INVALID_SEED, rejected(r).code());
    }

    // Engine errors are translated to API codes ----------------------------------------------

    @Test
    void everyEngineErrorCodeHasAnApiCode() {
        assertEquals(ApiErrorCode.INVALID_RECORD_COUNT, translated(GenerationErrorCode.INVALID_RECORD_COUNT));
        assertEquals(ApiErrorCode.INVALID_CATEGORIES, translated(GenerationErrorCode.UNSUPPORTED_SCENARIO));
        assertEquals(ApiErrorCode.MALFORMED_REQUEST, translated(GenerationErrorCode.MISSING_PARAMETER));
        assertEquals(ApiErrorCode.IMPOSSIBLE_CONSTRAINTS, translated(GenerationErrorCode.IMPOSSIBLE_CONSTRAINTS));
        assertEquals(ApiErrorCode.NO_FEASIBLE_SCENARIOS, translated(GenerationErrorCode.NO_FEASIBLE_SCENARIOS));
        assertEquals(ApiErrorCode.GENERATION_FAILED, translated(GenerationErrorCode.GENERATION_FAILED));
    }

    private static ApiErrorCode translated(GenerationErrorCode code) {
        return DataGenerationService.translate(new GenerationException(new GenerationError(code, "m", List.of()))).code();
    }

    // No LLM or MCP dependency ----------------------------------------------------------------

    @Test
    void generationServiceHasNoDependencyOnTheAiOrMcpLayers() throws Exception {
        Constructor<?>[] constructors = DataGenerationService.class.getDeclaredConstructors();
        assertEquals(1, constructors.length);
        assertEquals(List.of(CustomerDataGenerator.class), Arrays.asList(constructors[0].getParameterTypes()));

        for (Field f : DataGenerationService.class.getDeclaredFields()) {
            assertFalse(f.getType().getPackageName().contains(".ai"), f.getType().getName());
            assertFalse(f.getType().getName().contains("mcp"), f.getType().getName());
        }
    }
}
