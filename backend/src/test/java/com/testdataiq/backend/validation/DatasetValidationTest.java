package com.testdataiq.backend.validation;

import static com.testdataiq.backend.validation.CustomerFixtures.customer;
import static com.testdataiq.backend.validation.CustomerFixtures.rows;
import static com.testdataiq.backend.validation.CustomerFixtures.rules;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Dataset-level behaviour: uniqueness, ordering, and determinism. */
class DatasetValidationTest {

    private final ValidationEngine engine = new ValidationEngine();

    @Test
    void firstOccurrencePassesAndLaterDuplicatesFail() {
        ValidationResult result = engine.validate(rules(new Rule.Unique(Field.CUSTOMER_ID)), rows(
                customer("A1", "Ann", 20, null, null, null),
                customer("B2", "Ben", 21, null, null, null),
                customer("A1", "Cat", 22, null, null, null),
                customer("A1", "Dan", 23, null, null, null)));

        assertEquals(2, result.violations().size());
        assertEquals(2, result.violations().get(0).rowIndex());
        assertEquals(3, result.violations().get(1).rowIndex());
        assertEquals("customerId must be unique; duplicate of row 0", result.violations().get(0).message());
    }

    @Test
    void uniqueViolationsReferenceTheFirstOccurrenceRow() {
        ValidationResult result = engine.validate(rules(new Rule.Unique(Field.EMAIL)), rows(
                customer("1", "A", 1, "x@y.co", null, null),
                customer("2", "B", 2, "z@y.co", null, null),
                customer("3", "C", 3, "x@y.co", null, null)));
        assertTrue(result.violations().get(0).message().endsWith("duplicate of row 0"));
    }

    @Test
    void textUniquenessIsCaseSensitiveAndExact() {
        ValidationResult result = engine.validate(rules(new Rule.Unique(Field.EMAIL)), rows(
                customer("1", "A", 1, "ada@example.com", null, null),
                customer("2", "B", 2, "ADA@example.com", null, null),
                customer("3", "C", 3, "ada@example.com ", null, null)));
        assertTrue(result.isValid(), "case and whitespace differences are distinct values");
    }

    @Test
    void duplicateTextIsDetectedAcrossAllRows() {
        List<CustomerRecord> rows = new ArrayList<>();
        for (int i = 0; i < 500; i++) {
            rows.add(customer("ID" + (i % 250), "N" + i, 30, null, null, null));
        }
        ValidationResult result = engine.validate(rules(new Rule.Unique(Field.CUSTOMER_ID)), rows);
        assertEquals(250, result.violations().size());
        assertEquals(250, result.violations().get(0).rowIndex());
    }

    @Test
    void integerUniquenessComparesNumericValue() {
        ValidationResult result = engine.validate(rules(new Rule.Unique(Field.AGE)), rows(
                customer("1", "A", 42, null, null, null),
                customer("2", "B", 42, null, null, null)));
        assertEquals(1, result.violations().size());
        assertEquals(1, result.violations().get(0).rowIndex());
    }

    @ParameterizedTest
    @ValueSource(strings = {"10", "10.0", "10.00", "1.0E+1"})
    void monetaryUniquenessIgnoresScale(String equivalent) {
        ValidationResult result = engine.validate(rules(new Rule.Unique(Field.ACCOUNT_BALANCE)), rows(
                customer("1", "A", 1, null, null, "10"),
                customer("2", "B", 2, null, null, equivalent)));
        assertEquals(1, result.violations().size(), equivalent);
    }

    @Test
    void differentMonetaryValuesAreNotDuplicates() {
        ValidationResult result = engine.validate(rules(new Rule.Unique(Field.ACCOUNT_BALANCE)), rows(
                customer("1", "A", 1, null, null, "10.00"),
                customer("2", "B", 2, null, null, "10.01")));
        assertTrue(result.isValid());
    }

    @Test
    void uniqueIsEvaluatedPerFieldNotAcrossFields() {
        // Same string appears as customerId and as mobileNumber; each field is checked on its own.
        ValidationResult result = engine.validate(
                rules(new Rule.Unique(Field.CUSTOMER_ID), new Rule.Unique(Field.MOBILE_NUMBER)), rows(
                        customer("555", "A", 1, null, "555", null),
                        customer("556", "B", 2, null, "555", null)));
        assertEquals(1, result.violations().size());
        assertEquals(Field.MOBILE_NUMBER, result.violations().get(0).rule().field());
    }

    @Test
    void uniqueWithMultipleOtherErrorsStillReportsDuplicate() {
        ValidationResult result = engine.validate(
                rules(new Rule.Unique(Field.CUSTOMER_ID), new Rule.DigitsOnly(Field.CUSTOMER_ID)), rows(
                        customer("X", "A", 1, null, null, null),
                        customer("X", "B", 2, null, null, null)));
        // Row 0: digits fail. Row 1: unique fails, then digits fail (rule declaration order).
        assertEquals(List.of(
                "customerId must contain only digits 0-9",
                "customerId must be unique; duplicate of row 0",
                "customerId must contain only digits 0-9"),
                result.violations().stream().map(Violation::message).toList());
    }

    @Test
    void violationsAreOrderedByRowThenRuleDeclarationOrder() {
        RuleSet set = rules(
                new Rule.DigitsOnly(Field.MOBILE_NUMBER),
                new Rule.MinLength(Field.MOBILE_NUMBER, 5));
        ValidationResult result = engine.validate(set, rows(
                customer("1", "A", 1, null, "x", null),
                customer("2", "B", 2, null, "12", null)));

        List<String> messages = result.violations().stream().map(Violation::message).toList();
        assertEquals(List.of(
                "mobileNumber must contain only digits 0-9",
                "mobileNumber must be at least 5 characters",
                "mobileNumber must be at least 5 characters"), messages);
        assertEquals(0, result.violations().get(0).rowIndex());
        assertEquals(0, result.violations().get(1).rowIndex());
        assertEquals(1, result.violations().get(2).rowIndex());
    }

    @Test
    void identicalInputProducesIdenticalResults() {
        RuleSet set = rules(
                new Rule.Required(Field.CUSTOMER_NAME),
                new Rule.Unique(Field.CUSTOMER_ID),
                new Rule.Min(Field.AGE, BigDecimal.valueOf(18)),
                new Rule.EmailFormat(Field.EMAIL),
                new Rule.Unique(Field.ACCOUNT_BALANCE));
        List<CustomerRecord> data = rows(
                customer("1", "", 17, "bad", "1", "5.00"),
                customer("1", "Ann", 30, "ann@example.com", "2", "5.0"),
                customer("3", null, null, null, null, null),
                customer("1", "Bob", 40, "bob@example.com", "3", "7"));

        ValidationResult first = engine.validate(set, data);
        ValidationResult second = engine.validate(set, data);
        assertEquals(first, second);
        assertFalse(first.violations().isEmpty());
    }

    @Test
    void recordCountReflectsDatasetSizeIncludingValidRows() {
        ValidationResult result = engine.validate(rules(new Rule.Required(Field.EMAIL)), rows(
                customer("1", "A", 1, "a@b.cc", null, null),
                customer("2", "B", 2, null, null, null)));
        assertEquals(2, result.recordCount());
        assertEquals(1, result.violations().size());
    }

    @Test
    void nullRecordInDatasetIsRejected() {
        List<CustomerRecord> data = new ArrayList<>();
        data.add(customer("1", "A", 1, null, null, null));
        data.add(null);
        assertThrows(NullPointerException.class,
                () -> engine.validate(rules(new Rule.Required(Field.EMAIL)), data));
    }
}
