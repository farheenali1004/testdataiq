package com.testdataiq.backend.validation;

import static com.testdataiq.backend.validation.CustomerFixtures.customer;
import static com.testdataiq.backend.validation.CustomerFixtures.rows;
import static com.testdataiq.backend.validation.CustomerFixtures.rules;
import static com.testdataiq.backend.validation.CustomerFixtures.validCustomer;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** Per-operator behaviour for single-record checks. */
class ValidationEngineTest {

    private final ValidationEngine engine = new ValidationEngine();

    private ValidationResult validate(RuleSet set, CustomerRecord... records) {
        return engine.validate(set, rows(records));
    }

    private static String onlyMessage(ValidationResult result) {
        assertEquals(1, result.violations().size(), "expected exactly one violation: " + result.violations());
        return result.violations().get(0).message();
    }

    // ---- REQUIRED -------------------------------------------------------------

    @Test
    void requiredPassesForPresentValues() {
        assertTrue(validate(rules(new Rule.Required(Field.CUSTOMER_NAME)), validCustomer()).isValid());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t\n"})
    void requiredFailsForNullBlankOrWhitespaceText(String name) {
        ValidationResult result = validate(rules(new Rule.Required(Field.CUSTOMER_NAME)),
                customer("1", name, 30, "a@b.cc", "1", "1"));
        assertEquals("customerName is required", onlyMessage(result));
    }

    @Test
    void requiredFailsForNullNumericValues() {
        ValidationResult result = validate(rules(new Rule.Required(Field.AGE), new Rule.Required(Field.ACCOUNT_BALANCE)),
                customer("1", "A", null, null, null, null));
        assertEquals(2, result.violations().size());
        assertEquals("age is required", result.violations().get(0).message());
        assertEquals("accountBalance is required", result.violations().get(1).message());
    }

    @Test
    void zeroIsAPresentNumericValueForRequired() {
        assertTrue(validate(rules(new Rule.Required(Field.AGE), new Rule.Required(Field.ACCOUNT_BALANCE)),
                customer("1", "A", 0, null, null, "0.00")).isValid());
    }

    // ---- MIN / MAX (inclusive) -----------------------------------------------

    @ParameterizedTest
    @CsvSource({"17, false", "18, true", "19, true"})
    void minIsInclusiveForAge(int age, boolean valid) {
        ValidationResult result = validate(rules(new Rule.Min(Field.AGE, new BigDecimal("18"))),
                customer("1", "A", age, null, null, null));
        assertEquals(valid, result.isValid());
        if (!valid) {
            assertEquals("age must be >= 18", onlyMessage(result));
        }
    }

    @ParameterizedTest
    @CsvSource({"120, true", "121, false"})
    void maxIsInclusiveForAge(int age, boolean valid) {
        assertEquals(valid, validate(rules(new Rule.Max(Field.AGE, new BigDecimal("120"))),
                customer("1", "A", age, null, null, null)).isValid());
    }

    @ParameterizedTest
    @CsvSource({
            "-0.01, false",
            "0.00, true",
            "0, true",
            "0.001, true"
    })
    void minOnAccountBalanceUsesBigDecimalComparison(String balance, boolean valid) {
        assertEquals(valid, validate(rules(new Rule.Min(Field.ACCOUNT_BALANCE, BigDecimal.ZERO)),
                customer("1", "A", 1, null, null, balance)).isValid());
    }

    @Test
    void maxOnAccountBalanceIsInclusiveAndScaleInsensitive() {
        RuleSet set = rules(new Rule.Max(Field.ACCOUNT_BALANCE, new BigDecimal("100")));
        assertTrue(validate(set, customer("1", "A", 1, null, null, "100.000")).isValid());
        ValidationResult result = validate(set, customer("1", "A", 1, null, null, "100.01"));
        assertEquals("accountBalance must be <= 100", onlyMessage(result));
    }

    @Test
    void balanceDoesNotSufferFloatingPointRounding() {
        // 0.1 + 0.2 is not exactly 0.3 in binary floating point; BigDecimal must compare exactly.
        RuleSet set = rules(new Rule.Max(Field.ACCOUNT_BALANCE, new BigDecimal("0.3")));
        assertTrue(validate(set, customer("1", "A", 1, null, null, "0.30")).isValid());
        assertFalse(validate(set, customer("1", "A", 1, null, null, "0.300000000000000001")).isValid());
    }

    @Test
    void nullNumericValuesSkipMinAndMax() {
        assertTrue(validate(rules(new Rule.Min(Field.AGE, BigDecimal.TEN), new Rule.Max(Field.AGE, BigDecimal.TEN)),
                customer("1", "A", null, null, null, null)).isValid());
    }

    // ---- MIN_LENGTH / MAX_LENGTH / EXACT_LENGTH (code points) ----------------

    @ParameterizedTest
    @CsvSource({"ab, false", "abc, true", "abcd, true"})
    void minLengthIsInclusive(String name, boolean valid) {
        assertEquals(valid, validate(rules(new Rule.MinLength(Field.CUSTOMER_NAME, 3)),
                customer("1", name, 1, null, null, null)).isValid());
    }

    @ParameterizedTest
    @CsvSource({"abcd, true", "abcde, false"})
    void maxLengthIsInclusive(String name, boolean valid) {
        assertEquals(valid, validate(rules(new Rule.MaxLength(Field.CUSTOMER_NAME, 4)),
                customer("1", name, 1, null, null, null)).isValid());
    }

    @Test
    void lengthCountsCodePointsNotUtf16Units() {
        // U+1F600 is one code point but two UTF-16 chars.
        String emoji = "😀";
        assertEquals(2, emoji.length());
        assertTrue(validate(rules(new Rule.ExactLength(Field.CUSTOMER_NAME, 1)),
                customer("1", emoji, 1, null, null, null)).isValid());
    }

    @ParameterizedTest
    @CsvSource({"12345, true", "1234, false", "123456, false"})
    void exactLengthMustMatchExactly(String mobile, boolean valid) {
        assertEquals(valid, validate(rules(new Rule.ExactLength(Field.MOBILE_NUMBER, 5)),
                customer("1", "A", 1, null, mobile, null)).isValid());
    }

    @Test
    void lengthMessagesAreSpecific() {
        CustomerRecord r = customer("1", "ab", 1, null, "12", null);
        assertEquals("customerName must be at least 3 characters",
                onlyMessage(validate(rules(new Rule.MinLength(Field.CUSTOMER_NAME, 3)), r)));
        assertEquals("customerName must be at most 1 character",
                onlyMessage(validate(rules(new Rule.MaxLength(Field.CUSTOMER_NAME, 1)), r)));
        assertEquals("mobileNumber must be exactly 5 characters",
                validate(rules(new Rule.ExactLength(Field.MOBILE_NUMBER, 5)), r).violations().get(0).message());
    }

    @Test
    void zeroLengthMaxRejectsAnyNonEmptyText() {
        RuleSet set = rules(new Rule.MaxLength(Field.CUSTOMER_NAME, 0));
        assertTrue(validate(set, customer("1", "", 1, null, null, null)).isValid());
        assertFalse(validate(set, customer("1", "x", 1, null, null, null)).isValid());
    }

    // ---- EMAIL_FORMAT --------------------------------------------------------

    @ParameterizedTest
    @ValueSource(strings = {
            "ada@example.com",
            "a.b+tag@sub.domain.co.uk",
            "x_y-z%1@a-b.io",
            "a@b.cc"
    })
    void acceptsWellFormedEmails(String email) {
        assertTrue(validate(rules(new Rule.EmailFormat(Field.EMAIL)),
                customer("1", "A", 1, email, null, null)).isValid(), email);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "plainaddress",
            "@example.com",
            "ada@",
            "ada@example",
            "ada@example.c",
            "ada@@example.com",
            "ada@exa mple.com",
            "ada@example..com",
            "ada@-example.com",
            " ada@example.com",
            "ada@example.com "
    })
    void rejectsMalformedEmails(String email) {
        ValidationResult result = validate(rules(new Rule.EmailFormat(Field.EMAIL)),
                customer("1", "A", 1, email, null, null));
        assertEquals("email must be a valid email address", onlyMessage(result), email);
    }

    @Test
    void emailFormatSkipsNullValues() {
        RuleSet set = rules(new Rule.EmailFormat(Field.EMAIL));
        assertTrue(validate(set, customer("1", "A", 1, null, null, null)).isValid());
    }

    // ---- DIGITS_ONLY ---------------------------------------------------------

    @ParameterizedTest
    @ValueSource(strings = {"0", "0123456789", "007"})
    void acceptsAsciiDigits(String value) {
        assertTrue(validate(rules(new Rule.DigitsOnly(Field.MOBILE_NUMBER)),
                customer("1", "A", 1, null, value, null)).isValid());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "12a", "+15551234", "555-1234", " 123", "123 ", "1.5", "١٢"})
    void rejectsNonDigitCharactersIncludingUnicodeDigits(String value) {
        ValidationResult result = validate(rules(new Rule.DigitsOnly(Field.MOBILE_NUMBER)),
                customer("1", "A", 1, null, value, null));
        assertEquals("mobileNumber must contain only digits 0-9", onlyMessage(result), value);
    }

    // ---- Null handling and multi-rule behaviour -----------------------------

    @Test
    void absentValuesSkipEveryRuleExceptRequired() {
        RuleSet set = rules(
                new Rule.MinLength(Field.EMAIL, 5),
                new Rule.MaxLength(Field.EMAIL, 10),
                new Rule.ExactLength(Field.EMAIL, 9),
                new Rule.EmailFormat(Field.EMAIL),
                new Rule.DigitsOnly(Field.MOBILE_NUMBER));
        assertTrue(validate(set, customer("1", "A", 1, null, null, null)).isValid());
    }

    @Test
    void nullValuesDoNotTriggerUniqueness() {
        RuleSet set = rules(new Rule.Unique(Field.EMAIL));
        assertTrue(validate(set,
                customer("1", "A", 1, null, null, null),
                customer("2", "B", 2, null, null, null)).isValid());
    }

    @Test
    void oneValueCanFailSeveralRulesAndEachIsReported() {
        RuleSet set = rules(
                new Rule.Required(Field.MOBILE_NUMBER),
                new Rule.MinLength(Field.MOBILE_NUMBER, 10),
                new Rule.DigitsOnly(Field.MOBILE_NUMBER));
        ValidationResult result = validate(set, customer("1", "A", 1, null, "12a", null));
        assertEquals(List.of(
                "mobileNumber must be at least 10 characters",
                "mobileNumber must contain only digits 0-9"),
                result.violations().stream().map(Violation::message).toList());
    }

    @Test
    void violationCarriesRowIndexRuleAndMessage() {
        ValidationResult result = validate(rules(new Rule.Min(Field.AGE, BigDecimal.valueOf(18))),
                validCustomer(), customer("2", "B", 17, null, null, null));
        Violation violation = result.violations().get(0);
        assertEquals(1, violation.rowIndex());
        assertInstanceOf(Rule.Min.class, violation.rule());
        assertEquals(Field.AGE, violation.rule().field());
        assertNotNull(violation.message());
        assertEquals(2, result.recordCount());
        assertEquals(1, result.violationsFor(Field.AGE).size());
        assertEquals(0, result.violationsFor(Field.EMAIL).size());
    }

    @Test
    void messagesDoNotEchoFieldValues() {
        String secret = "4111111111111111";
        ValidationResult result = validate(rules(new Rule.DigitsOnly(Field.MOBILE_NUMBER),
                new Rule.MaxLength(Field.MOBILE_NUMBER, 3)),
                customer("1", "A", 1, null, secret + "x", null));
        for (Violation v : result.violations()) {
            assertFalse(v.message().contains(secret), v.message());
        }
    }

    @Test
    void validatorRejectsNullArguments() {
        RuleSet set = rules(new Rule.Required(Field.EMAIL));
        assertThrows(NullPointerException.class, () -> engine.validate(null, rows(validCustomer())));
        assertThrows(NullPointerException.class, () -> engine.validate(set, null));
    }

    @Test
    void emptyDatasetIsValid() {
        ValidationResult result = engine.validate(rules(new Rule.Required(Field.EMAIL)), List.of());
        assertTrue(result.isValid());
        assertEquals(0, result.recordCount());
    }

    @Test
    void resultViolationListIsImmutable() {
        ValidationResult result = validate(rules(new Rule.Required(Field.EMAIL)),
                customer("1", "A", 1, null, null, null));
        assertThrows(UnsupportedOperationException.class,
                () -> result.violations().add(result.violations().get(0)));
    }
}
