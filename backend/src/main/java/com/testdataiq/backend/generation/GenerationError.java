package com.testdataiq.backend.generation;

import java.util.List;
import java.util.Objects;

/** Structured description of a generation failure. */
public record GenerationError(GenerationErrorCode code, String message, List<String> details) {

    public GenerationError {
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(message, "message");
        details = List.copyOf(details);
    }
}
