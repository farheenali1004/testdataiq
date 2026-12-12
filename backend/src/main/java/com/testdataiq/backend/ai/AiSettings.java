package com.testdataiq.backend.ai;

import java.util.ArrayList;
import java.util.List;
import org.springframework.core.env.PropertyResolver;

/**
 * Chat model settings read from the environment (OPENROUTER_API_KEY, CHAT_MODEL, CHAT_TEMPERATURE,
 * CHAT_MAX_TOKENS, mapped in application.properties). Values stay as text so that problems can be
 * reported precisely. The API key is never included in {@link #toString()} or in problem messages.
 */
public record AiSettings(String apiKey, String model, String temperature, String maxTokens) {

    static final String KEY_PROPERTY = "spring.ai.openai.api-key";
    static final String MODEL_PROPERTY = "spring.ai.openai.chat.options.model";
    static final String TEMPERATURE_PROPERTY = "spring.ai.openai.chat.options.temperature";
    static final String MAX_TOKENS_PROPERTY = "spring.ai.openai.chat.options.max-tokens";

    public static AiSettings from(PropertyResolver environment) {
        return new AiSettings(
                environment.getProperty(KEY_PROPERTY),
                environment.getProperty(MODEL_PROPERTY),
                environment.getProperty(TEMPERATURE_PROPERTY),
                environment.getProperty(MAX_TOKENS_PROPERTY));
    }

    /** Human-readable configuration problems; empty when the settings are usable. */
    public List<String> problems() {
        List<String> problems = new ArrayList<>();
        if (isBlank(apiKey)) {
            problems.add("OPENROUTER_API_KEY is not set. Export it in the environment "
                    + "(see .env.example). It is never read from files in the repository.");
        }
        if (isBlank(model)) {
            problems.add("CHAT_MODEL is not set. Choose an OpenRouter model that supports tool calling "
                    + "(for example anthropic/claude-haiku-4.5).");
        }
        if (!isBlank(temperature)) {
            try {
                double value = Double.parseDouble(temperature.trim());
                if (Double.isNaN(value) || value < 0 || value > 2) {
                    problems.add("CHAT_TEMPERATURE must be between 0 and 2 (got '" + temperature + "').");
                }
            } catch (NumberFormatException e) {
                problems.add("CHAT_TEMPERATURE must be a number (got '" + temperature + "').");
            }
        }
        if (!isBlank(maxTokens)) {
            try {
                if (Integer.parseInt(maxTokens.trim()) < 1) {
                    problems.add("CHAT_MAX_TOKENS must be a positive whole number (got '" + maxTokens + "').");
                }
            } catch (NumberFormatException e) {
                problems.add("CHAT_MAX_TOKENS must be a positive whole number (got '" + maxTokens + "').");
            }
        }
        return problems;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    @Override
    public String toString() {
        return "AiSettings[apiKey=" + (isBlank(apiKey) ? "<missing>" : "<hidden>")
                + ", model=" + model + ", temperature=" + temperature + ", maxTokens=" + maxTokens + "]";
    }
}
