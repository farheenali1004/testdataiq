package com.testdataiq.backend.mcp;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.ListToolsResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Connects the backend's MCP client to the running MCP server and checks tool discovery and invocation.
 * Runs only when the MCP server is listening on localhost:8086; otherwise it is skipped, not failed.
 */
@SpringBootTest(properties = {
        "spring.ai.openai.api-key=test-placeholder-not-a-secret",
        "spring.ai.openai.chat.options.model=test-model-not-called" })
class McpServerConnectionTest {

    @Autowired
    private List<McpSyncClient> clients;

    @Test
    void discoversBothToolsAndInvokesBoundaryValues() throws Exception {
        assumeTrue(serverListening(8086), "MCP server not running on localhost:8086; start mcp-server to run this test");
        assertFalse(clients.isEmpty(), "no MCP client bean was created");

        McpSyncClient client = clients.get(0);
        client.initialize();

        ListToolsResult listed = client.listTools();
        Set<String> names = listed.tools().stream().map(t -> t.name()).collect(Collectors.toSet());
        assertTrue(names.containsAll(Set.of("get_supported_schema", "get_boundary_values")), names.toString());

        CallToolResult result = client.callTool(new CallToolRequest("get_boundary_values",
                Map.of("rules", List.of(
                        Map.of("field", "age", "operator", "MIN", "argument", "18"),
                        Map.of("field", "age", "operator", "MAX", "argument", "65")))));
        assertFalse(Boolean.TRUE.equals(result.isError()), "tool returned an error");
        String text = result.content().stream()
                .filter(c -> c instanceof TextContent)
                .map(c -> ((TextContent) c).text())
                .collect(Collectors.joining());
        assertTrue(text.contains("\"value\":17") && text.contains("\"value\":66"), text);

        // Invalid arguments are reported with the MCP error status and a structured body.
        CallToolResult error = client.callTool(new CallToolRequest("get_boundary_values",
                Map.of("rules", List.of(Map.of("field", "nickname", "operator", "MIN", "argument", "1")))));
        assertTrue(Boolean.TRUE.equals(error.isError()), "invalid arguments must set isError=true");
        String errorText = error.content().stream()
                .filter(c -> c instanceof TextContent)
                .map(c -> ((TextContent) c).text())
                .collect(Collectors.joining());
        assertTrue(errorText.contains("\"error\":\"INVALID_RULE\"") && errorText.contains("Supported fields"), errorText);
    }

    private static boolean serverListening(int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("localhost", port), 500);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
