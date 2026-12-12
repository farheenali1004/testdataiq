package com.testdataiq.backend.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class RuleModelTest {

    @Test
    void typedConstructorsRejectOperatorsOutsideTheFieldsType() {
        assertThrows(InvalidRuleException.class, () -> new Rule.Min(Field.CUSTOMER_NAME, BigDecimal.ONE));
        assertThrows(InvalidRuleException.class, () -> new Rule.MinLength(Field.AGE, 2));
        assertThrows(InvalidRuleException.class, () -> new Rule.EmailFormat(Field.CUSTOMER_ID));
        assertThrows(InvalidRuleException.class, () -> new Rule.DigitsOnly(Field.ACCOUNT_BALANCE));
    }

    @Test
    void typedConstructorsRejectNullsAndNegativeLengths() {
        assertThrows(NullPointerException.class, () -> new Rule.Required(null));
        assertThrows(NullPointerException.class, () -> new Rule.Min(Field.AGE, null));
        assertThrows(InvalidRuleException.class, () -> new Rule.MaxLength(Field.EMAIL, -1));
        assertThrows(InvalidRuleException.class, () -> new Rule.ExactLength(Field.EMAIL, -5));
    }

    @Test
    void equivalentMonetaryBoundsAreEqualRegardlessOfScale() {
        assertEquals(new Rule.Min(Field.ACCOUNT_BALANCE, new BigDecimal("0.00")),
                new Rule.Min(Field.ACCOUNT_BALANCE, new BigDecimal("0")));
        assertEquals(new Rule.Max(Field.ACCOUNT_BALANCE, new BigDecimal("1000.5")),
                new Rule.Max(Field.ACCOUNT_BALANCE, new BigDecimal("1000.50")));
    }

    @Test
    void differentOperatorsOnTheSameFieldAreDistinct() {
        assertNotEquals(new Rule.Min(Field.AGE, BigDecimal.ONE), new Rule.Max(Field.AGE, BigDecimal.ONE));
        assertNotEquals(new Rule.MinLength(Field.EMAIL, 3), new Rule.MaxLength(Field.EMAIL, 3));
    }

    @Test
    void everyRuleReportsItsOwnOperatorAndField() {
        assertEquals(Operator.REQUIRED, new Rule.Required(Field.EMAIL).operator());
        assertEquals(Operator.MIN, new Rule.Min(Field.AGE, BigDecimal.ONE).operator());
        assertEquals(Operator.MAX, new Rule.Max(Field.AGE, BigDecimal.ONE).operator());
        assertEquals(Operator.MIN_LENGTH, new Rule.MinLength(Field.EMAIL, 1).operator());
        assertEquals(Operator.MAX_LENGTH, new Rule.MaxLength(Field.EMAIL, 1).operator());
        assertEquals(Operator.EXACT_LENGTH, new Rule.ExactLength(Field.EMAIL, 1).operator());
        assertEquals(Operator.EMAIL_FORMAT, new Rule.EmailFormat(Field.EMAIL).operator());
        assertEquals(Operator.UNIQUE, new Rule.Unique(Field.EMAIL).operator());
        assertEquals(Operator.DIGITS_ONLY, new Rule.DigitsOnly(Field.MOBILE_NUMBER).operator());
        assertEquals(Field.MOBILE_NUMBER, new Rule.DigitsOnly(Field.MOBILE_NUMBER).field());
    }

    @Test
    void fieldSupportMatrixMatchesTheSpecification() {
        assertEquals(6, Field.values().length);
        assertEquals(Field.FieldType.INTEGER, Field.AGE.type());
        assertEquals(Field.FieldType.DECIMAL, Field.ACCOUNT_BALANCE.type());
        assertEquals(9, Operator.values().length);
    }
}
