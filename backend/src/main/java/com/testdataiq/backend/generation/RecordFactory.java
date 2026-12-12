package com.testdataiq.backend.generation;

import com.testdataiq.backend.validation.CustomerRecord;
import com.testdataiq.backend.validation.Field;
import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Builds customer values. Base values satisfy every configured rule. Target values are
 * materialized from {@link ValueSpec}s. All randomness comes from the {@link Random} passed in.
 */
final class RecordFactory {

    /** Fixed seed for probe records, so feasibility checks do not depend on the run seed. */
    static final long PROBE_SEED = 0x7E57_5EEDL;
    /** Upper bound on attempts for one unique value. Guarantees termination. */
    static final int MAX_UNIQUE_ATTEMPTS = 10_000;

    private static final long AGE_SPREAD = 1_000L;
    private static final long BALANCE_SPREAD_CENTS = 1_000_000L;

    private final Map<Field, FieldConstraints> constraints;
    private final Map<Field, Integer> uniqueWidths = new EnumMap<>(Field.class);

    RecordFactory(Map<Field, FieldConstraints> constraints, int recordCount) {
        this.constraints = constraints;
        for (Field field : Field.values()) {
            FieldConstraints c = constraints.get(field);
            if (field.type() == Field.FieldType.TEXT && c.mustBeUnique()) {
                uniqueWidths.put(field, widthFor(c.alphabet().length(), 2L * recordCount));
            }
        }
    }

    FieldConstraints constraints(Field field) {
        return constraints.get(field);
    }

    /** Length of a base text value, leaving room for its uniqueness suffix when needed. */
    int baseLength(Field field) {
        return constraints.get(field).lengthFor(uniqueWidths.getOrDefault(field, 0));
    }

    /**
     * A probe record: base values for every field, with {@code field} replaced by the materialized
     * {@code spec}. Probes use fixed randomness and fresh uniqueness state. A null field means no override.
     */
    CustomerRecord probeRecord(Field field, ValueSpec spec) {
        EnumMap<Field, Object> values = baseValues(new Random(PROBE_SEED), new UniqueState());
        if (field != null) {
            values.put(field, materialize(spec, field, new Random(PROBE_SEED)));
        }
        return assemble(values);
    }

    EnumMap<Field, Object> baseValues(Random rng, UniqueState state) {
        EnumMap<Field, Object> values = new EnumMap<>(Field.class);
        for (Field field : Field.values()) {
            values.put(field, constraints.get(field).mustBeUnique()
                    ? uniqueValue(field, rng, state)
                    : baseValue(field, rng));
        }
        return values;
    }

    /** A non-unique base value that satisfies every rule on the field. */
    Object baseValue(Field field, Random rng) {
        FieldConstraints c = constraints.get(field);
        return switch (field) {
            case AGE -> ageValue(c, rng);
            case ACCOUNT_BALANCE -> balanceValue(c, rng);
            default -> textOfLength(field, c.lengthFor(0), rng);
        };
    }

    /**
     * A base value that is distinct from every other value in the dataset. Skips values already in
     * {@code state} (including reserved target values). Bounded by the domain size or by
     * {@link #MAX_UNIQUE_ATTEMPTS}.
     */
    Object uniqueValue(Field field, Random rng, UniqueState state) {
        FieldConstraints c = constraints.get(field);
        if (field.type() == Field.FieldType.TEXT) {
            return uniqueText(field, c, rng, state);
        }
        FieldConstraints.Range range = field.type() == Field.FieldType.INTEGER
                ? c.wholeRange() : c.centRange();
        long size = range.size();
        long start = range.low() + rng.nextLong(size);
        for (long offset = 0; offset < size; offset++) {
            long candidate = range.low() + Math.floorMod(start - range.low() + offset, size);
            Object value = numeric(field, candidate);
            if (state.tryTake(field, value)) {
                return value;
            }
        }
        throw GenerationException.of(GenerationErrorCode.GENERATION_FAILED,
                "no unused " + field.fieldName() + " value is left",
                List.of("domain " + range.low() + ".." + range.high() + " is exhausted"));
    }

    /** Materializes a target value. Duplicates must be resolved by the caller. */
    Object materialize(ValueSpec spec, Field field, Random rng) {
        return switch (spec) {
            case ValueSpec.Absent absent -> null;
            case ValueSpec.Whole whole -> Integer.valueOf(whole.value());
            case ValueSpec.Cents cents -> BigDecimal.valueOf(cents.cents(), 2);
            case ValueSpec.Text text -> textShape(text.shape(), field, text.length(), rng);
            case ValueSpec.Duplicate duplicate ->
                    throw new IllegalStateException("duplicates are resolved during generation");
        };
    }

    CustomerRecord assemble(Map<Field, Object> v) {
        return new CustomerRecord(
                (String) v.get(Field.CUSTOMER_ID),
                (String) v.get(Field.CUSTOMER_NAME),
                (Integer) v.get(Field.AGE),
                (String) v.get(Field.EMAIL),
                (String) v.get(Field.MOBILE_NUMBER),
                (BigDecimal) v.get(Field.ACCOUNT_BALANCE));
    }

    /** Random text of exactly {@code length} characters that is valid for the field when possible. */
    String textOfLength(Field field, int length, Random rng) {
        FieldConstraints c = constraints.get(field);
        String alphabet = c.alphabet();
        if (field == Field.EMAIL) {
            if (length >= FieldConstraints.MIN_EMAIL_LENGTH) {
                return randomString(alphabet, length - FieldConstraints.EMAIL_SUFFIX_LENGTH, rng)
                        + FieldConstraints.EMAIL_SUFFIX;
            }
            return randomString(alphabet, length, rng);
        }
        String text = randomString(alphabet, length, rng);
        return field == Field.CUSTOMER_NAME ? capitalize(text) : text;
    }

    private Object textShape(ValueSpec.TextShape shape, Field field, int length, Random rng) {
        return switch (shape) {
            case RANDOM -> textOfLength(field, length, rng);
            case INVALID_EMAIL -> randomString(constraints.get(field).alphabet(), length, rng);
            case DIGITS_WITH_LETTER -> length == 0
                    ? "x"
                    : randomString(FieldConstraints.DIGITS, length - 1, rng) + "x";
        };
    }

    private Object uniqueText(Field field, FieldConstraints c, Random rng, UniqueState state) {
        int width = uniqueWidths.get(field);
        int length = c.lengthFor(width);
        String alphabet = c.alphabet();
        long capacity = pow(alphabet.length(), width);
        for (int attempt = 0; attempt < MAX_UNIQUE_ATTEMPTS; attempt++) {
            long ordinal = state.nextOrdinal(field);
            if (ordinal >= capacity) {
                break;
            }
            String value = uniqueTextValue(field, length, width, ordinal, rng, alphabet);
            if (state.tryTake(field, value)) {
                return value;
            }
        }
        throw GenerationException.of(GenerationErrorCode.GENERATION_FAILED,
                "could not allocate a unique " + field.fieldName() + " value",
                List.of("attempts limited to " + MAX_UNIQUE_ATTEMPTS + "; suffix space " + capacity));
    }

    private static String uniqueTextValue(Field field, int length, int width, long ordinal,
                                          Random rng, String alphabet) {
        String suffix = encode(ordinal, width, alphabet);
        if (field == Field.EMAIL) {
            return randomString(alphabet, length - FieldConstraints.EMAIL_SUFFIX_LENGTH - width, rng)
                    + suffix + FieldConstraints.EMAIL_SUFFIX;
        }
        String text = randomString(alphabet, length - width, rng) + suffix;
        return field == Field.CUSTOMER_NAME ? capitalize(text) : text;
    }

    private static Object ageValue(FieldConstraints c, Random rng) {
        FieldConstraints.Range range = c.wholeRange();
        return Integer.valueOf((int) (range.low() + rng.nextLong(Math.min(range.size(), AGE_SPREAD))));
    }

    private static Object balanceValue(FieldConstraints c, Random rng) {
        FieldConstraints.Range range = c.centRange();
        long cents = range.low() + rng.nextLong(Math.min(range.size(), BALANCE_SPREAD_CENTS));
        return BigDecimal.valueOf(cents, 2);
    }

    private static Object numeric(Field field, long value) {
        if (field == Field.AGE) {
            return Integer.valueOf((int) value);
        }
        return BigDecimal.valueOf(value, 2);
    }

    static int widthFor(int alphabetSize, long needed) {
        int width = 1;
        long capacity = alphabetSize;
        while (capacity <= needed) {
            capacity *= alphabetSize;
            width++;
        }
        return width;
    }

    static long pow(int base, int exponent) {
        long result = 1L;
        for (int i = 0; i < exponent; i++) {
            result *= base;
        }
        return result;
    }

    /** Fixed-width base-N encoding of {@code value}, padded with the alphabet's first character. */
    static String encode(long value, int width, String alphabet) {
        char[] out = new char[width];
        long remaining = value;
        int base = alphabet.length();
        for (int i = width - 1; i >= 0; i--) {
            out[i] = alphabet.charAt((int) (remaining % base));
            remaining /= base;
        }
        return new String(out);
    }

    static String randomString(String alphabet, int length, Random rng) {
        if (length < 0) {
            throw new IllegalArgumentException("length must be >= 0, was " + length);
        }
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(alphabet.charAt(rng.nextInt(alphabet.length())));
        }
        return sb.toString();
    }

    static String capitalize(String text) {
        return text.isEmpty() ? text : Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }
}
