package com.testdataiq.backend.generation;

/**
 * What a scenario intends. {@code VALID}: no rule violated. {@code INVALID}: exactly the scenario's
 * target rule violated and nothing else.
 */
public enum ExpectedResult {
    VALID,
    INVALID
}
