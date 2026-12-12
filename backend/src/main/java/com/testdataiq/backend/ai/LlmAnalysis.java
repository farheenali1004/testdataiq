package com.testdataiq.backend.ai;

import java.util.List;

/**
 * The JSON the LLM is asked to return. This is untrusted input: every field is checked, and each rule
 * is parsed with the Java {@code RuleParser} before it is used. Nulls are normalized to empty lists,
 * except {@code rules}, whose absence is an error.
 */
public record LlmAnalysis(String datasetName, List<LlmRule> rules, List<String> unsupportedRequirements,
                          List<String> clarificationQuestions, List<String> warnings) {

    /** One proposed rule; {@code value} is the operator argument (only for MIN, MAX and length operators). */
    public record LlmRule(String field, String operator, String value) {
    }

    public LlmAnalysis {
        unsupportedRequirements = unsupportedRequirements == null ? List.of() : List.copyOf(unsupportedRequirements);
        clarificationQuestions = clarificationQuestions == null ? List.of() : List.copyOf(clarificationQuestions);
        warnings = warnings == null ? List.of() : List.copyOf(warnings);
    }
}
