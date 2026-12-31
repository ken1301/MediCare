package com.medicare.backend.features.careagent.agent.tool;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Arguments chosen by the model: everything is checked, and anything unexpected is refused. */
class AgentArguments {

    private static final int MAX_TEXT = 100;

    private final Map<String, Object> values;

    AgentArguments(Map<String, Object> values) {
        this.values = values == null ? Map.of() : values;
    }

    void allowOnly(String... names) {
        if (!Set.of(names).containsAll(values.keySet())) {
            throw new InvalidToolArgumentsException(names.length == 0
                    ? "Công cụ này không nhận tham số."
                    : "Chỉ dùng các tham số: " + String.join(", ", names) + ".");
        }
    }

    LocalDate date(String name, LocalDate earliest, LocalDate latest) {
        LocalDate date = null;
        if (values.get(name) instanceof String text) {
            try {
                date = LocalDate.parse(text);
            } catch (DateTimeParseException ignored) {
                // reported below
            }
        }
        if (date == null || date.isBefore(earliest) || date.isAfter(latest)) {
            throw new InvalidToolArgumentsException(
                    name + " phải là ngày dạng YYYY-MM-DD, từ " + earliest + " đến " + latest + ".");
        }
        return date;
    }

    int integer(String name, int min, int max) {
        if (values.get(name) instanceof Number number
                && number.doubleValue() == number.intValue()
                && number.intValue() >= min
                && number.intValue() <= max) {
            return number.intValue();
        }
        throw new InvalidToolArgumentsException(name + " phải là số nguyên từ " + min + " đến " + max + ".");
    }

    Optional<String> optionalText(String name) {
        Object value = values.get(name);
        if (value == null) {
            return Optional.empty();
        }
        if (!(value instanceof String text) || text.length() > MAX_TEXT) {
            throw new InvalidToolArgumentsException(name + " phải là chữ, tối đa " + MAX_TEXT + " ký tự.");
        }
        return text.isBlank() ? Optional.empty() : Optional.of(text.trim());
    }

    <E extends Enum<E>> E choice(String name, Set<E> allowed) {
        if (values.get(name) instanceof String text) {
            for (E candidate : allowed) {
                if (candidate.name().equals(text)) {
                    return candidate;
                }
            }
        }
        throw new InvalidToolArgumentsException(name + " phải là một trong: "
                + String.join(", ", allowed.stream().map(Enum::name).sorted().toList()) + ".");
    }
}
