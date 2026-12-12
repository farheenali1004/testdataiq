package com.testdataiq.backend.generation;

import java.util.List;

/** Carries a {@link GenerationError}. Thrown for rejected requests and impossible generation. */
public class GenerationException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final transient GenerationError error;

    public GenerationException(GenerationError error) {
        super(error.code() + ": " + error.message());
        this.error = error;
    }

    public GenerationError error() {
        return error;
    }

    static GenerationException of(GenerationErrorCode code, String message, List<String> details) {
        return new GenerationException(new GenerationError(code, message, details));
    }
}
