package com.testdataiq.backend.ai;

import com.openai.errors.OpenAIIoException;
import com.openai.errors.OpenAIServiceException;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Component;

/** Calls the configured OpenRouter model through Spring AI's ChatClient, with MCP tool calling enabled. */
@Component
class SpringAiLlmGateway implements LlmGateway {

    private static final Pattern SECRET_LIKE = Pattern.compile(
            "(sk-[A-Za-z0-9_-]{8,}|Bearer\\s+\\S+)", Pattern.CASE_INSENSITIVE);
    private static final int MAX_MESSAGE = 400;

    private final ChatClient chatClient;

    SpringAiLlmGateway(ChatClient.Builder builder) {
        this.chatClient = builder.build();
    }

    @Override
    public String complete(String systemPrompt, String userPrompt, List<ToolCallback> tools) {
        try {
            return chatClient.prompt()
                    .system(systemPrompt)
                    .user(userPrompt)
                    .toolCallbacks(tools)
                    .call()
                    .content();
        } catch (AnalysisException e) {
            throw e;
        } catch (RuntimeException e) {
            throw classify(e);
        }
    }

    static AnalysisException classify(RuntimeException failure) {
        for (Throwable t = failure; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (t instanceof OpenAIServiceException service) {
                return fromStatus(service);
            }
            if (t instanceof OpenAIIoException) {
                return new AnalysisException(AnalysisErrorCode.OPENROUTER_UNREACHABLE,
                        "OpenRouter could not be reached. Check the network connection and try again.");
            }
        }
        return new AnalysisException(AnalysisErrorCode.OPENROUTER_FAILURE,
                "The chat model call failed: " + failure.getClass().getSimpleName() + ": "
                        + sanitize(failure.getMessage()));
    }

    private static AnalysisException fromStatus(OpenAIServiceException e) {
        int status = e.statusCode();
        String text = ((e.getMessage() == null ? "" : e.getMessage()) + " " + e.body()).toLowerCase(Locale.ROOT);
        if (status == 401 || status == 403) {
            return new AnalysisException(AnalysisErrorCode.OPENROUTER_AUTH_FAILED,
                    "OpenRouter rejected the credentials (HTTP " + status + "). Check OPENROUTER_API_KEY.");
        }
        if (status == 429) {
            return new AnalysisException(AnalysisErrorCode.OPENROUTER_RATE_LIMITED,
                    "OpenRouter rate limit reached (HTTP 429). Wait and try again.");
        }
        // A guardrail or data-policy block is an account setting, not a model capability: check it first.
        if (text.contains("guardrail") || text.contains("data policy")) {
            return new AnalysisException(AnalysisErrorCode.OPENROUTER_MODEL_UNAVAILABLE,
                    "OpenRouter blocked CHAT_MODEL for this account (guardrail or data policy). Choose another "
                            + "model, or change the guardrail in the OpenRouter workspace settings.",
                    List.of("HTTP " + status + ": " + sanitize(e.getMessage())));
        }
        if ((status == 404 || status == 400) && mentionsMissingToolSupport(text)) {
            return new AnalysisException(AnalysisErrorCode.TOOL_CALLING_UNSUPPORTED,
                    "The configured CHAT_MODEL does not support tool calling, which MCP requires. "
                            + "Choose an OpenRouter model that lists 'tools' in its supported parameters.",
                    List.of("HTTP " + status + ": " + sanitize(e.getMessage())));
        }
        if (status == 404) {
            return new AnalysisException(AnalysisErrorCode.OPENROUTER_MODEL_UNAVAILABLE,
                    "OpenRouter reported that the model or endpoint is not available (HTTP 404). Check CHAT_MODEL.",
                    List.of(sanitize(e.getMessage())));
        }
        return new AnalysisException(AnalysisErrorCode.OPENROUTER_FAILURE,
                "OpenRouter returned HTTP " + status + ": " + sanitize(e.getMessage()));
    }

    /** Explicit wording only: a bare mention of "tool" is not evidence that the model lacks tool support. */
    private static boolean mentionsMissingToolSupport(String text) {
        return text.contains("support tool") || text.contains("tool use") || text.contains("tool calling")
                || text.contains("tool_choice") || text.contains("function calling")
                || text.contains("does not support tools");
    }

    static String sanitize(String message) {
        if (message == null) {
            return "(no message)";
        }
        String cleaned = SECRET_LIKE.matcher(message).replaceAll("<redacted>").replaceAll("\\s+", " ").trim();
        return cleaned.length() > MAX_MESSAGE ? cleaned.substring(0, MAX_MESSAGE) + "..." : cleaned;
    }
}
