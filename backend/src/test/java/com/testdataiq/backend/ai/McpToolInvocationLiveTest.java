package com.testdataiq.backend.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Calls the real MCP server through the Spring AI MCP client and tool callbacks, with no LLM involved.
 * Proves the tools the model will receive are real and that invocations are recorded. Skipped (not
 * failed) when nothing listens on localhost:8086.
 */
@SpringBootTest(properties = {
        "spring.ai.openai.api-key=test-placeholder-not-a-secret",
        "spring.ai.openai.chat.options.model=test-model-not-called" })
class McpToolInvocationLiveTest {

    @Autowired
    private McpToolSource source;

    private static boolean serverListening() {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("localhost", 8086), 500);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static ToolCallback tool(List<ToolCallback> tools, String logicalName) {
        return tools.stream().filter(t -> RequiredTools.matches(t.getToolDefinition().name(), logicalName))
                .findFirst().orElseThrow();
    }

    @Test
    void realMcpToolsAreDiscoveredInvokedAndRecorded() {
        assumeTrue(serverListening(), "MCP server not running on localhost:8086; start mcp-server to run this test");

        List<ToolCallback> acquired = source.acquire();
        List<ToolInvocation> log = Collections.synchronizedList(new ArrayList<>());
        List<ToolCallback> tools = acquired.stream().<ToolCallback>map(t -> new RecordingToolCallback(t, log)).toList();

        String schema = tool(tools, RequiredTools.SCHEMA).call("{}");
        assertTrue(schema.contains("customerName") && schema.contains("EMAIL_FORMAT"), schema);

        String boundary = tool(tools, RequiredTools.BOUNDARY).call(
                "{\"rules\":[{\"field\":\"age\",\"operator\":\"MIN\",\"argument\":\"18\"},"
                        + "{\"field\":\"age\",\"operator\":\"MAX\",\"argument\":\"65\"}]}");
        assertTrue(boundary.contains("\\\"value\\\":17") || boundary.contains("\"value\":17"), boundary);
        assertTrue(boundary.contains("66"), boundary);

        // MCP error status (isError=true from Milestone 4) surfaces as a tool failure and is recorded.
        assertThrows(RuntimeException.class, () -> tool(tools, RequiredTools.BOUNDARY).call(
                "{\"rules\":[{\"field\":\"nickname\",\"operator\":\"MIN\",\"argument\":\"1\"}]}"));

        assertEquals(3, log.size(), log.toString());
        assertEquals(ToolInvocation.SUCCESS, log.get(0).outcome());
        assertEquals(ToolInvocation.SUCCESS, log.get(1).outcome());
        assertEquals(ToolInvocation.ERROR, log.get(2).outcome());
        assertTrue(RequiredTools.matches(log.get(0).tool(), RequiredTools.SCHEMA), log.get(0).tool());
        assertTrue(log.get(2).detail().contains("nickname"), log.get(2).detail());
    }
}
