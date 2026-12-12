package com.testdataiq.backend.generation.api;

/**
 * One rule of an approved plan, in the same shape the analysis endpoint returns. {@code value} is the
 * operator argument as text and is only used by MIN, MAX and the length operators.
 */
public record PlanRule(String field, String operator, String value) {
}
