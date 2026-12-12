package com.testdataiq.backend.validation;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Describes the fields and operators the validation engine supports. Pure Java; used by the MCP
 * server to answer schema discovery without duplicating the enums.
 */
public final class SupportedSchema {

    private SupportedSchema() {
    }

    public record FieldDescription(String name, String type, List<String> operators) {
    }

    public record OperatorDescription(String name, boolean takesArgument) {
    }

    public record Description(List<FieldDescription> fields, List<OperatorDescription> operators) {
    }

    public static Description describe() {
        List<FieldDescription> fields = Arrays.stream(Field.values())
                .map(f -> new FieldDescription(
                        f.fieldName(),
                        f.type().name(),
                        f.supportedOperators().stream()
                                .sorted(Comparator.comparingInt(Enum::ordinal))
                                .map(Enum::name)
                                .toList()))
                .toList();
        List<OperatorDescription> operators = Arrays.stream(Operator.values())
                .map(o -> new OperatorDescription(o.name(), o.takesArgument()))
                .toList();
        return new Description(fields, operators);
    }
}
