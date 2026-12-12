package com.testdataiq.backend.ai;

import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Thin HTTP entry point for requirement analysis. All behavior lives in {@link RequirementAnalyzer}. */
@RestController
@RequestMapping("/api/analysis")
class RequirementAnalysisController {

    /** Error body returned for every failure: a code to branch on, a message, and optional details. */
    record ErrorResponse(String error, String message, List<String> details) {
    }

    private final RequirementAnalyzer analyzer;

    RequirementAnalysisController(RequirementAnalyzer analyzer) {
        this.analyzer = analyzer;
    }

    @PostMapping("/requirements")
    AnalysisResult analyze(@RequestBody AnalysisRequest request) {
        return analyzer.analyze(request);
    }

    @ExceptionHandler(AnalysisException.class)
    ResponseEntity<ErrorResponse> handle(AnalysisException e) {
        return ResponseEntity.status(e.code().httpStatus())
                .body(new ErrorResponse(e.code().name(), e.getMessage(), e.details()));
    }
}
