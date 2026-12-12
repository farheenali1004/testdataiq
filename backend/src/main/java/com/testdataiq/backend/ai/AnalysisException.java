package com.testdataiq.backend.ai;

import java.util.List;

/** Structured failure of a requirement analysis. Messages and details never contain credentials. */
public class AnalysisException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final AnalysisErrorCode code;
    private final transient List<String> details;

    public AnalysisException(AnalysisErrorCode code, String message) {
        this(code, message, List.of());
    }

    public AnalysisException(AnalysisErrorCode code, String message, List<String> details) {
        super(message);
        this.code = code;
        this.details = List.copyOf(details);
    }

    public AnalysisErrorCode code() {
        return code;
    }

    public List<String> details() {
        return details;
    }
}
