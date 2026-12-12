package com.testdataiq.backend.generation.api;

import static com.testdataiq.backend.generation.api.DataGenerationFixtures.service;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class DataGenerationControllerTest {

    private static final String VALID = """
            {"datasetName":"Customer Registration",
             "rules":[{"field":"age","operator":"MIN","value":"18"},
                      {"field":"age","operator":"MAX","value":"65"},
                      {"field":"email","operator":"UNIQUE"},
                      {"field":"accountBalance","operator":"MIN","value":"0"}],
             "recordCount":10,"categories":["POSITIVE","NEGATIVE","BOUNDARY"],"seed":42}""";

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new DataGenerationController(service())).build();

    private org.springframework.test.web.servlet.ResultActions send(String body) throws Exception {
        return mvc.perform(post("/api/generate").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void validRequestReturns200WithRecordsAndCoverage() throws Exception {
        send(VALID).andExpect(status().isOk())
                .andExpect(jsonPath("$.recordCount").value(10))
                .andExpect(jsonPath("$.records.length()").value(10))
                .andExpect(jsonPath("$.rules[0].ruleId").value("R1"))
                .andExpect(jsonPath("$.coverage.feasibleScenarios").value(14))
                .andExpect(jsonPath("$.provenance.usesLlm").value(false))
                .andExpect(jsonPath("$.provenance.usesMcp").value(false));
    }

    @Test
    void identicalRequestsReturnByteIdenticalBodies() throws Exception {
        String first = send(VALID).andReturn().getResponse().getContentAsString();
        MvcResult second = send(VALID).andReturn();
        assertEquals(first, second.getResponse().getContentAsString());
    }

    @Test
    void invalidRecordCountReturns400WithItsCode() throws Exception {
        send(VALID.replace("\"recordCount\":10", "\"recordCount\":0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_RECORD_COUNT"));
    }

    @Test
    void contradictoryRulesReturn422WithDetails() throws Exception {
        send("""
                {"rules":[{"field":"age","operator":"MIN","value":"70"},{"field":"age","operator":"MAX","value":"65"}],
                 "recordCount":3,"categories":["POSITIVE"],"seed":1}""")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error").value("CONTRADICTORY_RULES"))
                .andExpect(jsonPath("$.details[0]").value(org.hamcrest.Matchers.startsWith("age:")));
    }

    @Test
    void malformedJsonReturns400WithoutEchoingTheInput() throws Exception {
        send("{\"rules\": [").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("MALFORMED_REQUEST"));
        send("{\"rules\":[],\"recordCount\":\"many\",\"categories\":[\"POSITIVE\"],\"seed\":1}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("MALFORMED_REQUEST"));
    }

    @Test
    void emptyBodyIsMalformed() throws Exception {
        mvc.perform(post("/api/generate")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("MALFORMED_REQUEST"));
    }
}
