package com.testdataiq.backend.generation;

/**
 * Data description of the value a scenario wants in its target field. These are values, not
 * expressions: the record factory materializes them deterministically.
 */
sealed interface ValueSpec permits ValueSpec.Absent, ValueSpec.Text, ValueSpec.Whole,
        ValueSpec.Cents, ValueSpec.Duplicate {

    /** Shape of a generated text value. */
    enum TextShape {
        /** Random text of the field's alphabet. Valid for the field when the length allows. */
        RANDOM,
        /** Random text with no '@', so it is not a valid email. */
        INVALID_EMAIL,
        /** Digits followed by one letter, so it is not digits-only. */
        DIGITS_WITH_LETTER
    }

    /** The field is absent (null). */
    record Absent() implements ValueSpec {
    }

    /** Text of the given shape and length. */
    record Text(TextShape shape, int length) implements ValueSpec {
    }

    /** A specific whole number. */
    record Whole(int value) implements ValueSpec {
    }

    /** A specific money amount, in cents. */
    record Cents(long cents) implements ValueSpec {
    }

    /** A copy of the same field's value from an earlier record. */
    record Duplicate() implements ValueSpec {
    }
}
