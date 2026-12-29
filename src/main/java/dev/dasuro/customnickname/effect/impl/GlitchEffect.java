/*
 * Portions of this file are derived from TextAnimator, https://github.com/Snownee/TextAnimator.
 * Copyright 2023 Snownee
 *
 * Apache-2.0 applies to the code derived from GlitchEffect.java.
 * See LICENSE-APACHE-2.0 for the full license text.
 *
 * This file was modified for CustomNickname.
 */
package dev.dasuro.customnickname.effect.impl;

import dev.dasuro.customnickname.effect.BaseEffect;
import dev.dasuro.customnickname.effect.EffectParams;
import dev.dasuro.customnickname.effect.EffectSettings;
import net.minecraft.util.Util;

import java.util.Random;

public class GlitchEffect extends BaseEffect {
    private final float frequency;
    private final float jitterChance;
    private final float blinkChance;
    private final float shiftChance;

    public GlitchEffect(EffectParams params) {
        super(params);
        this.frequency = (float) params.getDouble("f").orElse(1.0);
        this.jitterChance = (float) params.getDouble("j").orElse(0.015);
        this.blinkChance = (float) params.getDouble("b").orElse(0.003);
        this.shiftChance = (float) params.getDouble("s").orElse(0.08);
    }

    @Override
    public void apply(EffectSettings settings) {
        double time = Util.getMillis() * 0.025 * frequency;
        int pulse = (int) time % 3;

        Random random = new Random(settings.index + settings.codepoint + (long) (time * 1000));
        random.nextFloat();

        if (pulse == 1 && random.nextFloat() < jitterChance) {
            settings.x += (random.nextFloat() - 0.5F) * 8.0F;
            settings.y += (random.nextFloat() - 0.5F) * 4.0F;
        }

        if (random.nextFloat() < blinkChance) {
            settings.a *= random.nextFloat() < 0.3 ? 0.0F : 0.3F;
        }

        double sliceTime = time * 2.0;
        Random random2 = new Random((long) sliceTime * 1000L + settings.index * 31L + Float.floatToIntBits(shiftChance));
        if (random2.nextFloat() < shiftChance) {
            if (settings.isShadow) {
                settings.siblings.add(settings.copy());
                settings.x -= settings.shadowOffset;
                settings.y -= settings.shadowOffset;
            }
            float mask = 0.5F + (random2.nextFloat() - 0.5F) * 0.5F;
            float offset = 0.75F + random2.nextFloat() * 0.75F;
            if (random2.nextBoolean()) {
                offset = -offset;
            }
            EffectSettings copy = settings.copy();
            copy.x += offset;
            copy.a *= Math.min(1.0F, 0.5F + random2.nextFloat());
            if (copy.isShadow) {
                copy.y -= 1.0F;
                copy.r = copy.r > 0.5F ? copy.r - 0.5F : copy.r + 0.5F;
                copy.g *= 0.2F;
                copy.b *= 0.2F;
            }
            copy.maskBottom = mask;
            settings.siblings.add(copy);

            settings.maskTop = 1.0F - mask;
            settings.x -= offset;
            settings.a *= Math.min(1.0F, 0.5F + random2.nextFloat());
            if (settings.isShadow) {
                settings.y += 1.0F;
                settings.r *= 0.2F;
                settings.g = settings.g > 0.5F ? settings.g - 0.5F : settings.g + 0.5F;
                settings.b = settings.b > 0.5F ? settings.b - 0.5F : settings.b + 0.5F;
            }
        }
    }

    @Override
    public String getName() {
        return "glitch";
    }
}
