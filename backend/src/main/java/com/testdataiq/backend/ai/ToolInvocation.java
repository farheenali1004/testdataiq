package com.testdataiq.backend.ai;

/** One MCP tool call made during an analysis. {@code detail} is set for errors. */
public record ToolInvocation(String tool, String outcome, String detail) {

    public static final String SUCCESS = "SUCCESS";
    public static final String ERROR = "ERROR";
}
