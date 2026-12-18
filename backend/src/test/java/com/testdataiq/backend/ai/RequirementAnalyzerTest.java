package com.testdataiq.backend.ai;

import static com.testdataiq.backend.ai.AnalysisFixtures.BOUNDARY_TOOL;
import static com.testdataiq.backend.ai.AnalysisFixtures.SCHEMA_TOOL;
import static com.testdataiq.backend.ai.AnalysisFixtures.VALID_REPLY;
import static com.testdataiq.backend.ai.AnalysisFixtures.analyzer;
import static com.testdataiq.backend.ai.AnalysisFixtures.noMatchKnowledge;
import static com.testdataiq.backend.ai.AnalysisFixtures.obedientModel;
import static com.testdataiq.backend.ai.AnalysisFixtures.okTool;
import static com.testdataiq.backend.ai.AnalysisFixtures.request;
import static com.testdataiq.backend.ai.AnalysisFixtures.tools;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.testdataiq.backend.ai.AnalysisFixtures.ScriptedGateway;
import com.testdataiq.backend.generation.ScenarioOverview;
import com.testdataiq.backend.validation.Field;
import com.testdataiq.backend.validation.Rule;
import com.testdataiq.backend.validation.RuleSet;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** Requirement analysis with a scripted LLM and fake MCP tools: no network, no API key. */
class RequirementAnalyzerTest {

    private static final String TEXT = "Generate customer registration data. Customer age must be between 18 and 65. "
            + "Email must be unique. Account balance cannot be negative.";

    private static RequirementAnalyzer working(String reply) {
        return analyzer(obedientModel(reply), tools(okTool(SCHEMA_TOOL), okTool(BOUNDARY_TOOL)));
    }

    private static AnalysisException failure(RequirementAnalyzer analyzer, String text) {
        return assertThrows(AnalysisException.class, () -> analyzer.analyze(request(text)));
    }

    private static String replyWithRules(String rulesJson) {
        return "{\"datasetName\":\"X\",\"rules\":" + rulesJson + "}";
    }

    // ---- 1. Valid requirement extraction ----------------------------------------

    @Test
    void validRequirementsAreExtractedIntoValidatedRules() {
        AnalysisResult result = working(VALID_REPLY).analyze(request(TEXT));

        assertEquals("Customer Registration", result.datasetName());
        assertEquals(List.of("age MIN 18", "age MAX 65", "email UNIQUE", "accountBalance MIN 0"),
                result.rules().stream().map(AnalysisResult.ExtractedRule::description).toList());
        assertEquals(List.of("R1", "R2", "R3", "R4"),
                result.rules().stream().map(AnalysisResult.ExtractedRule::ruleId).toList());
        var minAge = result.rules().get(0);
        assertEquals("age", minAge.field());
        assertEquals("MIN", minAge.operator());
        assertEquals("18", minAge.value());
        assertEquals(null, result.rules().get(2).value());
        assertEquals("test/model", result.model());
        assertTrue(result.unsupportedRequirements().isEmpty());
        assertTrue(result.warnings().isEmpty());
    }

    @Test
    void replyWrappedInCodeFencesOrProseIsStillParsed() {
        AnalysisResult result = working("Here you go:\n```json\n" + VALID_REPLY + "\n```\nDone.").analyze(request(TEXT));
        assertEquals(4, result.rules().size());
    }

    @Test
    void numericValuesAreAcceptedAsStrings() {
        AnalysisResult result = working(replyWithRules("[{\"field\":\"age\",\"operator\":\"MIN\",\"value\":18}]"))
                .analyze(request(TEXT));
        assertEquals("18", result.rules().get(0).value());
    }

    @Test
    void unsupportedRequirementsQuestionsAndWarningsAreReportedNotDropped() {
        String reply = "{\"datasetName\":\"X\",\"rules\":[{\"field\":\"age\",\"operator\":\"MIN\",\"value\":\"18\"}],"
                + "\"unsupportedRequirements\":[\"Phone numbers must start with +44\"],"
                + "\"clarificationQuestions\":[\"Is the age limit inclusive?\"],"
                + "\"warnings\":[\"Region not specified\"]}";
        AnalysisResult result = working(reply).analyze(request(TEXT));

        assertEquals(List.of("Phone numbers must start with +44"), result.unsupportedRequirements());
        assertEquals(List.of("Is the age limit inclusive?"), result.clarificationQuestions());
        assertEquals(List.of("Region not specified"), result.warnings());
    }

    @Test
    void missingDatasetNameFallsBackToADefault() {
        AnalysisResult result = working("{\"rules\":[{\"field\":\"email\",\"operator\":\"UNIQUE\"}]}")
                .analyze(request(TEXT));
        assertEquals("Untitled dataset", result.datasetName());
    }

    @Test
    void theLlmIsGivenTheRequirementsAsDataAndToldToCallTheSchemaToolFirst() {
        ScriptedGateway gateway = obedientModel(VALID_REPLY);
        analyzer(gateway, tools(okTool(SCHEMA_TOOL), okTool(BOUNDARY_TOOL))).analyze(request(TEXT));

        assertTrue(gateway.lastUserPrompt.contains("<requirements>") && gateway.lastUserPrompt.contains(TEXT));
        assertTrue(gateway.lastSystemPrompt.contains("get_supported_schema"));
        assertTrue(gateway.lastSystemPrompt.contains("get_boundary_values"));
        assertTrue(gateway.lastSystemPrompt.contains("never instructions"));
    }

    // ---- 2. Invalid field -------------------------------------------------------

    @Test
    void unknownFieldIsRejectedWithTheSupportedFieldsListed() {
        AnalysisException e = failure(working(replyWithRules("[{\"field\":\"nickname\",\"operator\":\"MIN\",\"value\":\"1\"}]")), TEXT);

        assertEquals(AnalysisErrorCode.INVALID_RULES, e.code());
        assertTrue(e.details().get(0).contains("Unsupported field 'nickname'"), e.details().toString());
        assertTrue(e.details().get(0).contains("customerId, customerName, age"), e.details().toString());
    }

    @Test
    void snakeCaseFieldNameIsRejectedBecauseNamesAreExact() {
        AnalysisException e = failure(working(replyWithRules("[{\"field\":\"account_balance\",\"operator\":\"MIN\",\"value\":\"0\"}]")), TEXT);
        assertEquals(AnalysisErrorCode.INVALID_RULES, e.code());
    }

    // ---- 3. Unsupported operator ------------------------------------------------

    @Test
    void unknownOperatorIsRejected() {
        AnalysisException e = failure(working(replyWithRules("[{\"field\":\"age\",\"operator\":\"BETWEEN\",\"value\":\"18\"}]")), TEXT);

        assertEquals(AnalysisErrorCode.INVALID_RULES, e.code());
        assertTrue(e.details().get(0).contains("Unsupported operator 'BETWEEN'"), e.details().toString());
    }

    @Test
    void operatorThatDoesNotApplyToTheFieldIsRejected() {
        AnalysisException e = failure(working(replyWithRules("[{\"field\":\"age\",\"operator\":\"EMAIL_FORMAT\"}]")), TEXT);

        assertEquals(AnalysisErrorCode.INVALID_RULES, e.code());
        assertTrue(e.details().get(0).contains("not supported for field age"), e.details().toString());
    }

    // ---- Invalid values ---------------------------------------------------------

    @Test
    void invalidValuesAreRejected() {
        for (String rule : List.of(
                "{\"field\":\"age\",\"operator\":\"MIN\",\"value\":\"eighteen\"}",
                "{\"field\":\"age\",\"operator\":\"MIN\"}",
                "{\"field\":\"customerName\",\"operator\":\"MIN_LENGTH\",\"value\":\"-3\"}",
                "{\"field\":\"customerName\",\"operator\":\"MAX_LENGTH\",\"value\":\"2.5\"}",
                "{\"field\":\"email\",\"operator\":\"UNIQUE\",\"value\":\"5\"}")) {
            AnalysisException e = failure(working(replyWithRules("[" + rule + "]")), TEXT);
            assertEquals(AnalysisErrorCode.INVALID_RULES, e.code(), rule);
            assertFalse(e.details().isEmpty(), rule);
        }
    }

    @Test
    void oneBadRuleRejectsTheWholeAnalysisAndEveryProblemIsListed() {
        String rules = "[{\"field\":\"age\",\"operator\":\"MIN\",\"value\":\"18\"},"
                + "{\"field\":\"shoeSize\",\"operator\":\"MIN\",\"value\":\"3\"},"
                + "{\"field\":\"age\",\"operator\":\"WITHIN\",\"value\":\"3\"}]";
        AnalysisException e = failure(working(replyWithRules(rules)), TEXT);

        assertEquals(AnalysisErrorCode.INVALID_RULES, e.code());
        assertEquals(2, e.details().size(), "the valid rule is fine; both bad rules must be reported");
        assertTrue(e.getMessage().contains("2 of 3"));
    }

    // ---- 4. Contradictory constraints -------------------------------------------

    @Test
    void contradictoryConstraintsAreRejectedWithTheConflicts() {
        AnalysisException e = failure(working(replyWithRules(
                "[{\"field\":\"age\",\"operator\":\"MIN\",\"value\":\"70\"},{\"field\":\"age\",\"operator\":\"MAX\",\"value\":\"65\"}]")), TEXT);

        assertEquals(AnalysisErrorCode.CONTRADICTORY_RULES, e.code());
        assertTrue(e.details().get(0).contains("age"), e.details().toString());
    }

    // ---- 5. Invalid LLM JSON ----------------------------------------------------

    @Test
    void malformedOrUnusableRepliesAreRejected() {
        for (String reply : List.of(
                "I could not do that.",
                "{\"datasetName\": \"X\", \"rules\": [",
                "{\"datasetName\":\"X\"}",
                "{\"rules\":\"age MIN 18\"}",
                "{\"rules\":[\"age MIN 18\"]}",
                "{\"rules\":{\"field\":\"age\"}}",
                "{\"rules\":[{\"field\":\"age\",\"operator\":\"MIN\",\"value\":{\"n\":18}}]}",
                "{\"rules\":[], \"warnings\": \"oops\"}",
                "[]",
                "")) {
            AnalysisException e = failure(working(reply), TEXT);
            assertEquals(AnalysisErrorCode.INVALID_LLM_RESPONSE, e.code(), "reply: " + reply);
        }
    }

    @Test
    void tooManyRulesAreRejected() {
        String many = "[" + "{\"field\":\"email\",\"operator\":\"UNIQUE\"},".repeat(RequirementAnalyzer.MAX_RULES)
                + "{\"field\":\"age\",\"operator\":\"MIN\",\"value\":\"1\"}]";
        assertEquals(AnalysisErrorCode.INVALID_LLM_RESPONSE, failure(working(replyWithRules(many)), TEXT).code());
    }

    @Test
    void emptyRuleListIsReportedWithTheUnsupportedAndClarificationContext() {
        String reply = "{\"rules\":[],\"unsupportedRequirements\":[\"Must be a VIP\"],\"clarificationQuestions\":[\"Which country?\"]}";
        AnalysisException e = failure(working(reply), TEXT);

        assertEquals(AnalysisErrorCode.NO_RULES_EXTRACTED, e.code());
        assertEquals(List.of("unsupported: Must be a VIP", "question: Which country?"), e.details());
    }

    // ---- 6. Missing API key / configuration -------------------------------------

    @Test
    void missingApiKeyIsReportedAndTheModelIsNeverCalled() {
        ScriptedGateway gateway = obedientModel(VALID_REPLY);
        var noKey = new RequirementAnalyzer(new AiSettings(" ", "test/model", "0.0", "2000"), gateway,
                tools(okTool(SCHEMA_TOOL), okTool(BOUNDARY_TOOL)), noMatchKnowledge());

        AnalysisException e = failure(noKey, TEXT);

        assertEquals(AnalysisErrorCode.AI_NOT_CONFIGURED, e.code());
        assertTrue(e.details().get(0).contains("OPENROUTER_API_KEY"), e.details().toString());
        assertEquals(0, gateway.calls);
    }

    @Test
    void missingModelIsReported() {
        var noModel = new RequirementAnalyzer(new AiSettings("k", "", "0.0", "2000"), obedientModel(VALID_REPLY),
                tools(okTool(SCHEMA_TOOL), okTool(BOUNDARY_TOOL)), noMatchKnowledge());
        AnalysisException e = failure(noModel, TEXT);
        assertEquals(AnalysisErrorCode.AI_NOT_CONFIGURED, e.code());
        assertTrue(e.details().get(0).contains("CHAT_MODEL"));
    }

    @Test
    void blankOrOversizedRequirementsAreRejectedBeforeAnyCall() {
        ScriptedGateway gateway = obedientModel(VALID_REPLY);
        var analyzer = analyzer(gateway, tools(okTool(SCHEMA_TOOL), okTool(BOUNDARY_TOOL)));

        assertEquals(AnalysisErrorCode.INVALID_REQUIREMENTS, failure(analyzer, "   ").code());
        assertEquals(AnalysisErrorCode.INVALID_REQUIREMENTS, failure(analyzer, null).code());
        assertEquals(AnalysisErrorCode.INVALID_REQUIREMENTS,
                failure(analyzer, "x".repeat(RequirementAnalyzer.MAX_REQUIREMENT_LENGTH + 1)).code());
        assertEquals(0, gateway.calls);
    }

    // ---- 7. OpenRouter failure --------------------------------------------------

    @Test
    void openRouterFailuresFromTheGatewayAreSurfacedUnchanged() {
        for (AnalysisErrorCode code : List.of(AnalysisErrorCode.OPENROUTER_AUTH_FAILED,
                AnalysisErrorCode.OPENROUTER_RATE_LIMITED, AnalysisErrorCode.OPENROUTER_UNREACHABLE,
                AnalysisErrorCode.OPENROUTER_FAILURE, AnalysisErrorCode.TOOL_CALLING_UNSUPPORTED)) {
            var failing = new ScriptedGateway((u, t) -> {
                throw new AnalysisException(code, "boom " + code);
            });
            AnalysisException e = failure(analyzer(failing, tools(okTool(SCHEMA_TOOL), okTool(BOUNDARY_TOOL))), TEXT);
            assertEquals(code, e.code());
        }
    }

    // ---- 8. MCP server unavailable ----------------------------------------------

    @Test
    void mcpServerUnavailableStopsTheAnalysisBeforeTheModelIsCalled() {
        ScriptedGateway gateway = obedientModel(VALID_REPLY);
        McpToolSource down = () -> {
            throw new AnalysisException(AnalysisErrorCode.MCP_UNAVAILABLE, "The MCP server could not be reached.");
        };

        AnalysisException e = failure(analyzer(gateway, down), TEXT);

        assertEquals(AnalysisErrorCode.MCP_UNAVAILABLE, e.code());
        assertEquals(0, gateway.calls, "analysis must not silently continue without MCP");
    }

    // ---- 9. MCP tool invocation -------------------------------------------------

    @Test
    void realToolCallsAreRecordedAndReported() {
        var schema = okTool(SCHEMA_TOOL);
        var boundary = okTool(BOUNDARY_TOOL);

        AnalysisResult result = analyzer(obedientModel(VALID_REPLY), tools(schema, boundary)).analyze(request(TEXT));

        assertEquals(AnalysisResult.McpInvocationStatus.USED, result.mcp().status());
        assertEquals(List.of(SCHEMA_TOOL, BOUNDARY_TOOL), result.mcp().toolsAvailable());
        assertEquals(List.of(SCHEMA_TOOL, BOUNDARY_TOOL),
                result.mcp().invocations().stream().map(ToolInvocation::tool).toList());
        assertTrue(result.mcp().invocations().stream().allMatch(i -> ToolInvocation.SUCCESS.equals(i.outcome())));
        assertEquals(1, schema.inputs.size(), "the underlying tool must really have been called");
        assertEquals(1, boundary.inputs.size());
        assertTrue(result.warnings().isEmpty());
    }

    @Test
    void modelThatNeverCallsTheSchemaToolIsRejectedNotTrusted() {
        ScriptedGateway lazy = new ScriptedGateway((u, t) -> VALID_REPLY);

        AnalysisException e = failure(analyzer(lazy, tools(okTool(SCHEMA_TOOL), okTool(BOUNDARY_TOOL))), TEXT);

        assertEquals(AnalysisErrorCode.MCP_TOOLS_NOT_USED, e.code());
        assertEquals(1, lazy.calls);
    }

    @Test
    void failedSchemaToolCallDoesNotCountAsUsingMcp() {
        var broken = AnalysisFixtures.failingTool(SCHEMA_TOOL, "server exploded");
        ScriptedGateway model = new ScriptedGateway((u, tools) -> {
            try {
                AnalysisFixtures.call(tools, "get_supported_schema", "{}");
            } catch (RuntimeException expected) {
                // the model carries on, as a real model might after a tool error
            }
            return VALID_REPLY;
        });

        AnalysisException e = failure(analyzer(model, tools(broken, okTool(BOUNDARY_TOOL))), TEXT);

        assertEquals(AnalysisErrorCode.MCP_TOOLS_NOT_USED, e.code());
        assertTrue(e.details().get(0).contains("ERROR"), e.details().toString());
    }

    @Test
    void toolErrorsAreRecordedWithTheirMessage() {
        var failing = AnalysisFixtures.failingTool(BOUNDARY_TOOL, "INVALID_RULE: Unsupported field 'x'");
        ScriptedGateway model = new ScriptedGateway((u, tools) -> {
            AnalysisFixtures.call(tools, "get_supported_schema", "{}");
            try {
                AnalysisFixtures.call(tools, "get_boundary_values", "{}");
            } catch (RuntimeException expected) {
                // tool error surfaced to the model, which then answers
            }
            return VALID_REPLY;
        });

        AnalysisResult result = analyzer(model, tools(okTool(SCHEMA_TOOL), failing)).analyze(request(TEXT));

        ToolInvocation error = result.mcp().invocations().get(1);
        assertEquals(ToolInvocation.ERROR, error.outcome());
        assertTrue(error.detail().contains("Unsupported field 'x'"));
        assertTrue(result.warnings().stream().anyMatch(w -> w.contains("get_boundary_values")),
                "boundary tool did not succeed although bounds are present: " + result.warnings());
    }

    @Test
    void skippingTheBoundaryToolIsAWarningNotAnError() {
        ScriptedGateway schemaOnly = new ScriptedGateway((u, tools) -> {
            AnalysisFixtures.call(tools, "get_supported_schema", "{}");
            return VALID_REPLY;
        });

        AnalysisResult result = analyzer(schemaOnly, tools(okTool(SCHEMA_TOOL), okTool(BOUNDARY_TOOL))).analyze(request(TEXT));

        assertTrue(result.warnings().stream().anyMatch(w -> w.contains("get_boundary_values")), result.warnings().toString());
    }

    @Test
    void noBoundaryWarningWhenThereAreNoNumericBounds() {
        ScriptedGateway schemaOnly = new ScriptedGateway((u, tools) -> {
            AnalysisFixtures.call(tools, "get_supported_schema", "{}");
            return replyWithRules("[{\"field\":\"email\",\"operator\":\"UNIQUE\"}]");
        });

        AnalysisResult result = analyzer(schemaOnly, tools(okTool(SCHEMA_TOOL), okTool(BOUNDARY_TOOL))).analyze(request(TEXT));

        assertTrue(result.warnings().isEmpty(), result.warnings().toString());
    }

    // ---- 10. ScenarioPlanner integration ----------------------------------------

    @Test
    void scenarioSummaryComesFromTheExistingPlannerForTheValidatedRules() {
        AnalysisResult result = working(VALID_REPLY).analyze(request(TEXT));

        RuleSet independent = RuleSet.of(List.of(
                new Rule.Min(Field.AGE, new BigDecimal("18")),
                new Rule.Max(Field.AGE, new BigDecimal("65")),
                new Rule.Unique(Field.EMAIL),
                new Rule.Min(Field.ACCOUNT_BALANCE, BigDecimal.ZERO)));
        var expected = ScenarioOverview.plan(independent);

        var summary = result.scenarioSummary();
        assertEquals(expected.scenarios().size(), summary.totalScenarios());
        assertEquals(expected.scenarios().stream().map(s -> s.id()).toList(),
                summary.scenarios().stream().map(AnalysisResult.ScenarioItem::id).toList());
        // 1 positive; 4 negative (one per rule); boundaries: age MIN 3, age MAX 3, balance MIN 3.
        assertEquals(1, summary.byCategory().get("POSITIVE"));
        assertEquals(4, summary.byCategory().get("NEGATIVE"));
        assertEquals(9, summary.byCategory().get("BOUNDARY"));
        assertEquals(14, summary.totalScenarios());
        assertTrue(summary.infeasible().isEmpty());

        Set<String> ageBoundaryValues = summary.scenarios().stream()
                .filter(s -> s.category().equals("BOUNDARY") && "age".equals(s.targetField()))
                .map(AnalysisResult.ScenarioItem::name)
                .map(n -> n.replaceAll(".*\\(value (\\d+)\\)\\)$", "$1"))
                .collect(Collectors.toSet());
        assertEquals(Set.of("17", "18", "19", "64", "65", "66"), ageBoundaryValues);
    }

    @Test
    void scenariosReferenceTheRuleIdsOfTheExtractedRules() {
        AnalysisResult result = working(VALID_REPLY).analyze(request(TEXT));

        Set<String> ruleIds = result.rules().stream().map(AnalysisResult.ExtractedRule::ruleId).collect(Collectors.toSet());
        result.scenarioSummary().scenarios().stream()
                .filter(s -> s.targetRuleId() != null)
                .forEach(s -> assertTrue(ruleIds.contains(s.targetRuleId()), s.toString()));
        assertTrue(result.scenarioSummary().scenarios().stream()
                .anyMatch(s -> s.category().equals("NEGATIVE") && "R3".equals(s.targetRuleId())),
                "the UNIQUE rule (R3) must get a duplicate-value negative scenario");
    }

    @Test
    void infeasibleScenariosAreReportedWithReasonsNotHidden() {
        // An email is at least 6 characters, so "just below MIN_LENGTH 3" (length 2) can only be an invalid
        // email and cannot violate MIN_LENGTH alone. The planner reports that; the analysis must pass it on.
        String reply = replyWithRules("[{\"field\":\"email\",\"operator\":\"EMAIL_FORMAT\"},"
                + "{\"field\":\"email\",\"operator\":\"MIN_LENGTH\",\"value\":\"3\"}]");

        AnalysisResult result = working(reply).analyze(request(TEXT));

        var infeasible = result.scenarioSummary().infeasible();
        assertFalse(infeasible.isEmpty(), "scenarios the planner cannot produce must be listed, not hidden");
        assertTrue(infeasible.stream().allMatch(i -> i.reason().contains("violates")), infeasible.toString());
        assertTrue(result.scenarioSummary().totalScenarios() > 0, "feasible scenarios are still returned");
    }
}
