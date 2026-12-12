package com.testdataiq.backend.generation;

import com.testdataiq.backend.validation.CustomerRecord;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * One generated record with its scenario metadata and the actual validation outcome.
 *
 * @param index              zero-based position in the generated dataset
 * @param record             the generated customer
 * @param scenarioId         scenario that produced it
 * @param category           scenario category
 * @param expectedResult     what the scenario intended
 * @param targetRuleId       rule the scenario targets, if any
 * @param violatedRuleIds   distinct IDs of the rules this record actually violated
 * @param violationMessages  messages from the validation engine for this record
 * @param scenarioMatch     MATCH when actual outcome equals the intended outcome
 * @param mismatchReason    explanation when the status is MISMATCH
 */
public record GeneratedRecord(
        int index,
        CustomerRecord record,
        String scenarioId,
        ScenarioCategory category,
        ExpectedResult expectedResult,
        Optional<String> targetRuleId,
        List<String> violatedRuleIds,
        List<String> violationMessages,
        MatchStatus scenarioMatch,
        Optional<String> mismatchReason) {

    public GeneratedRecord {
        Objects.requireNonNull(record, "record");
        violatedRuleIds = List.copyOf(violatedRuleIds);
        violationMessages = List.copyOf(violationMessages);
    }

    /** True when the validation engine found no violations for this record. */
    public boolean actualValid() {
        return violatedRuleIds.isEmpty();
    }
}
