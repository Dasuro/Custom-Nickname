/*
 * Portions of this file are derived from TextAnimator, https://github.com/Snownee/TextAnimator.
 * Copyright 2023 Snownee
 *
 * Apache-2.0 applies to the code derived from RainbowEffect.java.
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

public class RainbowEffect extends BaseEffect {
    private final float speed;
    private final float phase;
    private final float saturation;
    private final float brightness;
    private final boolean reverse;

    public RainbowEffect(EffectParams params) {
        super(params);
        this.speed = (float) params.getDouble("f").orElse(1.0);
        this.phase = (float) params.getDouble("w").orElse(1.0);
        this.saturation = Math.clamp((float) params.getDouble("s").orElse(0.8), 0.0F, 1.0F);
        this.brightness = Math.clamp((float) params.getDouble("v").orElse(0.8), 0.0F, 1.0F);
        this.reverse = params.getBoolOr("rev", false);
    }

    /** Convenience constructor for the legacy Rainbow Wave toggle. */
    public static RainbowEffect legacyWave(float speed) {
        return new RainbowEffect(speed * 0.375F, 1.5F, 1.0F, 1.0F, true);
    }

    private RainbowEffect(float speed, float phase, float saturation, float brightness, boolean reverse) {
        super(EffectParams.EMPTY);
        this.speed = speed;
        this.phase = phase;
        this.saturation = saturation;
        this.brightness = brightness;
        this.reverse = reverse;
    }

    @Override
    public void apply(EffectSettings settings) {
        float time = Util.getMillis() * 0.02F * speed;
        float raw = reverse ? (settings.index * phase - time) : (time + settings.index * phase);
        float hue = ((raw % 30.0F) / 30.0F);
        hue = (hue % 1.0F + 1.0F) % 1.0F;
        int color = Mth.hsvToRgb(hue, saturation, brightness);
        float dim = settings.isShadow ? 0.25F : 1.0F;
        settings.r = ((color >> 16 & 255) / 255.0F) * dim;
        settings.g = ((color >> 8 & 255) / 255.0F) * dim;
        settings.b = ((color & 255) / 255.0F) * dim;
    }

    @Override
    public String getName() {
        return "rainb";
    }

    @Override
    public boolean isColorful() {
        return true;
    }
}
