package com.testdataiq.backend.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.diagnostics.FailureAnalysis;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.env.MockEnvironment;

class AiConfigurationTest {

    private static MockEnvironment env(String key, String model, String temperature, String maxTokens) {
        MockEnvironment env = new MockEnvironment();
        if (key != null) env.setProperty(AiSettings.KEY_PROPERTY, key);
        if (model != null) env.setProperty(AiSettings.MODEL_PROPERTY, model);
        if (temperature != null) env.setProperty(AiSettings.TEMPERATURE_PROPERTY, temperature);
        if (maxTokens != null) env.setProperty(AiSettings.MAX_TOKENS_PROPERTY, maxTokens);
        return env;
    }

    @Test
    void completeSettingsHaveNoProblems() {
        assertTrue(AiSettings.from(env("k", "openai/gpt-4o-mini", "0.2", "1500")).problems().isEmpty());
        assertTrue(AiSettings.from(env("k", "m", null, null)).problems().isEmpty(), "optional values may be absent");
    }

    @Test
    void missingOrBlankKeyAndModelAreReportedByEnvironmentVariableName() {
        List<String> problems = AiSettings.from(env("  ", "", null, null)).problems();

        assertEquals(2, problems.size(), problems.toString());
        assertTrue(problems.get(0).contains("OPENROUTER_API_KEY"));
        assertTrue(problems.get(1).contains("CHAT_MODEL"));
    }

    @Test
    void invalidTemperatureAndMaxTokensAreReported() {
        for (String bad : List.of("hot", "-0.1", "2.5", "NaN")) {
            List<String> problems = AiSettings.from(env("k", "m", bad, null)).problems();
            assertEquals(1, problems.size(), bad);
            assertTrue(problems.get(0).contains("CHAT_TEMPERATURE"), bad);
        }
        for (String bad : List.of("many", "0", "-5", "1.5")) {
            List<String> problems = AiSettings.from(env("k", "m", null, bad)).problems();
            assertEquals(1, problems.size(), bad);
            assertTrue(problems.get(0).contains("CHAT_MAX_TOKENS"), bad);
        }
    }

    @Test
    void theApiKeyNeverAppearsInToStringOrInProblems() {
        String secret = "sk-or-v1-this-is-a-fake-secret-value";
        AiSettings settings = new AiSettings(secret, "m", "oops", "oops");

        assertFalse(settings.toString().contains(secret), settings.toString());
        assertTrue(settings.toString().contains("<hidden>"));
        assertFalse(String.join(" ", settings.problems()).contains(secret));
        assertTrue(new AiSettings(null, "m", null, null).toString().contains("<missing>"));
    }

    @Test
    void postProcessorFailsFastWithoutLeakingTheKey() {
        var processor = new AiConfigurationEnvironmentPostProcessor();

        AiConfigurationException e = assertThrows(AiConfigurationException.class,
                () -> processor.postProcessEnvironment(env("", "m", null, null), new SpringApplication()));

        assertTrue(e.getMessage().contains("OPENROUTER_API_KEY"));
        processor.postProcessEnvironment(env("k", "m", null, null), new SpringApplication());
    }

    @Test
    void applicationsWithoutOpenAiSettingsAreNotChecked() {
        // mcp-server consumes this jar as a library and has no chat model: the startup check must not apply.
        new AiConfigurationEnvironmentPostProcessor()
                .postProcessEnvironment(new MockEnvironment(), new SpringApplication());
    }

    @Test
    void theBackendAlwaysMapsTheKeyPropertySoTheStartupCheckAppliesToIt() throws Exception {
        String properties = new String(new org.springframework.core.io.ClassPathResource("application.properties")
                .getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(properties.contains(AiSettings.KEY_PROPERTY + "=${OPENROUTER_API_KEY:}"), properties);
        assertTrue(properties.contains(AiSettings.MODEL_PROPERTY + "=${CHAT_MODEL:}"), properties);
    }

    @Test
    void failureAnalyzerProducesAReadableReportWithAnAction() {
        AiConfigurationException cause = new AiConfigurationException(
                AiSettings.from(env(null, null, null, null)).problems());

        FailureAnalysis analysis = new AiConfigurationFailureAnalyzer().analyze(cause);

        assertTrue(analysis.getDescription().contains("OPENROUTER_API_KEY"));
        assertTrue(analysis.getDescription().contains("CHAT_MODEL"));
        assertTrue(analysis.getAction().contains(".env.example"));
    }

    @Configuration
    static class EmptyApplication {
    }

    @Test
    void applicationStartupFailsWhenTheKeyIsMissing() {
        SpringApplication application = new SpringApplication(EmptyApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);

        // Command-line arguments outrank application.properties and the real environment, so these
        // tests behave the same whether or not OPENROUTER_API_KEY is exported on this machine.
        AiConfigurationException e = assertThrows(AiConfigurationException.class,
                () -> application.run("--spring.ai.openai.api-key=", "--spring.ai.openai.chat.options.model=m"));

        assertEquals(1, e.problems().size());
        assertTrue(e.problems().get(0).contains("OPENROUTER_API_KEY"));
    }

    @Test
    void applicationStartupFailsWhenTheModelIsMissing() {
        SpringApplication application = new SpringApplication(EmptyApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);

        AiConfigurationException e = assertThrows(AiConfigurationException.class,
                () -> application.run("--spring.ai.openai.api-key=not-a-real-key", "--spring.ai.openai.chat.options.model="));

        assertEquals(1, e.problems().size());
        assertTrue(e.problems().get(0).contains("CHAT_MODEL"));
    }

    @Test
    void applicationStartsWhenKeyAndModelArePresent() {
        SpringApplication application = new SpringApplication(EmptyApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);

        try (var context = application.run("--spring.ai.openai.api-key=not-a-real-key",
                "--spring.ai.openai.chat.options.model=m")) {
            assertTrue(context.isActive());
        }
    }
}
