package com.testdataiq.backend.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Opt-in live test against the real OpenRouter model and the real MCP server. It spends API credits, so
 * it never runs in a normal build. Run it with:
 *
 * <pre>
 * TESTDATAIQ_LIVE_LLM=true OPENROUTER_API_KEY=... CHAT_MODEL=... mvn test -Dtest=LiveRequirementAnalysisTest
 * </pre>
 *
 * The configuration comes from the environment (no overrides here), and mcp-server must be running.
 */
@EnabledIfEnvironmentVariable(named = "TESTDATAIQ_LIVE_LLM", matches = "true")
@SpringBootTest
class LiveRequirementAnalysisTest {

    @Autowired
    private RequirementAnalyzer analyzer;

    @Test
    void customerRegistrationRequirementsAreAnalyzedWithRealMcpToolCalls() {
        AnalysisResult result;
        try {
            result = analyzer.analyze(new AnalysisRequest(
                    "Generate customer registration data. Customer age must be between 18 and 65. "
                            + "Email must be unique. Account balance cannot be negative."));
        } catch (AnalysisException e) {
            // Print the structured error so a failed live run can be diagnosed (details never hold secrets).
            System.out.println("LIVE ERROR " + e.code() + ": " + e.getMessage());
            e.details().forEach(d -> System.out.println("LIVE ERROR DETAIL " + d));
            throw e;
        }

        System.out.println("LIVE RESULT model=" + result.model() + " dataset=" + result.datasetName());
        result.rules().forEach(r -> System.out.println("LIVE RULE " + r.ruleId() + " " + r.description()));
        result.mcp().invocations().forEach(i -> System.out.println("LIVE MCP " + i));
        System.out.println("LIVE SCENARIOS " + result.scenarioSummary().totalScenarios() + " "
                + result.scenarioSummary().byCategory());

        assertEquals(AnalysisResult.McpInvocationStatus.USED, result.mcp().status());
        assertTrue(result.mcp().invocations().stream().anyMatch(i ->
                RequiredTools.matches(i.tool(), RequiredTools.SCHEMA) && ToolInvocation.SUCCESS.equals(i.outcome())));
        List<String> rules = result.rules().stream().map(AnalysisResult.ExtractedRule::description).toList();
        assertTrue(rules.contains("age MIN 18"), rules.toString());
        assertTrue(rules.contains("age MAX 65"), rules.toString());
        assertTrue(rules.contains("email UNIQUE"), rules.toString());
        assertTrue(rules.contains("accountBalance MIN 0"), rules.toString());
        assertFalse(result.scenarioSummary().scenarios().isEmpty());
    }
}
