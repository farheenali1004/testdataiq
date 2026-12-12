package com.testdataiq.backend.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class RuleParserTest {

    @Test
    void parsesEveryOperatorIntoItsTypedRule() {
        assertInstanceOf(Rule.Required.class, RuleParser.parse("customerName", "REQUIRED", null));
        assertInstanceOf(Rule.Min.class, RuleParser.parse("age", "MIN", "18"));
        assertInstanceOf(Rule.Max.class, RuleParser.parse("age", "MAX", "120"));
        assertInstanceOf(Rule.MinLength.class, RuleParser.parse("customerName", "MIN_LENGTH", "2"));
        assertInstanceOf(Rule.MaxLength.class, RuleParser.parse("customerName", "MAX_LENGTH", "50"));
        assertInstanceOf(Rule.ExactLength.class, RuleParser.parse("mobileNumber", "EXACT_LENGTH", "10"));
        assertInstanceOf(Rule.EmailFormat.class, RuleParser.parse("email", "EMAIL_FORMAT", null));
        assertInstanceOf(Rule.Unique.class, RuleParser.parse("customerId", "UNIQUE", null));
        assertInstanceOf(Rule.DigitsOnly.class, RuleParser.parse("mobileNumber", "DIGITS_ONLY", null));
    }

    @Test
    void parsesBoundsAsBigDecimalForMonetaryField() {
        Rule.Min min = assertInstanceOf(Rule.Min.class, RuleParser.parse("accountBalance", "MIN", " -10.50 "));
        assertEquals(new BigDecimal("-10.5"), min.bound());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ssn", "CustomerId", "customer_id", "", "  customerId  ", "accountbalance"})
    void rejectsUnsupportedOrMisspelledFields(String fieldName) {
        InvalidRuleException e = assertThrows(InvalidRuleException.class,
                () -> RuleParser.parse(fieldName, "REQUIRED", null));
        assertTrue(e.getMessage().contains("Unsupported field"), e.getMessage());
        assertTrue(e.getMessage().contains("customerId"), "message should list supported fields");
    }

    @Test
    void rejectsNullFieldName() {
        assertThrows(InvalidRuleException.class, () -> RuleParser.parse(null, "REQUIRED", null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"REGEX", "required", "MIN_LENGHT", "NOT_NULL", "", "  MIN "})
    void rejectsUnsupportedOrMisspelledOperators(String operatorName) {
        InvalidRuleException e = assertThrows(InvalidRuleException.class,
                () -> RuleParser.parse("customerName", operatorName, "1"));
        assertTrue(e.getMessage().contains("Unsupported operator"), e.getMessage());
        assertTrue(e.getMessage().contains("DIGITS_ONLY"), "message should list supported operators");
    }

    @Test
    void rejectsNullOperatorName() {
        assertThrows(InvalidRuleException.class, () -> RuleParser.parse("age", null, "1"));
    }

    @ParameterizedTest
    @CsvSource({
            "customerName, MIN",
            "customerName, MAX",
            "email, MIN",
            "customerId, EMAIL_FORMAT",
            "age, MIN_LENGTH",
            "accountBalance, DIGITS_ONLY",
            "customerName, DIGITS_ONLY",
            "email, DIGITS_ONLY",
            "age, EXACT_LENGTH",
            "accountBalance, EMAIL_FORMAT",
            "customerName, EMAIL_FORMAT"
    })
    void rejectsOperatorsThatDoNotApplyToTheField(String field, String operator) {
        InvalidRuleException e = assertThrows(InvalidRuleException.class,
                () -> RuleParser.parse(field, operator, "1"));
        assertTrue(e.getMessage().contains("not supported for field " + field), e.getMessage());
    }

    @ParameterizedTest
    @CsvSource({"age, MIN", "age, MAX", "accountBalance, MIN", "accountBalance, MAX"})
    void acceptsBoundsOnNumericFields(String field, String operator) {
        assertInstanceOf(Rule.class, RuleParser.parse(field, operator, "0"));
    }

    @ParameterizedTest
    @CsvSource({"MIN", "MAX"})
    void numericOperatorsRequireAnArgument(String operator) {
        assertThrows(InvalidRuleException.class, () -> RuleParser.parse("age", operator, null));
        assertThrows(InvalidRuleException.class, () -> RuleParser.parse("age", operator, "   "));
    }

    @ParameterizedTest
    @ValueSource(strings = {"MIN_LENGTH", "MAX_LENGTH", "EXACT_LENGTH"})
    void lengthOperatorsRequireAWholeNumber(String operator) {
        assertThrows(InvalidRuleException.class, () -> RuleParser.parse("customerName", operator, null));
        assertThrows(InvalidRuleException.class, () -> RuleParser.parse("customerName", operator, "3.5"));
        assertThrows(InvalidRuleException.class, () -> RuleParser.parse("customerName", operator, "ten"));
        assertThrows(InvalidRuleException.class, () -> RuleParser.parse("customerName", operator, "-1"));
    }

    @ParameterizedTest
    @CsvSource({"age, MIN, abc", "accountBalance, MAX, 1000.00USD", "accountBalance, MIN, NaN", "age, MIN, Infinity"})
    void numericBoundsRequireADecimal(String field, String operator, String argument) {
        assertThrows(InvalidRuleException.class, () -> RuleParser.parse(field, operator, argument));
    }

    @ParameterizedTest
    @CsvSource({"customerName, REQUIRED", "email, EMAIL_FORMAT", "customerId, UNIQUE", "mobileNumber, DIGITS_ONLY"})
    void flagOperatorsRejectAnArgument(String field, String operator) {
        InvalidRuleException e = assertThrows(InvalidRuleException.class,
                () -> RuleParser.parse(field, operator, "5"));
        assertTrue(e.getMessage().contains("takes no argument"), e.getMessage());
    }

    @Test
    void rejectionMessagesNameTheOffendingToken() {
        InvalidRuleException e = assertThrows(InvalidRuleException.class,
                () -> RuleParser.parse("customerName", "REGEX", "x"));
        assertTrue(e.getMessage().contains("'REGEX'"), e.getMessage());
    }

    @Test
    void invalidRuleExceptionIsAnIllegalArgumentException() {
        assertInstanceOf(IllegalArgumentException.class, new InvalidRuleException("x"));
        assertEquals(
                "Unsupported field 'nope'. Supported fields: customerId, customerName, age, email, mobileNumber, accountBalance",
                assertThrows(InvalidRuleException.class, () -> RuleParser.parse("nope", "REQUIRED", null))
                        .getMessage());
    }
}
