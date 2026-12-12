package com.testdataiq.backend.ai;

import io.modelcontextprotocol.client.McpSyncClient;
import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * Exposes the tools of the real MCP server (port 8086) through the Spring AI MCP client. The clients
 * are configured not to connect at startup, so they are initialized here, on demand. If the server is
 * down or lacks a required tool, analysis fails with MCP_UNAVAILABLE instead of running without MCP.
 */
@Component
class McpClientToolSource implements McpToolSource {

    private final ObjectProvider<List<McpSyncClient>> clients;

    McpClientToolSource(ObjectProvider<List<McpSyncClient>> clients) {
        this.clients = clients;
    }

    @Override
    public List<ToolCallback> acquire() {
        List<McpSyncClient> available = clients.getIfAvailable(List::of);
        if (available.isEmpty()) {
            throw new AnalysisException(AnalysisErrorCode.MCP_UNAVAILABLE,
                    "No MCP client is configured. Check spring.ai.mcp.client settings.");
        }
        List<ToolCallback> callbacks = new ArrayList<>();
        try {
            for (McpSyncClient client : available) {
                client.initialize();
            }
            callbacks.addAll(List.of(new SyncMcpToolCallbackProvider(available).getToolCallbacks()));
        } catch (RuntimeException e) {
            throw new AnalysisException(AnalysisErrorCode.MCP_UNAVAILABLE,
                    "The MCP server could not be reached. Start mcp-server (port 8086) and try again.",
                    List.of(describe(e)));
        }
        return RequiredTools.verify(callbacks);
    }

    private static String describe(Throwable e) {
        Throwable root = e;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        return root.getClass().getSimpleName() + (root.getMessage() == null ? "" : ": " + root.getMessage());
    }
}
