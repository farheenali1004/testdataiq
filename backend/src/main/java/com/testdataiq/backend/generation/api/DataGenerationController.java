package com.testdataiq.backend.generation.api;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** {@code POST /api/generate}: generates records from an approved rule plan. Thin HTTP layer only. */
@RestController
class DataGenerationController {

    /** Error body for every failure: a code to branch on, a message, and optional details. */
    record ErrorResponse(String error, String message, List<String> details) {
    }

    private final DataGenerationService service;

    DataGenerationController(DataGenerationService service) {
        this.service = service;
    }

    @PostMapping("/api/generate")
    GenerationApiResponse generate(@RequestBody(required = false) GenerationApiRequest request) {
        return service.generate(request);
    }

    @ExceptionHandler(GenerationApiException.class)
    ResponseEntity<ErrorResponse> handle(GenerationApiException e) {
        return ResponseEntity.status(e.code().httpStatus())
                .body(new ErrorResponse(e.code().name(), e.getMessage(), e.details()));
    }

    /** Raised for malformed JSON and wrong JSON types. The parser message is not echoed, it may contain input. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ErrorResponse> malformed(HttpMessageNotReadableException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new ErrorResponse(
                ApiErrorCode.MALFORMED_REQUEST.name(),
                "The request body is not valid JSON for this API (check field names and types).",
                List.of()));
    }
}
