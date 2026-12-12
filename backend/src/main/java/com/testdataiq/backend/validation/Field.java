package com.testdataiq.backend.validation;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Fields supported by the validation engine, with their value type and the operators
 * that may be applied to them. Field names are matched exactly (case-sensitive).
 */
public enum Field {

    CUSTOMER_ID("customerId", FieldType.TEXT, EnumSet.of(
            Operator.REQUIRED, Operator.MIN_LENGTH, Operator.MAX_LENGTH, Operator.EXACT_LENGTH,
            Operator.DIGITS_ONLY, Operator.UNIQUE)),

    CUSTOMER_NAME("customerName", FieldType.TEXT, EnumSet.of(
            Operator.REQUIRED, Operator.MIN_LENGTH, Operator.MAX_LENGTH, Operator.EXACT_LENGTH,
            Operator.UNIQUE)),

    AGE("age", FieldType.INTEGER, EnumSet.of(
            Operator.REQUIRED, Operator.MIN, Operator.MAX, Operator.UNIQUE)),

    EMAIL("email", FieldType.TEXT, EnumSet.of(
            Operator.REQUIRED, Operator.MIN_LENGTH, Operator.MAX_LENGTH, Operator.EXACT_LENGTH,
            Operator.EMAIL_FORMAT, Operator.UNIQUE)),

    MOBILE_NUMBER("mobileNumber", FieldType.TEXT, EnumSet.of(
            Operator.REQUIRED, Operator.MIN_LENGTH, Operator.MAX_LENGTH, Operator.EXACT_LENGTH,
            Operator.DIGITS_ONLY, Operator.UNIQUE)),

    ACCOUNT_BALANCE("accountBalance", FieldType.DECIMAL, EnumSet.of(
            Operator.REQUIRED, Operator.MIN, Operator.MAX, Operator.UNIQUE));

    /** The value type a field holds. Determines which operators make sense. */
    public enum FieldType {
        TEXT,
        INTEGER,
        DECIMAL
    }

    private final String fieldName;
    private final FieldType type;
    private final Set<Operator> operators;

    Field(String fieldName, FieldType type, Set<Operator> operators) {
        this.fieldName = fieldName;
        this.type = type;
        this.operators = Set.copyOf(operators);
    }

    /** The external (API / rule file) name of the field, e.g. {@code customerId}. */
    public String fieldName() {
        return fieldName;
    }

    public FieldType type() {
        return type;
    }

    public Set<Operator> supportedOperators() {
        return operators;
    }

    public boolean supports(Operator operator) {
        return operators.contains(operator);
    }

    /** Looks up a field by its exact external name. Returns empty for unknown or null names. */
    public static Optional<Field> findByName(String name) {
        if (name == null) {
            return Optional.empty();
        }
        return Arrays.stream(values()).filter(f -> f.fieldName.equals(name)).findFirst();
    }

    /** Comma-separated list of supported field names, for error messages. */
    public static String supportedNames() {
        return Arrays.stream(values()).map(Field::fieldName).collect(Collectors.joining(", "));
    }
}
