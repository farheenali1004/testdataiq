package com.testdataiq.backend.ai;

import static com.testdataiq.backend.ai.AnalysisFixtures.BOUNDARY_TOOL;
import static com.testdataiq.backend.ai.AnalysisFixtures.SCHEMA_TOOL;
import static com.testdataiq.backend.ai.AnalysisFixtures.VALID_REPLY;
import static com.testdataiq.backend.ai.AnalysisFixtures.analyzer;
import static com.testdataiq.backend.ai.AnalysisFixtures.obedientModel;
import static com.testdataiq.backend.ai.AnalysisFixtures.okTool;
import static com.testdataiq.backend.ai.AnalysisFixtures.tools;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class RequirementAnalysisControllerTest {

    private static MockMvc mvc(RequirementAnalyzer analyzer) {
        return MockMvcBuilders.standaloneSetup(new RequirementAnalysisController(analyzer)).build();
    }

    private static MockMvc working() {
        return mvc(analyzer(obedientModel(VALID_REPLY), tools(okTool(SCHEMA_TOOL), okTool(BOUNDARY_TOOL))));
    }

    private static String body(String text) {
        return "{\"requirements\":\"" + text + "\"}";
    }

    @Test
    void successReturnsTheStructuredAnalysis() throws Exception {
        working().perform(post("/api/analysis/requirements").contentType(MediaType.APPLICATION_JSON)
                        .content(body("age 18 to 65, email unique, balance not negative")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.datasetName").value("Customer Registration"))
                .andExpect(jsonPath("$.rules.length()").value(4))
                .andExpect(jsonPath("$.rules[0].ruleId").value("R1"))
                .andExpect(jsonPath("$.scenarioSummary.totalScenarios").value(14))
                .andExpect(jsonPath("$.mcp.status").value("USED"))
                .andExpect(jsonPath("$.mcp.invocations.length()").value(2));
    }

    @Test
    void failuresUseTheCodeSpecificStatusAndAStructuredBody() throws Exception {
        MockMvc mcpDown = mvc(analyzer(obedientModel(VALID_REPLY), () -> {
            throw new AnalysisException(AnalysisErrorCode.MCP_UNAVAILABLE, "down", java.util.List.of("why"));
        }));
        mcpDown.perform(post("/api/analysis/requirements").contentType(MediaType.APPLICATION_JSON).content(body("x")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("MCP_UNAVAILABLE"))
                .andExpect(jsonPath("$.message").value("down"))
                .andExpect(jsonPath("$.details[0]").value("why"));

        MockMvc badRules = mvc(analyzer(obedientModel(
                "{\"rules\":[{\"field\":\"nickname\",\"operator\":\"MIN\",\"value\":\"1\"}]}"),
                tools(okTool(SCHEMA_TOOL), okTool(BOUNDARY_TOOL))));
        badRules.perform(post("/api/analysis/requirements").contentType(MediaType.APPLICATION_JSON).content(body("x")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error").value("INVALID_RULES"));
    }

    @Test
    void blankRequirementsAreABadRequest() throws Exception {
        working().perform(post("/api/analysis/requirements").contentType(MediaType.APPLICATION_JSON).content(body("  ")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_REQUIREMENTS"));
    }

    @Test
    void errorBodiesNeverContainTheConfiguredApiKey() throws Exception {
        var noKey = new RequirementAnalyzer(new AiSettings("", "m", null, null), obedientModel(VALID_REPLY),
                tools(okTool(SCHEMA_TOOL), okTool(BOUNDARY_TOOL)));
        mvc(noKey).perform(post("/api/analysis/requirements").contentType(MediaType.APPLICATION_JSON).content(body("x")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("AI_NOT_CONFIGURED"))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("sk-"))));
    }
}
