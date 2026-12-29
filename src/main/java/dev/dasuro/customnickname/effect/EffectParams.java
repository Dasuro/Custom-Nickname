package dev.dasuro.customnickname.effect;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * Parsed key/value parameters from an inline effect tag, e.g. {@code <grad from=#ff0000 to=#00ff00 hue>}.
 */
public final class EffectParams {
    public static final EffectParams EMPTY = new EffectParams(Collections.emptyMap());

    private final Map<String, Object> values;

    public EffectParams(Map<String, Object> values) {
        this.values = values.isEmpty()
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(values));
    }

    public Boolean getBool(String key) {
        Object value = values.get(key);
        return value instanceof Boolean b ? b : null;
    }

    public boolean getBoolOr(String key, boolean fallback) {
        Boolean value = getBool(key);
        return value != null ? value : fallback;
    }

    public OptionalDouble getDouble(String key) {
        Object value = values.get(key);
        if (value instanceof Number n) {
            return OptionalDouble.of(n.doubleValue());
        }
        if (value instanceof String s) {
            try {
                return OptionalDouble.of(Double.parseDouble(s));
            } catch (NumberFormatException ignored) {
                return OptionalDouble.empty();
            }
        }
        return OptionalDouble.empty();
    }

    public Optional<String> getString(String key) {
        Object value = values.get(key);
        if (value == null) {
            return Optional.empty();
        }
        return Optional.of(value.toString());
    }

    public boolean isEmpty() {
        return values.isEmpty();
    }

    public String serialize() {
        if (values.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            sb.append(' ').append(entry.getKey());
            if (!Boolean.TRUE.equals(entry.getValue())) {
                sb.append('=').append(entry.getValue());
            }
        }
        return sb.toString();
    }
}
