/*
 * Portions of this file are derived from TextAnimator, https://github.com/Snownee/TextAnimator.
 * Copyright 2023 Snownee
 *
 * Apache-2.0 applies to the code derived from BounceEffect.java.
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

public class BounceEffect extends BaseEffect {
    private final float amp;
    private final float speed;
    private final float phase;

    public BounceEffect(EffectParams params) {
        super(params);
        this.amp = (float) params.getDouble("a").orElse(1.0);
        this.speed = (float) params.getDouble("f").orElse(1.0);
        this.phase = (float) params.getDouble("w").orElse(1.0);
    }

    @Override
    public void apply(EffectSettings settings) {
        float t = ((Util.getMillis() * 0.001F * speed - settings.index * phase * 0.2F) % 1.0F + 1.0F) % 1.0F;
        float offset = 0.0F;
        if (t < 0.2F) {
            offset = Mth.sin(t / 0.2F * Mth.HALF_PI);
        } else if (t < 0.8F) {
            t = (t - 0.2F) / 0.6F;
            if (t < 1.0F / 2.75F) {
                offset = 7.5625F * t * t;
            } else if (t < 2.0F / 2.75F) {
                t -= 1.5F / 2.75F;
                offset = 7.5625F * t * t + 0.75F;
            } else if (t < 2.5F / 2.75F) {
                t -= 2.25F / 2.75F;
                offset = 7.5625F * t * t + 0.9375F;
            } else {
                t -= 2.625F / 2.75F;
                offset = 7.5625F * t * t + 0.984375F;
            }
            offset = 1.0F - offset;
        }
        settings.y -= offset * amp * 4.0F;
    }

    @Override
    public String getName() {
        return "bounce";
    }
}
