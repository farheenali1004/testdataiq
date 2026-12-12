package com.testdataiq.backend.generation;

import java.util.List;

/** Scenario categories supported by the generator. */
public enum ScenarioCategory {

    /** Records that satisfy every configured rule. */
    POSITIVE,
    /** Records that intentionally violate exactly one configured rule. */
    NEGATIVE,
    /** Records whose target value sits on or just beside a configured bound. */
    BOUNDARY;

    /** Parses a category name exactly as written (case-sensitive). */
    public static ScenarioCategory parse(String name) {
        for (ScenarioCategory category : values()) {
            if (category.name().equals(name)) {
                return category;
            }
        }
        throw GenerationException.of(GenerationErrorCode.UNSUPPORTED_SCENARIO,
                "Unsupported scenario category '" + name + "'",
                List.of("Supported categories: POSITIVE, NEGATIVE, BOUNDARY"));
    }
}
