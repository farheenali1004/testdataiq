package com.testdataiq.backend.ai;

import java.util.List;
import org.springframework.ai.tool.ToolCallback;

/**
 * The single point where the chat model is called. Implementations translate provider failures into
 * {@link AnalysisException}. Unit tests replace this with a fake so that no live API is needed.
 */
public interface LlmGateway {

    /** Sends the prompts with the given tools available to the model and returns its text reply. */
    String complete(String systemPrompt, String userPrompt, List<ToolCallback> tools);
}
