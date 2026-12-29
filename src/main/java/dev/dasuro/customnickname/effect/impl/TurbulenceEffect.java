/*
 * Portions of this file are derived from TextAnimator, https://github.com/Snownee/TextAnimator.
 * Copyright 2023 Snownee
 *
 * Apache-2.0 applies to the code derived from TurbulenceEffect.java.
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

public class TurbulenceEffect extends BaseEffect {
    private final float amp;
    private final float speed;

    public TurbulenceEffect(EffectParams params) {
        super(params);
        this.amp = (float) params.getDouble("a").orElse(1.0);
        this.speed = (float) params.getDouble("f").orElse(1.0);
    }

    @Override
    public void apply(EffectSettings settings) {
        float scaledAmp = this.amp * 1.5F;
        float t = Util.getMillis() * 0.002F * speed;
        float nx = Mth.sin(t * 1.7F + settings.index * 0.31F + settings.codepoint * 0.07F);
        float ny = Mth.sin(t * 2.3F + settings.index * 0.27F + settings.codepoint * 0.11F);
        settings.x += nx * scaledAmp;
        settings.y += ny * scaledAmp;
    }

    @Override
    public String getName() {
        return "turb";
    }
}
