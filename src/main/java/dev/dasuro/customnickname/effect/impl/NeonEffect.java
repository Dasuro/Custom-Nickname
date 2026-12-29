/*
 * Portions of this file are derived from TextAnimator, https://github.com/Snownee/TextAnimator.
 * Copyright 2023 Snownee
 *
 * Apache-2.0 applies to the code derived from NeonEffect.java.
 * See LICENSE-APACHE-2.0 for the full license text.
 *
 * This file was modified for CustomNickname.
 */
package dev.dasuro.customnickname.effect.impl;

import dev.dasuro.customnickname.effect.BaseEffect;
import dev.dasuro.customnickname.effect.EffectParams;
import dev.dasuro.customnickname.effect.EffectSettings;

public class NeonEffect extends BaseEffect {
    public final int passes;
    public final float radius;
    public final float alphaMul;

    public NeonEffect(EffectParams params) {
        super(params);
        this.passes = (int) Math.max(4, params.getDouble("p").orElse(10));
        this.radius = (float) params.getDouble("r").orElse(2.0);
        this.alphaMul = (float) params.getDouble("a").orElse(0.12);
    }

    @Override
    public void apply(EffectSettings settings) {
        // Rendered via multi-pass offset glow in EffectGlyphRenderable.
    }

    @Override
    public String getName() {
        return "neon";
    }
}
