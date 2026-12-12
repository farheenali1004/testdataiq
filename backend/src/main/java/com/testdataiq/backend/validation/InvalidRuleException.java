package com.testdataiq.backend.validation;

/**
 * Thrown when a rule definition is malformed: an unsupported field or operator, an operator
 * that does not apply to the field's type, or a missing, non-numeric, or out-of-range argument.
 */
public class InvalidRuleException extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

    public InvalidRuleException(String message) {
        super(message);
    }
}
