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

    /** Readable draws tried for one unique value before falling back to generated text. */
    private static final int READABLE_ATTEMPTS = 20;

    /** Indian mobile numbers are 10 digits and start with 6, 7, 8 or 9. */
    private static final int INDIAN_MOBILE_LENGTH = 10;
    private static final String INDIAN_MOBILE_LEADING_DIGITS = "6789";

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
            case CUSTOMER_NAME -> baseName(c, rng);
            case MOBILE_NUMBER -> mobileNumber(c.lengthFor(0), rng);
            default -> textOfLength(field, c.lengthFor(0), rng);
        };
    }

    /** A readable name from the pool when one fits the length rules, otherwise generated text. */
    private String baseName(FieldConstraints c, Random rng) {
        for (int attempt = 0; attempt < READABLE_ATTEMPTS; attempt++) {
            String name = IndianNames.random(rng);
            if (c.acceptsLength(name.length())) {
                return name;
            }
        }
        return textOfLength(Field.CUSTOMER_NAME, c.lengthFor(0), rng);
    }

    /**
     * A 10-digit number starting with 6, 7, 8 or 9 when the length is 10. Any other length gets plain
     * digits. The number is fictional and is not checked against any live numbering plan.
     */
    static String mobileNumber(int length, Random rng) {
        if (length == INDIAN_MOBILE_LENGTH) {
            char lead = INDIAN_MOBILE_LEADING_DIGITS.charAt(rng.nextInt(INDIAN_MOBILE_LEADING_DIGITS.length()));
            return lead + randomString(FieldConstraints.DIGITS, length - 1, rng);
        }
        return randomString(FieldConstraints.DIGITS, length, rng);
    }

    /**
     * An email of exactly {@code total} characters: a readable local part from a fictional name, then a
     * reserved example domain when the length allows. Caller ensures {@code total >= MIN_EMAIL_LENGTH}.
     */
    static String readableEmail(int total, Random rng) {
        String domain = emailDomain(total, 1, rng);
        return readableLocal(total - domain.length(), rng) + domain;
    }

    /**
     * The domain for an email of {@code length} characters that leaves at least {@code minLocal}
     * characters for the local part. A reserved domain is used when it fits, otherwise the short fallback.
     */
    static String emailDomain(int length, int minLocal, Random rng) {
        if (length - FieldConstraints.RESERVED_DOMAIN_LENGTH >= minLocal) {
            return FieldConstraints.EMAIL_DOMAINS.get(rng.nextInt(FieldConstraints.EMAIL_DOMAINS.size()));
        }
        return FieldConstraints.EMAIL_SUFFIX;
    }

    /**
     * Exactly {@code length} characters of "first.last" plus digits, or a cut of it. A cut that would end
     * with a dot ends with a digit instead, so the local part stays valid.
     */
    private static String readableLocal(int length, Random rng) {
        String base = IndianNames.randomLocalPart(rng);
        if (base.length() >= length) {
            String cut = base.substring(0, length);
            return cut.endsWith(".") ? cut.substring(0, length - 1) + randomString(FieldConstraints.DIGITS, 1, rng) : cut;
        }
        return base + randomString(FieldConstraints.DIGITS, length - base.length(), rng);
    }

    /**
     * A readable candidate for a unique text field, or null when none fits the length rules. Used before
     * the generated fallback, and checked against {@link UniqueState} by the caller.
     */
    private String readableCandidate(Field field, FieldConstraints c, Random rng) {
        return switch (field) {
            case CUSTOMER_NAME -> {
                String name = IndianNames.random(rng);
                yield c.acceptsLength(name.length()) ? name : null;
            }
            case EMAIL -> c.lengthFor(0) >= FieldConstraints.MIN_EMAIL_LENGTH
                    ? readableEmail(c.lengthFor(0), rng) : null;
            case MOBILE_NUMBER -> mobileNumber(c.lengthFor(0), rng);
            default -> null;
        };
    }

    /**
     * A base value that is distinct from every other value in the dataset. Skips values already in
     * {@code state} (including reserved target values). Bounded by the domain size or by
     * {@link #MAX_UNIQUE_ATTEMPTS}.
     */
    Object uniqueValue(Field field, Random rng, UniqueState state) {
        FieldConstraints c = constraints.get(field);
        if (field == Field.CUSTOMER_NAME || field == Field.EMAIL || field == Field.MOBILE_NUMBER) {
            // Readable candidates are tracked in UniqueState like any other value. When none is free
            // after a few draws, the generated fallback below is used, and its suffix keeps it unique.
            for (int attempt = 0; attempt < READABLE_ATTEMPTS; attempt++) {
                String candidate = readableCandidate(field, c, rng);
                if (candidate != null && state.tryTake(field, candidate)) {
                    return candidate;
                }
            }
        }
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
                String domain = emailDomain(length, 1, rng);
                return randomString(alphabet, length - domain.length(), rng) + domain;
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
            String domain = emailDomain(length, width, rng);
            return randomString(alphabet, length - domain.length() - width, rng) + suffix + domain;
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
