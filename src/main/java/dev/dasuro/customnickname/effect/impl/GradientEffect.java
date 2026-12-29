/*
 * Portions of this file are derived from TextAnimator, https://github.com/Snownee/TextAnimator.
 * Copyright 2023 Snownee
 *
 * Apache-2.0 applies to the code derived from GradientEffect.java.
 * See LICENSE-APACHE-2.0 for the full license text.
 *
 * This file was modified for CustomNickname.
 */
package dev.dasuro.customnickname.effect.impl;

import dev.dasuro.customnickname.effect.BaseEffect;
import dev.dasuro.customnickname.effect.EffectParams;
import dev.dasuro.customnickname.effect.EffectSettings;
import net.minecraft.util.Util;

public class GradientEffect extends BaseEffect {
    private static final float[] DEFAULT_FROM = parseColor("5BCEFA").orElseThrow();
    private static final float[] DEFAULT_TO = parseColor("F5A9B8").orElseThrow();

    private final float[] fromRgb;
    private final float[] toRgb;
    private final boolean useHsv;
    private final float speed;
    private final float span;
    private final boolean cyclic;

    public GradientEffect(EffectParams params) {
        super(params);
        this.fromRgb = parseColor(params, "from", DEFAULT_FROM);
        this.toRgb = parseColor(params, "to", DEFAULT_TO);
        this.useHsv = params.getBoolOr("hue", false);
        this.speed = (float) params.getDouble("f").orElse(0.0);
        this.span = (float) params.getDouble("sp").orElse(20.0);
        this.cyclic = !params.getBoolOr("uni", false);
    }

    @Override
    public void apply(EffectSettings settings) {
        float tIndex = span > 0.0F ? ((settings.index % span) + span) % span / span : 0.0F;
        float tTime = speed != 0.0F ? (float) ((Util.getMillis() * 0.001) * speed % 1.0) : 0.0F;
        float t = ((tIndex + tTime) % 1.0F + 1.0F) % 1.0F;
        if (cyclic) {
            t = (t * 2.0F) % 2.0F;
            if (t > 1.0F) {
                t = 2.0F - t;
            }
        }

        float[] rgb;
        if (useHsv) {
            float[] hsv1 = rgbToHsv(fromRgb);
            float[] hsv2 = rgbToHsv(toRgb);
            float h = lerpHue(hsv1[0], hsv2[0], t);
            float s = lerp(hsv1[1], hsv2[1], t);
            float v = lerp(hsv1[2], hsv2[2], t);
            rgb = hsvToRgb(h, s, v);
        } else {
            rgb = new float[]{
                    lerp(fromRgb[0], toRgb[0], t),
                    lerp(fromRgb[1], toRgb[1], t),
                    lerp(fromRgb[2], toRgb[2], t)
            };
        }

        float dim = settings.isShadow ? 0.25F : 1.0F;
        settings.r = rgb[0] * dim;
        settings.g = rgb[1] * dim;
        settings.b = rgb[2] * dim;
    }

    @Override
    public String getName() {
        return "grad";
    }

    @Override
    public boolean isColorful() {
        return true;
    }

    private static float[] rgbToHsv(float[] rgb) {
        float r = rgb[0], g = rgb[1], b = rgb[2];
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float d = max - min;
        float s = max == 0.0F ? 0.0F : d / max;
        float h;
        if (d == 0.0F) {
            h = 0.0F;
        } else if (max == r) {
            h = (g - b) / d + (g < b ? 6.0F : 0.0F);
        } else if (max == g) {
            h = (b - r) / d + 2.0F;
        } else {
            h = (r - g) / d + 4.0F;
        }
        return new float[]{h / 6.0F, s, max};
    }

    private static float[] hsvToRgb(float h, float s, float v) {
        int i = (int) (h * 6.0F);
        float f = h * 6.0F - i;
        float p = v * (1.0F - s);
        float q = v * (1.0F - f * s);
        float t = v * (1.0F - (1.0F - f) * s);
        return switch (Math.floorMod(i, 6)) {
            case 0 -> new float[]{v, t, p};
            case 1 -> new float[]{q, v, p};
            case 2 -> new float[]{p, v, t};
            case 3 -> new float[]{p, q, v};
            case 4 -> new float[]{t, p, v};
            default -> new float[]{v, p, q};
        };
    }

    private static float lerpHue(float a, float b, float t) {
        float diff = (b - a + 1.0F) % 1.0F;
        if (diff > 0.5F) {
            diff -= 1.0F;
        }
        return (a + diff * t + 1.0F) % 1.0F;
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }
}
