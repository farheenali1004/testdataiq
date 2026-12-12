package com.testdataiq.backend.ai;

import java.util.List;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.ConfigurableEnvironment;

/** Fails fast at startup, with a clear message, when the AI settings are missing or invalid. */
public class AiConfigurationEnvironmentPostProcessor implements EnvironmentPostProcessor {

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        // This jar is also consumed as a library by mcp-server, which has no chat model. Only applications
        // that map the OpenAI client settings (the backend does, in application.properties) are checked.
        if (!environment.containsProperty(AiSettings.KEY_PROPERTY)) {
            return;
        }
        List<String> problems = AiSettings.from(environment).problems();
        if (!problems.isEmpty()) {
            throw new AiConfigurationException(problems);
        }
    }
}
