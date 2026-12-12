package com.testdataiq.backend.ai;

import java.util.List;

/** Startup failure for missing or invalid AI settings. The message never contains the API key. */
public class AiConfigurationException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final transient List<String> problems;

    public AiConfigurationException(List<String> problems) {
        super("AI configuration is incomplete: " + String.join(" ", problems));
        this.problems = List.copyOf(problems);
    }

    public List<String> problems() {
        return problems;
    }
}
