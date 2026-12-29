/*
 * Portions of this file are derived from TextAnimator, https://github.com/Snownee/TextAnimator.
 * Copyright 2023 Snownee
 *
 * Apache-2.0 applies to the code derived from PendulumEffect.java.
 * See LICENSE-APACHE-2.0 for the full license text.
 *
 * This file was modified for CustomNickname.
 */
package dev.dasuro.customnickname.effect.impl;

import dev.dasuro.customnickname.effect.BaseEffect;
import dev.dasuro.customnickname.effect.EffectParams;
import dev.dasuro.customnickname.effect.EffectSettings;
import net.minecraft.util.Util;

public class PendulumEffect extends BaseEffect {
    private final float speed;
    private final float maxAngle;
    private final float radius;

    public PendulumEffect(EffectParams params) {
        super(params);
        this.speed = (float) params.getDouble("f").orElse(1.0);
        this.maxAngle = (float) params.getDouble("a").orElse(30.0);
        this.radius = (float) params.getDouble("r").orElse(0.0);
    }

    @Override
    public void apply(EffectSettings settings) {
        long t = Util.getMillis();
        double phase = (t * 0.002 * speed) - (settings.index * 0.1);
        float angleRad = (float) Math.toRadians(maxAngle);
        settings.pendRad = (float) (Math.sin(phase) * angleRad);

        if (radius != 0.0F) {
            settings.x += (float) (Math.cos(phase) * radius);
            settings.y += (float) (Math.sin(phase) * radius);
        }
    }

    @Override
    public String getName() {
        return "pend";
    }
}
