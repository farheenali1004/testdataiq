package com.testdataiq.backend.generation;

import com.testdataiq.backend.validation.Rule;

/** Stable identifier for a rule within one generation run, e.g. {@code R3}. */
public record RuleReference(String id, Rule rule, String description) {
}
