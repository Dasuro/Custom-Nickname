/*
 * Portions of this file are derived from TextAnimator, https://github.com/Snownee/TextAnimator.
 * Copyright 2023 Snownee
 *
 * Apache-2.0 applies to the code derived from PulseColorEffect.java.
 * See LICENSE-APACHE-2.0 for the full license text.
 *
 * This file was modified for CustomNickname.
 */
package dev.dasuro.customnickname.effect.impl;

import dev.dasuro.customnickname.effect.BaseEffect;
import dev.dasuro.customnickname.effect.EffectParams;
import dev.dasuro.customnickname.effect.EffectSettings;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

public class PulseColorEffect extends BaseEffect {
    private final float base;
    private final float amp;
    private final float speed;
    private final float phase;

    public PulseColorEffect(EffectParams params) {
        super(params);
        this.base = (float) params.getDouble("base").orElse(0.75);
        this.amp = (float) params.getDouble("a").orElse(1.0);
        this.speed = (float) params.getDouble("f").orElse(1.0);
        this.phase = (float) params.getDouble("w").orElse(0.0);
    }

    @Override
    public void apply(EffectSettings settings) {
        if (settings.isShadow) {
            return;
        }
        float t = Util.getMillis() * 0.002F * speed + settings.index * phase;
        float k = base + amp * 0.25F * (0.5F + 0.5F * Mth.sin(t));
        settings.r *= k;
        settings.g *= k;
        settings.b *= k;
    }

    @Override
    public String getName() {
        return "pulse";
    }
}
