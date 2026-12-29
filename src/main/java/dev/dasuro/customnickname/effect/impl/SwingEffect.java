/*
 * Portions of this file are derived from TextAnimator, https://github.com/Snownee/TextAnimator.
 * Copyright 2023 Snownee
 *
 * Apache-2.0 applies to the code derived from SwingEffect.java.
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

public class SwingEffect extends BaseEffect {
    private final float amp;
    private final float speed;
    private final float phase;

    public SwingEffect(EffectParams params) {
        super(params);
        this.amp = (float) params.getDouble("a").orElse(1.0);
        this.speed = (float) params.getDouble("f").orElse(1.0);
        this.phase = (float) params.getDouble("w").orElse(0.0);
    }

    @Override
    public void apply(EffectSettings settings) {
        float t = Util.getMillis() * 0.003F * speed + settings.index * phase;
        settings.rot += Mth.sin(t) * amp * 0.5F;
    }

    @Override
    public String getName() {
        return "swing";
    }
}
