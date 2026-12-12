package com.testdataiq.backend.generation.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Uses the real Spring Boot JSON configuration, which rejects fractional numbers for integer fields.
 * The standalone MockMvc tests cannot check this, because they use Jackson's defaults.
 */
@SpringBootTest(properties = {
        "spring.ai.openai.api-key=test-placeholder-not-a-secret",
        "spring.ai.openai.chat.options.model=test-model-not-called" })
@AutoConfigureMockMvc
class DataGenerationStrictNumbersTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void fractionalRecordCountIsRejectedNotTruncated() throws Exception {
        mvc.perform(post("/api/generate").contentType(MediaType.APPLICATION_JSON).content(
                        "{\"rules\":[{\"field\":\"email\",\"operator\":\"UNIQUE\"}],\"recordCount\":5.5,"
                                + "\"categories\":[\"POSITIVE\"],\"seed\":1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("MALFORMED_REQUEST"));
    }

    @Test
    void fractionalSeedIsRejected() throws Exception {
        mvc.perform(post("/api/generate").contentType(MediaType.APPLICATION_JSON).content(
                        "{\"rules\":[{\"field\":\"email\",\"operator\":\"UNIQUE\"}],\"recordCount\":2,"
                                + "\"categories\":[\"POSITIVE\"],\"seed\":1.5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("MALFORMED_REQUEST"));
    }
}
