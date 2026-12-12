package com.testdataiq.mcp.tools;

import com.testdataiq.backend.generation.BoundaryAnalysis;
import com.testdataiq.backend.generation.GenerationRequest;
import com.testdataiq.backend.generation.ScenarioCategory;
import com.testdataiq.backend.validation.ContradictoryRulesException;
import com.testdataiq.backend.validation.InvalidRuleException;
import com.testdataiq.backend.validation.Rule;
import com.testdataiq.backend.validation.RuleParser;
import com.testdataiq.backend.validation.RuleSet;
import com.testdataiq.backend.validation.SupportedSchema;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * MCP tools exposed on port 8086. Each tool delegates to the deterministic engines in the backend
 * library; no rule logic lives here.
 *
 * <p>Invalid arguments are reported with the MCP tool-error status ({@code isError: true}), and the
 * result body keeps the structured {@code error}, {@code message} and {@code details} fields so the
 * calling model can read and correct its input. Successful results are unchanged ({@code isError: false}).
 */
@Component
public class TestDataIqTools {

    public static final String SCHEMA_TOOL = "get_supported_schema";
    public static final String BOUNDARY_TOOL = "get_boundary_values";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    /** One rule in a boundary request, for example {"field": "age", "operator": "MIN", "argument": "18"}. */
    public record RuleSpec(
            @McpToolParam(description = "Field name exactly as listed by get_supported_schema, for example age, email, mobileNumber") String field,
            @McpToolParam(description = "Operator name, for example MIN, MAX, UNIQUE, REQUIRED") String operator,
            @McpToolParam(description = "Operator argument as text, for example 18; omit for operators that take none",
                    required = false) String argument) {
    }

    public record SchemaResponse(SupportedSchema.Description schema, List<String> generationCategories,
                                 int minRecordCount, int maxRecordCount) {
    }

    public record BoundaryValueItem(String scenarioId, String description, String ruleId, String field,
                                    String expectedResult, String kind, BigDecimal value) {
    }

    public record UnavailableItem(String scenarioId, String description, String reason) {
    }

    public record BoundaryResponse(String error, String message, List<String> details,
                                   List<BoundaryValueItem> boundaries, List<UnavailableItem> unavailable) {

        static BoundaryResponse failure(String error, String message, List<String> details) {
            return new BoundaryResponse(error, message, details, null, null);
        }
    }

    @McpTool(name = SCHEMA_TOOL,
            annotations = @McpTool.McpAnnotations(title = "Get supported schema", readOnlyHint = true, destructiveHint = false,
                    idempotentHint = true, openWorldHint = false),
            description = "Lists the supported fields (with type and allowed operators), the operators "
                    + "(with whether they take an argument), the generation categories, and the record-count range.")
    public SchemaResponse getSupportedSchema() {
        return new SchemaResponse(
                SupportedSchema.describe(),
                Arrays.stream(ScenarioCategory.values()).map(Enum::name).toList(),
                GenerationRequest.MIN_RECORD_COUNT,
                GenerationRequest.MAX_RECORD_COUNT);
    }

    @McpTool(name = BOUNDARY_TOOL,
            annotations = @McpTool.McpAnnotations(title = "Get boundary values", readOnlyHint = true, destructiveHint = false,
                    idempotentHint = true, openWorldHint = false),
            description = "Given validation rules, returns the boundary values that can be generated for them, "
                    + "each with its expected result (VALID or INVALID) and the rule it targets. Unproducible "
                    + "boundaries are listed with a reason. Errors are returned in the error field.")
    public CallToolResult getBoundaryValues(
            @McpToolParam(description = "The rules to analyze, for example [{field: age, operator: MIN, argument: 18}]")
            List<RuleSpec> rules) {
        return toResult(analyze(rules));
    }

    private BoundaryResponse analyze(List<RuleSpec> rules) {
        if (rules == null || rules.isEmpty()) {
            return BoundaryResponse.failure("MISSING_PARAMETER", "at least one rule is required", List.of());
        }
        try {
            List<Rule> parsed = rules.stream().map(TestDataIqTools::toRule).toList();
            RuleSet ruleSet = RuleSet.of(parsed);
            BoundaryAnalysis.Report report = BoundaryAnalysis.analyze(ruleSet);
            return new BoundaryResponse(
                    null, null, null,
                    report.boundaries().stream()
                            .map(b -> new BoundaryValueItem(b.scenarioId(), b.description(), b.ruleId(),
                                    b.field(), b.expectedResult(), b.kind(), b.parameter()))
                            .toList(),
                    report.unavailable().stream()
                            .map(u -> new UnavailableItem(u.scenarioId(), u.description(), u.reason()))
                            .toList());
        } catch (InvalidRuleException e) {
            return BoundaryResponse.failure("INVALID_RULE", e.getMessage(), List.of());
        } catch (ContradictoryRulesException e) {
            return BoundaryResponse.failure("CONTRADICTORY_RULES", e.getMessage(), List.of());
        }
    }

    /** Success keeps isError=false; any response carrying an error code is sent with isError=true. */
    static CallToolResult toResult(BoundaryResponse response) {
        try {
            return CallToolResult.builder()
                    .isError(response.error() != null)
                    .addTextContent(JSON.writeValueAsString(response))
                    .build();
        } catch (JacksonException e) {
            return CallToolResult.builder().isError(true)
                    .addTextContent("{\"error\":\"INTERNAL_ERROR\",\"message\":\"could not serialize result\"}")
                    .build();
        }
    }

    static Rule toRule(RuleSpec spec) {
        if (spec == null) {
            throw new InvalidRuleException("rule must not be null");
        }
        return RuleParser.parse(spec.field(), spec.operator(), spec.argument());
    }
}
