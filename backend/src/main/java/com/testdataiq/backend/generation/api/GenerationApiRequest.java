package com.testdataiq.backend.generation.api;

import java.util.List;

/**
 * Request for {@code POST /api/generate}. Every field is validated on the server; nothing here is
 * trusted, and there is no field that accepts code or expressions.
 *
 * @param rules       the approved rule plan (required, 1 to 50 rules)
 * @param recordCount records to generate (required, 1 to 100)
 * @param categories  scenario categories: POSITIVE, NEGATIVE, BOUNDARY (required, at least one)
 * @param seed        seed for reproducible output (required)
 */
public record GenerationApiRequest(String datasetName, List<PlanRule> rules, Integer recordCount,
                                   List<String> categories, Long seed) {
}
