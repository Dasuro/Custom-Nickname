package dev.dasuro.customnickname.effect;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Represents a single visual text effect applied per glyph at render time.
 */
public interface Effect {
    void apply(EffectSettings settings);

    String getName();

    default String serialize() {
        return getName();
    }

    default boolean isColorful() {
        return false;
    }

    /**
     * Parses a tag body such as {@code "wave a=2 f=1.5"} into an {@link Effect} instance.
     *
     * @throws IllegalArgumentException if the tag name is unknown or empty
     */
    static Effect create(String tagContent) {
        if (tagContent == null) {
            throw new IllegalArgumentException("Null tag content");
        }
        String trimmed = tagContent.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("Empty tag content");
        }
        return create(trimmed.split("\\s+"));
    }

    static Effect create(String[] parts) {
        if (parts.length == 0 || parts[0].isEmpty()) {
            throw new IllegalArgumentException("Empty effect name");
        }
        EffectParams params = EffectParams.EMPTY;
        if (parts.length > 1) {
            Map<String, Object> map = new LinkedHashMap<>();
            for (int i = 1; i < parts.length; i++) {
                String token = parts[i];
                if (token.isEmpty()) {
                    continue;
                }
                int eq = token.indexOf('=');
                if (eq < 0) {
                    map.put(token, Boolean.TRUE);
                    continue;
                }
                String key = token.substring(0, eq);
                String rawVal = token.substring(eq + 1);
                if (key.isEmpty()) {
                    continue;
                }
                if ("true".equalsIgnoreCase(rawVal) || "false".equalsIgnoreCase(rawVal)) {
                    map.put(key, Boolean.parseBoolean(rawVal));
                } else {
                    try {
                        map.put(key, Double.parseDouble(rawVal));
                    } catch (NumberFormatException ignored) {
                        map.put(key, rawVal);
                    }
                }
            }
            if (!map.isEmpty()) {
                params = new EffectParams(map);
            }
        }
        return EffectFactory.create(parts[0], params);
    }
}
