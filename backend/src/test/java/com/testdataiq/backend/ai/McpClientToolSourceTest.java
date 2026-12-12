package com.testdataiq.backend.ai;

import static com.testdataiq.backend.ai.AnalysisFixtures.BOUNDARY_TOOL;
import static com.testdataiq.backend.ai.AnalysisFixtures.SCHEMA_TOOL;
import static com.testdataiq.backend.ai.AnalysisFixtures.okTool;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.modelcontextprotocol.client.McpSyncClient;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;

class McpClientToolSourceTest {

    @SuppressWarnings("unchecked")
    private static McpClientToolSource sourceWith(List<McpSyncClient> clients) {
        ObjectProvider<List<McpSyncClient>> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable(org.mockito.ArgumentMatchers.any())).thenReturn(clients);
        return new McpClientToolSource(provider);
    }

    @Test
    void noConfiguredClientIsMcpUnavailable() {
        AnalysisException e = assertThrows(AnalysisException.class, () -> sourceWith(List.of()).acquire());
        assertEquals(AnalysisErrorCode.MCP_UNAVAILABLE, e.code());
    }

    @Test
    void unreachableServerIsMcpUnavailableWithTheRootCause() {
        McpSyncClient client = mock(McpSyncClient.class);
        when(client.initialize()).thenThrow(new RuntimeException("wrapper", new java.net.ConnectException("Connection refused")));

        AnalysisException e = assertThrows(AnalysisException.class, () -> sourceWith(List.of(client)).acquire());

        assertEquals(AnalysisErrorCode.MCP_UNAVAILABLE, e.code());
        assertTrue(e.getMessage().contains("mcp-server"), e.getMessage());
        assertTrue(e.details().get(0).contains("Connection refused"), e.details().toString());
    }

    @Test
    void serverMissingARequiredToolIsRejected() {
        AnalysisException e = assertThrows(AnalysisException.class,
                () -> RequiredTools.verify(List.<ToolCallback>of(okTool(SCHEMA_TOOL))));

        assertEquals(AnalysisErrorCode.MCP_UNAVAILABLE, e.code());
        assertTrue(e.getMessage().contains("get_boundary_values"));
    }

    @Test
    void toolNamesMatchWithOrWithoutAConnectionPrefix() {
        assertTrue(RequiredTools.matches("get_supported_schema", RequiredTools.SCHEMA));
        assertTrue(RequiredTools.matches("testdataiq_get_supported_schema", RequiredTools.SCHEMA));
        assertTrue(!RequiredTools.matches("get_supported_schema_v2", RequiredTools.SCHEMA));
        assertTrue(!RequiredTools.matches(null, RequiredTools.SCHEMA));
        assertDoesNotThrow(() -> RequiredTools.verify(List.<ToolCallback>of(okTool(SCHEMA_TOOL), okTool(BOUNDARY_TOOL))));
    }
}
