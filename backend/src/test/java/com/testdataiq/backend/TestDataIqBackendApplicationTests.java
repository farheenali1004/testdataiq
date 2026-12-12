package com.testdataiq.backend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

// Spring AI's OpenAI starter refuses to start without a credential. Tests use a dummy,
// non-secret placeholder so the context can load without a real OpenRouter key.
@SpringBootTest(properties = {
        "spring.ai.openai.api-key=test-placeholder-not-a-secret",
        "spring.ai.openai.chat.options.model=test-model-not-called" })
class TestDataIqBackendApplicationTests {

	@Test
	void contextLoads() {
	}

}
