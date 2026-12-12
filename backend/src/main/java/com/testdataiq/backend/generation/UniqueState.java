package com.testdataiq.backend.generation;

import com.testdataiq.backend.validation.Field;
import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Values already used for each unique field during one generation run. Membership only; no
 * iteration order is relied on. Numeric values compare by numeric value, matching the engine.
 */
final class UniqueState {

    private final Map<Field, Set<Object>> taken = new EnumMap<>(Field.class);
    private final Map<Field, Long> ordinals = new EnumMap<>(Field.class);

    /** Marks a value as used before any base value is allocated. */
    void reserve(Field field, Object value) {
        if (value != null) {
            set(field).add(key(value));
        }
    }

    /** Marks a value as used. Returns false when it was already used. */
    boolean tryTake(Field field, Object value) {
        return set(field).add(key(value));
    }

    /** Returns the next sequence number for a field and advances it. */
    long nextOrdinal(Field field) {
        long next = ordinals.getOrDefault(field, 0L);
        ordinals.put(field, next + 1);
        return next;
    }

    private Set<Object> set(Field field) {
        return taken.computeIfAbsent(field, f -> new HashSet<>());
    }

    static Object key(Object value) {
        return value instanceof BigDecimal decimal ? decimal.stripTrailingZeros() : value;
    }
}
