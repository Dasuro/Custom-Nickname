/*
 * Portions of this file are derived from TextAnimator, https://github.com/Snownee/TextAnimator.
 * Copyright 2023 Snownee
 *
 * Apache-2.0 applies to the code derived from WiggleEffect.java.
 * See LICENSE-APACHE-2.0 for the full license text.
 *
 * This file was modified for CustomNickname.
 */
package dev.dasuro.customnickname.effect.impl;

import dev.dasuro.customnickname.effect.BaseEffect;
import dev.dasuro.customnickname.effect.EffectParams;
import dev.dasuro.customnickname.effect.EffectRandom;
import dev.dasuro.customnickname.effect.EffectSettings;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.phys.Vec2;

public class WiggleEffect extends BaseEffect {
    private final float amp;
    private final float speed;
    private final float phase;

    public WiggleEffect(EffectParams params) {
        super(params);
        this.amp = (float) params.getDouble("a").orElse(1.0);
        this.speed = (float) params.getDouble("f").orElse(1.0);
        this.phase = (float) params.getDouble("w").orElse(1.0);
    }

    @Override
    public void apply(EffectSettings settings) {
        Vec2 dir = EffectRandom.getRandomDirection(settings.codepoint);
        float delta = Mth.sin(Util.getMillis() * 0.01F * speed + settings.index * 2.0F * phase) * 1.5F * amp;
        settings.x += dir.x * delta;
        settings.y += dir.y * delta;
    }

    @Override
    public String getName() {
        return "wiggle";
    }
}
