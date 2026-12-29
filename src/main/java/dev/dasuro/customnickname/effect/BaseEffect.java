/*
 * Portions of this file are derived from TextAnimator, https://github.com/Snownee/TextAnimator.
 * Copyright 2023 Snownee
 *
 * Apache-2.0 applies to the code derived from BaseEffect.java.
 * See LICENSE-APACHE-2.0 for the full license text.
 *
 * This file was modified for CustomNickname.
 */
package dev.dasuro.customnickname.effect;

import java.util.Optional;

public abstract class BaseEffect implements Effect {
    protected final EffectParams params;

    protected BaseEffect(EffectParams params) {
        this.params = params != null ? params : EffectParams.EMPTY;
    }

    protected static float[] parseColor(EffectParams params, String key, float[] fallback) {
        return params.getString(key).flatMap(BaseEffect::parseColor).orElse(fallback);
    }

    protected static Optional<float[]> parseColor(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        String s = raw.trim();
        if (s.startsWith("#")) {
            s = s.substring(1);
        }
        if (s.isEmpty() || s.length() > 6) {
            return Optional.empty();
        }
        try {
            int val = (int) Long.parseLong(s, 16);
            return Optional.of(new float[]{
                    ((val >> 16) & 0xFF) / 255.0F,
                    ((val >> 8) & 0xFF) / 255.0F,
                    (val & 0xFF) / 255.0F
            });
        } catch (NumberFormatException ignored) {
            return Optional.empty();
        }
    }

    @Override
    public String serialize() {
        return getName() + params.serialize();
    }
}
