package com.testdataiq.backend.generation;

import com.testdataiq.backend.validation.Field;
import com.testdataiq.backend.validation.Rule;
import com.testdataiq.backend.validation.RuleSet;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The domain each field must fall in, derived from one {@link RuleSet}. Immutable.
 *
 * <p>Domains are computed lazily: an empty domain is reported as
 * {@link GenerationErrorCode#IMPOSSIBLE_CONSTRAINTS} only when a value for it is actually needed.
 */
final class FieldConstraints {

    static final int DEFAULT_AGE_LOW = 18;
    static final int DEFAULT_AGE_HIGH = 90;
    static final long DEFAULT_BALANCE_LOW_CENTS = 0L;
    static final long DEFAULT_BALANCE_HIGH_CENTS = 1_000_000L;
    static final int MIN_EMAIL_LENGTH = 6;
    /** Reserved example domains (RFC 2606). Each is exactly {@link #RESERVED_DOMAIN_LENGTH} characters. */
    static final List<String> EMAIL_DOMAINS = List.of("@example.com", "@example.org", "@example.net");
    static final int RESERVED_DOMAIN_LENGTH = 12;
    /**
     * Short fallback domain, used only when a length limit leaves no room for a reserved domain. It also
     * sets the minimum length that {@link #lengthFor} reserves for an email.
     */
    static final String EMAIL_SUFFIX = "@x.io";
    static final int EMAIL_SUFFIX_LENGTH = EMAIL_SUFFIX.length();

    static final String DIGITS = "0123456789";
    static final String LOWER = "abcdefghijklmnopqrstuvwxyz";
    static final String LOWER_ALNUM = LOWER + DIGITS;
    static final String UPPER_ALNUM = "ABCDEFGHIJKLMNOPQRSTUVWXYZ" + DIGITS;

    /** Inclusive integer range. */
    record Range(long low, long high) {

        Range {
            if (high < low) {
                throw new IllegalArgumentException("empty range " + low + ".." + high);
            }
            try {
                Math.addExact(Math.subtractExact(high, low), 1L);
            } catch (ArithmeticException e) {
                throw new IllegalArgumentException("range too large: " + low + ".." + high, e);
            }
        }

        long size() {
            return high - low + 1;
        }
    }

    private final Field field;
    private final boolean uniqueRule;
    private final boolean digitsOnly;
    private final boolean email;
    private final int minLength;
    private final Integer maxLength;
    private final BigDecimal minBound;
    private final BigDecimal maxBound;

    private FieldConstraints(Field field, boolean uniqueRule, boolean digitsOnly, boolean email,
                             int minLength, Integer maxLength, BigDecimal minBound, BigDecimal maxBound) {
        this.field = field;
        this.uniqueRule = uniqueRule;
        this.digitsOnly = digitsOnly;
        this.email = email;
        this.minLength = minLength;
        this.maxLength = maxLength;
        this.minBound = minBound;
        this.maxBound = maxBound;
    }

    static Map<Field, FieldConstraints> deriveAll(RuleSet ruleSet) {
        Map<Field, FieldConstraints> out = new EnumMap<>(Field.class);
        for (Field field : Field.values()) {
            List<Rule> rules = ruleSet.rules().stream().filter(r -> r.field() == field).toList();
            out.put(field, derive(field, rules));
        }
        return out;
    }

    private static FieldConstraints derive(Field field, List<Rule> rules) {
        boolean required = false;
        boolean uniqueRule = false;
        boolean digitsOnly = false;
        boolean email = false;
        int minLength = 0;
        Integer maxLength = null;
        BigDecimal minBound = null;
        BigDecimal maxBound = null;

        for (Rule rule : rules) {
            switch (rule) {
                case Rule.Required r -> required = true;
                case Rule.Unique u -> uniqueRule = true;
                case Rule.DigitsOnly d -> digitsOnly = true;
                case Rule.EmailFormat e -> email = true;
                case Rule.Min m -> minBound = minBound == null ? m.bound() : minBound.max(m.bound());
                case Rule.Max m -> maxBound = maxBound == null ? m.bound() : maxBound.min(m.bound());
                case Rule.MinLength m -> minLength = Math.max(minLength, m.length());
                case Rule.MaxLength m -> maxLength = smaller(maxLength, m.length());
                case Rule.ExactLength e -> {
                    minLength = Math.max(minLength, e.length());
                    maxLength = smaller(maxLength, e.length());
                }
            }
        }
        if (field.type() == Field.FieldType.TEXT) {
            if (required) {
                minLength = Math.max(minLength, 1);
            }
            if (email) {
                minLength = Math.max(minLength, MIN_EMAIL_LENGTH);
            }
            if (maxLength != null && minLength > maxLength) {
                throw impossible(field, "minimum length " + minLength + " exceeds maximum length " + maxLength);
            }
            if (email && maxLength != null && maxLength < MIN_EMAIL_LENGTH) {
                throw impossible(field, "EMAIL_FORMAT needs at least " + MIN_EMAIL_LENGTH
                        + " characters but the maximum length is " + maxLength);
            }
        }
        return new FieldConstraints(field, uniqueRule, digitsOnly, email, minLength, maxLength, minBound, maxBound);
    }

    private static Integer smaller(Integer current, int candidate) {
        return current == null ? candidate : Math.min(current, candidate);
    }

    Field field() {
        return field;
    }

    /** True when every generated value must be distinct across the dataset. */
    boolean mustBeUnique() {
        return uniqueRule || field == Field.EMAIL || field == Field.CUSTOMER_ID;
    }

    /** Characters available for text values of this field. */
    String alphabet() {
        return switch (field) {
            case CUSTOMER_ID -> digitsOnly ? DIGITS : UPPER_ALNUM;
            case CUSTOMER_NAME -> LOWER;
            case EMAIL -> LOWER_ALNUM;
            case MOBILE_NUMBER -> DIGITS;
            case AGE, ACCOUNT_BALANCE -> throw new IllegalStateException(field + " is not a text field");
        };
    }

    /** True when a text value of {@code length} characters satisfies the length rules. */
    boolean acceptsLength(int length) {
        return length >= minLength && (maxLength == null || length <= maxLength);
    }

    int preferredLength() {
        return switch (field) {
            case CUSTOMER_ID -> 8;
            case CUSTOMER_NAME -> 12;
            case EMAIL -> 24;
            case MOBILE_NUMBER -> 10;
            case AGE, ACCOUNT_BALANCE -> 8;
        };
    }

    /**
     * Length for a text value that must also carry {@code reservedWidth} characters of uniqueness
     * suffix. Chooses the preferred length, clamped to the allowed range.
     */
    int lengthFor(int reservedWidth) {
        // Generated emails always end in the suffix, whether or not EMAIL_FORMAT is configured.
        int extra = field == Field.EMAIL ? EMAIL_SUFFIX_LENGTH : 0;
        int lower = Math.max(minLength, reservedWidth + extra);
        int upper = maxLength == null ? Integer.MAX_VALUE : maxLength;
        if (lower > upper) {
            throw impossible(field, "cannot fit " + reservedWidth + " uniqueness characters between length "
                    + minLength + " and " + maxLength);
        }
        return Math.min(Math.max(preferredLength(), lower), upper);
    }

    /** Whole-number domain for an INTEGER field, after applying MIN/MAX and the 32-bit range. */
    Range wholeRange() {
        Long lo = minBound == null ? null : ceilWhole(minBound);
        Long hi = maxBound == null ? null : floorWhole(maxBound);
        if ((minBound != null && lo == null) || (maxBound != null && hi == null)) {
            throw impossible(field, "a bound is outside the supported range: " + boundsText());
        }
        long low = lo != null ? lo : (hi != null ? Math.min(DEFAULT_AGE_LOW, hi) : DEFAULT_AGE_LOW);
        long high = hi != null ? hi : Math.max(DEFAULT_AGE_HIGH, low);
        if (low > high) {
            throw impossible(field, "no whole number lies between " + boundsText());
        }
        if (low < Integer.MIN_VALUE || high > Integer.MAX_VALUE) {
            throw impossible(field, "no value in " + boundsText() + " fits in a 32-bit integer");
        }
        return new Range(low, high);
    }

    /** Domain for a DECIMAL (money) field, in cents. */
    Range centRange() {
        Long lo = minBound == null ? null : ceilCents(minBound);
        Long hi = maxBound == null ? null : floorCents(maxBound);
        if ((minBound != null && lo == null) || (maxBound != null && hi == null)) {
            throw impossible(field, "a bound is outside the supported money range: " + boundsText());
        }
        long low = lo != null ? lo : (hi != null ? Math.min(DEFAULT_BALANCE_LOW_CENTS, hi) : DEFAULT_BALANCE_LOW_CENTS);
        long high = hi != null ? hi : Math.max(DEFAULT_BALANCE_HIGH_CENTS, low);
        if (low > high) {
            throw impossible(field, "no cent value lies between " + boundsText());
        }
        return new Range(low, high);
    }

    private String boundsText() {
        return "MIN " + (minBound == null ? "(none)" : minBound.toPlainString())
                + ", MAX " + (maxBound == null ? "(none)" : maxBound.toPlainString());
    }

    private static GenerationException impossible(Field field, String reason) {
        return GenerationException.of(GenerationErrorCode.IMPOSSIBLE_CONSTRAINTS,
                field.fieldName() + ": " + reason, List.of());
    }

    static Long ceilWhole(BigDecimal value) {
        return exactLong(value.setScale(0, RoundingMode.CEILING));
    }

    static Long floorWhole(BigDecimal value) {
        return exactLong(value.setScale(0, RoundingMode.FLOOR));
    }

    static Long ceilCents(BigDecimal value) {
        return exactLong(value.movePointRight(2).setScale(0, RoundingMode.CEILING));
    }

    static Long floorCents(BigDecimal value) {
        return exactLong(value.movePointRight(2).setScale(0, RoundingMode.FLOOR));
    }

    private static Long exactLong(BigDecimal value) {
        try {
            return value.longValueExact();
        } catch (ArithmeticException e) {
            return null;
        }
    }
}
