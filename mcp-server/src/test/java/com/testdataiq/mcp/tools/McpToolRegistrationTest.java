package com.testdataiq.mcp.tools;

import static org.junit.jupiter.api.Assertions.assertTrue;

import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;

/** Checks that both tools are registered with the MCP server, with schemas an MCP client can read. */
@SpringBootTest
class McpToolRegistrationTest {

    @Autowired
    @Qualifier("toolSpecs")
    private List<SyncToolSpecification> specifications;

    @Test
    void bothToolsAreRegisteredWithInputSchemas() {
        Set<String> names = specifications.stream().map(s -> s.tool().name()).collect(Collectors.toSet());

        assertTrue(names.contains(TestDataIqTools.SCHEMA_TOOL), names.toString());
        assertTrue(names.contains(TestDataIqTools.BOUNDARY_TOOL), names.toString());
        var boundary = specifications.stream()
                .filter(s -> s.tool().name().equals(TestDataIqTools.BOUNDARY_TOOL))
                .findFirst().orElseThrow();
        assertTrue(boundary.tool().inputSchema().toString().contains("rules"), boundary.tool().inputSchema().toString());
    }
}
