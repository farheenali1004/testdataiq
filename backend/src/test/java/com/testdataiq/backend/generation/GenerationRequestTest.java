package com.testdataiq.backend.generation;

import static com.testdataiq.backend.generation.GenerationFixtures.request;
import static com.testdataiq.backend.generation.GenerationFixtures.standardRules;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class GenerationRequestTest {

    private static GenerationException rejected(Runnable action) {
        return assertThrows(GenerationException.class, action::run);
    }

    @Test
    void acceptsRecordCountsAtBothEnds() {
        assertEquals(1, request(standardRules(), 1, 7L, ScenarioCategory.POSITIVE).recordCount());
        assertEquals(100, request(standardRules(), 100, 7L, ScenarioCategory.POSITIVE).recordCount());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, 101, Integer.MAX_VALUE, Integer.MIN_VALUE})
    void rejectsRecordCountsOutsideOneToOneHundred(int count) {
        GenerationException e = rejected(() -> request(standardRules(), count, 1L, ScenarioCategory.POSITIVE));
        assertEquals(GenerationErrorCode.INVALID_RECORD_COUNT, e.error().code());
    }

    @Test
    void rejectsMissingRuleSet() {
        GenerationException e = rejected(() -> new GenerationRequest(null, 5, 1L, Set.of(ScenarioCategory.POSITIVE)));
        assertEquals(GenerationErrorCode.MISSING_PARAMETER, e.error().code());
    }

    @Test
    void rejectsMissingOrEmptyCategories() {
        assertEquals(GenerationErrorCode.MISSING_PARAMETER,
                rejected(() -> new GenerationRequest(standardRules(), 5, 1L, null)).error().code());
        assertEquals(GenerationErrorCode.MISSING_PARAMETER,
                rejected(() -> new GenerationRequest(standardRules(), 5, 1L, Set.of())).error().code());
    }

    @Test
    void generateRejectsNullRequest() {
        assertThrows(NullPointerException.class, () -> new CustomerDataGenerator().generate(null));
    }

    @Test
    void categoryParsingAcceptsExactNamesOnly() {
        assertEquals(ScenarioCategory.NEGATIVE, ScenarioCategory.parse("NEGATIVE"));
        for (String bad : new String[] {"negative", "EXPORT", "", " POSITIVE"}) {
            GenerationException e = rejected(() -> ScenarioCategory.parse(bad));
            assertEquals(GenerationErrorCode.UNSUPPORTED_SCENARIO, e.error().code(), bad);
        }
        assertTrue(rejected(() -> ScenarioCategory.parse(null)).getMessage().contains("UNSUPPORTED_SCENARIO"));
    }

    @Test
    void strategiesMapToValidationOperators() {
        assertEquals(com.testdataiq.backend.validation.Operator.MIN_LENGTH,
                GenerationStrategy.BOUNDARY_MIN_LENGTH.operator().orElseThrow());
        assertTrue(GenerationStrategy.SATISFY_ALL.operator().isEmpty());
        assertEquals(GenerationStrategy.VIOLATE_UNIQUE,
                GenerationStrategy.violationOf(com.testdataiq.backend.validation.Operator.UNIQUE));
    }
}
