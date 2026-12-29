/*
 * Portions of this file are derived from TextAnimator, https://github.com/Snownee/TextAnimator.
 * Copyright 2023 Snownee
 *
 * Apache-2.0 applies to the code derived from ShadowEffect.java.
 * See LICENSE-APACHE-2.0 for the full license text.
 *
 * This file was modified for CustomNickname.
 */
package dev.dasuro.customnickname.effect.impl;

import dev.dasuro.customnickname.effect.BaseEffect;
import dev.dasuro.customnickname.effect.EffectParams;
import dev.dasuro.customnickname.effect.EffectSettings;

public class ShadowEffect extends BaseEffect {
    private final float dx;
    private final float dy;
    private final float r;
    private final float g;
    private final float b;
    private final float a;

    public ShadowEffect(EffectParams params) {
        super(params);
        this.dx = (float) params.getDouble("x").orElse(0.0);
        this.dy = (float) params.getDouble("y").orElse(0.0);
        float[] color = parseColor(params, "c", null);
        if (color != null) {
            this.r = color[0];
            this.g = color[1];
            this.b = color[2];
        } else {
            this.r = (float) params.getDouble("r").orElse(0.0);
            this.g = (float) params.getDouble("g").orElse(0.0);
            this.b = (float) params.getDouble("b").orElse(0.0);
        }
        this.a = (float) params.getDouble("a").orElse(1.0);
    }

    @Override
    public void apply(EffectSettings settings) {
        if (!settings.isShadow) {
            return;
        }
        settings.x += dx;
        settings.y += dy;
        settings.r = r;
        settings.g = g;
        settings.b = b;
        settings.a *= a;
    }

    @Override
    public String getName() {
        return "shadow";
    }
}
