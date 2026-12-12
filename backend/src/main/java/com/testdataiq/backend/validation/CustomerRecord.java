package com.testdataiq.backend.validation;

import java.math.BigDecimal;

/**
 * One customer row. Components are nullable: a null value means the field is absent.
 * Money is held as {@link BigDecimal}, never as a floating-point type.
 */
public record CustomerRecord(
        String customerId,
        String customerName,
        Integer age,
        String email,
        String mobileNumber,
        BigDecimal accountBalance) {

    /** Returns the value for a field, typed as its {@link Field.FieldType}. */
    public Object valueOf(Field field) {
        return switch (field) {
            case CUSTOMER_ID -> customerId;
            case CUSTOMER_NAME -> customerName;
            case AGE -> age;
            case EMAIL -> email;
            case MOBILE_NUMBER -> mobileNumber;
            case ACCOUNT_BALANCE -> accountBalance;
        };
    }
}
