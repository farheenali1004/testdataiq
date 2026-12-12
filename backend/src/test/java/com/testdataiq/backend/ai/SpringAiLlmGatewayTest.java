package com.testdataiq.backend.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.openai.errors.OpenAIIoException;
import com.openai.errors.OpenAIServiceException;
import org.junit.jupiter.api.Test;

/** How provider failures are translated into structured analysis errors. No network is used. */
class SpringAiLlmGatewayTest {

    private static AnalysisException classifyStatus(int status, String message) {
        OpenAIServiceException failure = mock(OpenAIServiceException.class);
        when(failure.statusCode()).thenReturn(status);
        when(failure.getMessage()).thenReturn(message);
        return SpringAiLlmGateway.classify(new RuntimeException("chat call failed", failure));
    }

    @Test
    void unauthorizedMapsToAuthFailureWithoutEchoingProviderText() {
        for (int status : new int[] {401, 403}) {
            AnalysisException e = classifyStatus(status, "Invalid key sk-or-v1-abcdef123456");
            assertEquals(AnalysisErrorCode.OPENROUTER_AUTH_FAILED, e.code());
            assertTrue(e.getMessage().contains("OPENROUTER_API_KEY"));
            assertFalse(e.getMessage().contains("abcdef123456"));
        }
    }

    @Test
    void rateLimitMapsToRateLimited() {
        assertEquals(AnalysisErrorCode.OPENROUTER_RATE_LIMITED, classifyStatus(429, "slow down").code());
    }

    @Test
    void modelWithoutToolSupportIsAClearError() {
        AnalysisException e = classifyStatus(404, "No endpoints found that support tool use. Try disabling \"tools\".");

        assertEquals(AnalysisErrorCode.TOOL_CALLING_UNSUPPORTED, e.code());
        assertTrue(e.getMessage().contains("CHAT_MODEL"));
        assertTrue(e.getMessage().contains("tool calling"));
    }

    @Test
    void unknownModelIsNotConfusedWithMissingToolSupport() {
        AnalysisException e = classifyStatus(404, "model not found");
        assertEquals(AnalysisErrorCode.OPENROUTER_MODEL_UNAVAILABLE, e.code());
        assertTrue(e.getMessage().contains("CHAT_MODEL"));
    }

    @Test
    void guardrailBlockIsReportedAsAnAccountPolicyNotAsMissingToolSupport() {
        // Real OpenRouter text seen in live verification: the account's guardrail blocked the model.
        AnalysisException e = classifyStatus(404, "404: 0 endpoints out of 1 requested are available matching your "
                + "guardrail restrictions and data policy. Model blocked by guardrail: 1 endpoint excluded; "
                + "set by your organization");

        assertEquals(AnalysisErrorCode.OPENROUTER_MODEL_UNAVAILABLE, e.code());
        assertTrue(e.getMessage().contains("guardrail"), e.getMessage());
    }

    @Test
    void aBareMentionOfToolsDoesNotMeanToolCallingIsUnsupported() {
        AnalysisException e = classifyStatus(400, "tools[0].function.parameters: invalid JSON schema");
        assertEquals(AnalysisErrorCode.OPENROUTER_FAILURE, e.code());
    }

    @Test
    void otherStatusesAreGenericFailuresWithTheStatus() {
        AnalysisException e = classifyStatus(500, "upstream exploded");
        assertEquals(AnalysisErrorCode.OPENROUTER_FAILURE, e.code());
        assertTrue(e.getMessage().contains("500"));
    }

    @Test
    void connectionProblemsMapToUnreachable() {
        OpenAIIoException io = mock(OpenAIIoException.class);
        assertEquals(AnalysisErrorCode.OPENROUTER_UNREACHABLE,
                SpringAiLlmGateway.classify(new IllegalStateException("wrapper", io)).code());
    }

    @Test
    void unknownFailuresAreGenericAndSanitized() {
        AnalysisException e = SpringAiLlmGateway.classify(
                new IllegalArgumentException("boom with Bearer abc.def.ghi and sk-or-v1-0123456789abcdef"));

        assertEquals(AnalysisErrorCode.OPENROUTER_FAILURE, e.code());
        assertFalse(e.getMessage().contains("abc.def.ghi"), e.getMessage());
        assertFalse(e.getMessage().contains("0123456789abcdef"), e.getMessage());
        assertTrue(e.getMessage().contains("<redacted>"));
    }

    @Test
    void longMessagesAreTruncated() {
        assertTrue(SpringAiLlmGateway.sanitize("x".repeat(5_000)).length() < 500);
        assertEquals("(no message)", SpringAiLlmGateway.sanitize(null));
    }
}
