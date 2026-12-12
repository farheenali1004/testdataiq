package com.testdataiq.backend.ai;

import java.util.List;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;

/**
 * Wraps a real tool callback and records every call and its outcome. The call itself is delegated
 * unchanged, so the record is evidence of an actual invocation, not a simulation.
 */
final class RecordingToolCallback implements ToolCallback {

    private static final int MAX_DETAIL = 300;

    private final ToolCallback delegate;
    private final List<ToolInvocation> sink;

    RecordingToolCallback(ToolCallback delegate, List<ToolInvocation> sink) {
        this.delegate = delegate;
        this.sink = sink;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return delegate.getToolDefinition();
    }

    @Override
    public ToolMetadata getToolMetadata() {
        return delegate.getToolMetadata();
    }

    @Override
    public String call(String toolInput) {
        return record(() -> delegate.call(toolInput));
    }

    @Override
    public String call(String toolInput, ToolContext toolContext) {
        return record(() -> delegate.call(toolInput, toolContext));
    }

    private String record(java.util.function.Supplier<String> call) {
        String name = delegate.getToolDefinition().name();
        try {
            String result = call.get();
            sink.add(new ToolInvocation(name, ToolInvocation.SUCCESS, null));
            return result;
        } catch (RuntimeException e) {
            String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            if (message.length() > MAX_DETAIL) {
                message = message.substring(0, MAX_DETAIL) + "...";
            }
            sink.add(new ToolInvocation(name, ToolInvocation.ERROR, message));
            throw e;
        }
    }
}
