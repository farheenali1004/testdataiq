package com.testdataiq.backend.validation;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Enforces that the validation engine stays independent of Spring AI, Spring MVC and MCP. */
class ValidationPackageIsolationTest {

    private static final List<String> FORBIDDEN = List.of(
            "org.springframework", "io.modelcontextprotocol", "org.springaicommunity", "jakarta.");

    @Test
    void validationSourcesDoNotImportFrameworkOrAiOrMcpTypes() throws IOException {
        Path sourceDir = Path.of("src", "main", "java", "com", "testdataiq", "backend", "validation");
        assertTrue(Files.isDirectory(sourceDir), "run tests from the backend module directory: " + sourceDir);

        List<Path> files;
        try (Stream<Path> walk = Files.list(sourceDir)) {
            files = walk.filter(p -> p.toString().endsWith(".java")).toList();
        }
        assertTrue(files.size() > 10, "expected validation sources, found " + files.size());

        for (Path file : files) {
            String source = Files.readString(file, StandardCharsets.UTF_8);
            for (String forbidden : FORBIDDEN) {
                assertFalse(source.contains("import " + forbidden) || source.contains("import static " + forbidden),
                        file.getFileName() + " imports " + forbidden);
            }
        }
    }
}
