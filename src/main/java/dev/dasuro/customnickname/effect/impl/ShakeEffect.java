/*
 * Portions of this file are derived from TextAnimator, https://github.com/Snownee/TextAnimator.
 * Copyright 2023 Snownee
 *
 * Apache-2.0 applies to the code derived from ShakeEffect.java.
 * See LICENSE-APACHE-2.0 for the full license text.
 *
 * This file was modified for CustomNickname.
 */
package dev.dasuro.customnickname.effect.impl;

import dev.dasuro.customnickname.effect.BaseEffect;
import dev.dasuro.customnickname.effect.EffectParams;
import dev.dasuro.customnickname.effect.EffectRandom;
import dev.dasuro.customnickname.effect.EffectSettings;
import net.minecraft.util.Util;
import net.minecraft.world.phys.Vec2;

public class ShakeEffect extends BaseEffect {
    private final float amp;
    private final float speed;

    public ShakeEffect(EffectParams params) {
        super(params);
        this.amp = (float) params.getDouble("a").orElse(1.0);
        this.speed = (float) params.getDouble("f").orElse(1.0);
    }

    @Override
    public void apply(EffectSettings settings) {
        Vec2 dir = EffectRandom.getRandomDirection((int) (Util.getMillis() * 0.01F * speed + settings.codepoint + settings.index));
        settings.x += dir.x * 0.6F * amp;
        settings.y += dir.y * 0.6F * amp;
    }

    @Override
    public String getName() {
        return "shake";
    }
}
