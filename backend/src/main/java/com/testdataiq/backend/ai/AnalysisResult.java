package com.testdataiq.backend.ai;

import java.util.List;
import java.util.Map;

/**
 * Outcome of a requirement analysis: rules that passed Java validation, the scenarios the existing
 * planner derived from them, whatever the LLM could not map to rules, and honest MCP usage evidence.
 */
public record AnalysisResult(String datasetName, List<ExtractedRule> rules, ScenarioSummary scenarioSummary,
                             List<String> unsupportedRequirements, List<String> clarificationQuestions,
                             List<String> warnings, McpInvocationStatus mcp, String model) {

    /** A validated rule. {@code ruleId} is the id the planner and generator use (R1, R2, ...). */
    public record ExtractedRule(String ruleId, String field, String operator, String value, String description) {
    }

    public record ScenarioSummary(int totalScenarios, Map<String, Integer> byCategory,
                                  List<ScenarioItem> scenarios, List<InfeasibleItem> infeasible) {
    }

    public record ScenarioItem(String id, String name, String category, String expectedResult,
                               String targetRuleId, String targetField) {
    }

    public record InfeasibleItem(String scenarioId, String name, String reason) {
    }

    /** {@code status} is USED when at least one MCP tool was invoked, otherwise NOT_USED. */
    public record McpInvocationStatus(String status, List<String> toolsAvailable, List<ToolInvocation> invocations) {

        public static final String USED = "USED";
        public static final String NOT_USED = "NOT_USED";
    }
}
