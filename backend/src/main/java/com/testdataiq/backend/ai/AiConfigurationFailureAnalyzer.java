package com.testdataiq.backend.ai;

import org.springframework.boot.diagnostics.AbstractFailureAnalyzer;
import org.springframework.boot.diagnostics.FailureAnalysis;

/** Turns {@link AiConfigurationException} into a readable "APPLICATION FAILED TO START" report. */
public class AiConfigurationFailureAnalyzer extends AbstractFailureAnalyzer<AiConfigurationException> {

    @Override
    protected FailureAnalysis analyze(Throwable rootFailure, AiConfigurationException cause) {
        String description = "The AI requirement analysis settings are missing or invalid:\n\n  - "
                + String.join("\n  - ", cause.problems());
        String action = "Set the environment variables OPENROUTER_API_KEY and CHAT_MODEL "
                + "(optionally CHAT_TEMPERATURE and CHAT_MAX_TOKENS) and start the backend again. "
                + "See .env.example. Do not put the key in application.properties.";
        return new FailureAnalysis(description, action, cause);
    }
}
