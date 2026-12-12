package com.testdataiq.backend.generation;

/**
 * A scenario that produced no record, with the reason. Either it could not be generated at all
 * (infeasible), or the requested record count was too small to reach it.
 */
public record UncoveredScenario(String scenarioId, String name, String reason) {
}
