package com.testdataiq.backend.ai;

import java.util.List;
import org.springframework.ai.tool.ToolCallback;

/** Names of the MCP tools that requirement analysis depends on, and matching rules for them. */
final class RequiredTools {

    static final String SCHEMA = "get_supported_schema";
    static final String BOUNDARY = "get_boundary_values";

    private RequiredTools() {
    }

    /** The client may prefix tool names (for example with the connection name), so match on the suffix. */
    static boolean matches(String toolName, String logicalName) {
        return toolName != null && (toolName.equals(logicalName) || toolName.endsWith("_" + logicalName));
    }

    static List<ToolCallback> verify(List<ToolCallback> callbacks) {
        for (String required : List.of(SCHEMA, BOUNDARY)) {
            boolean present = callbacks.stream().anyMatch(c -> matches(c.getToolDefinition().name(), required));
            if (!present) {
                throw new AnalysisException(AnalysisErrorCode.MCP_UNAVAILABLE,
                        "The MCP server is reachable but does not offer the required tool '" + required + "'.",
                        callbacks.stream().map(c -> c.getToolDefinition().name()).toList());
            }
        }
        return List.copyOf(callbacks);
    }
}
