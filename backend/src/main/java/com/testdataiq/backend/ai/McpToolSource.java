package com.testdataiq.backend.ai;

import java.util.List;
import org.springframework.ai.tool.ToolCallback;

/** Supplies the MCP tools the LLM may call. Throws {@link AnalysisException} (MCP_UNAVAILABLE) on failure. */
public interface McpToolSource {

    List<ToolCallback> acquire();
}
