package com.testdataiq.backend.generation.api;

import java.util.List;

/** A rejected or failed generation request. Messages and details contain no credentials. */
public class GenerationApiException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final ApiErrorCode code;
    private final transient List<String> details;

    public GenerationApiException(ApiErrorCode code, String message, List<String> details) {
        super(message);
        this.code = code;
        this.details = List.copyOf(details);
    }

    public GenerationApiException(ApiErrorCode code, String message) {
        this(code, message, List.of());
    }

    public ApiErrorCode code() {
        return code;
    }

    public List<String> details() {
        return details;
    }
}
