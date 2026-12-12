package com.testdataiq.mcp.tools;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.testdataiq.mcp.tools.TestDataIqTools.RuleSpec;
import com.testdataiq.mcp.tools.TestDataIqTools.SchemaResponse;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class TestDataIqToolsTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final TestDataIqTools tools = new TestDataIqTools();

    private static JsonNode body(CallToolResult result) {
        assertEquals(1, result.content().size());
        return JSON.readTree(((TextContent) result.content().get(0)).text());
    }

    @Test
    void schemaListsEveryFieldWithItsOperatorsAndTheRecordCountRange() {
        SchemaResponse schema = tools.getSupportedSchema();

        Set<String> fields = schema.schema().fields().stream()
                .map(f -> f.name()).collect(Collectors.toSet());
        assertEquals(Set.of("customerId", "customerName", "age", "email", "mobileNumber", "accountBalance"),
                fields);
        var age = schema.schema().fields().stream().filter(f -> f.name().equals("age")).findFirst().orElseThrow();
        assertEquals("INTEGER", age.type());
        assertTrue(age.operators().contains("MIN") && age.operators().contains("MAX"));
        assertTrue(schema.schema().operators().stream().anyMatch(o -> o.name().equals("MIN") && o.takesArgument()));
        assertTrue(schema.schema().operators().stream().anyMatch(o -> o.name().equals("REQUIRED") && !o.takesArgument()));
        assertEquals(List.of("POSITIVE", "NEGATIVE", "BOUNDARY"), schema.generationCategories());
        assertEquals(1, schema.minRecordCount());
        assertEquals(100, schema.maxRecordCount());
    }

    @Test
    void ageRangeYieldsTheSixBoundaryValuesAndIsNotAnError() {
        CallToolResult result = tools.getBoundaryValues(List.of(
                new RuleSpec("age", "MIN", "18"),
                new RuleSpec("age", "MAX", "65")));

        assertFalse(result.isError(), "success must keep isError=false");
        JsonNode body = body(result);
        assertTrue(body.get("error").isNull());
        assertEquals(6, body.get("boundaries").size());
        Set<BigDecimal> values = body.get("boundaries").valueStream()
                .map(b -> b.get("value").decimalValue()).collect(Collectors.toSet());
        assertEquals(Set.of(new BigDecimal("17"), new BigDecimal("18"), new BigDecimal("19"),
                new BigDecimal("64"), new BigDecimal("65"), new BigDecimal("66")), values);

        JsonNode seventeen = body.get("boundaries").valueStream()
                .filter(b -> b.get("value").decimalValue().compareTo(new BigDecimal("17")) == 0)
                .findFirst().orElseThrow();
        assertEquals("INVALID", seventeen.get("expectedResult").asString());
        assertEquals("R1", seventeen.get("ruleId").asString());
        assertEquals("age", seventeen.get("field").asString());
        assertEquals("VALUE", seventeen.get("kind").asString());
        assertTrue(body.get("unavailable").isEmpty());
    }

    @Test
    void lengthRuleYieldsLengthBoundaries() {
        CallToolResult result = tools.getBoundaryValues(List.of(new RuleSpec("customerName", "MIN_LENGTH", "3")));

        assertFalse(result.isError());
        JsonNode boundaries = body(result).get("boundaries");
        assertEquals(Set.of(new BigDecimal("2"), new BigDecimal("3"), new BigDecimal("4")),
                boundaries.valueStream().map(b -> b.get("value").decimalValue()).collect(Collectors.toSet()));
        assertTrue(boundaries.valueStream().allMatch(b -> b.get("kind").asString().equals("LENGTH")));
    }

    private void assertToolError(CallToolResult result, String code) {
        assertTrue(result.isError(), "invalid arguments must set isError=true");
        JsonNode body = body(result);
        assertEquals(code, body.get("error").asString());
        assertNotNull(body.get("message"));
        assertFalse(body.get("message").asString().isBlank());
        assertTrue(body.has("details"), "structured details must be preserved");
        assertTrue(body.get("boundaries").isNull());
    }

    @Test
    void unknownFieldIsAToolErrorWithStructuredDetails() {
        CallToolResult result = tools.getBoundaryValues(List.of(new RuleSpec("nickname", "MIN", "1")));

        assertToolError(result, "INVALID_RULE");
        assertTrue(body(result).get("message").asString().contains("Supported fields"));
    }

    @Test
    void unsupportedOperatorForFieldIsAToolError() {
        assertToolError(tools.getBoundaryValues(List.of(new RuleSpec("age", "EMAIL_FORMAT", null))), "INVALID_RULE");
    }

    @Test
    void contradictoryRulesAreAToolError() {
        assertToolError(tools.getBoundaryValues(List.of(
                new RuleSpec("age", "MIN", "70"),
                new RuleSpec("age", "MAX", "65"))), "CONTRADICTORY_RULES");
    }

    @Test
    void emptyOrMissingRuleListIsAToolError() {
        assertToolError(tools.getBoundaryValues(List.of()), "MISSING_PARAMETER");
        assertToolError(tools.getBoundaryValues(null), "MISSING_PARAMETER");
    }
}
