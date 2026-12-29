package dev.dasuro.customnickname.effect;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec2;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Provides a shuffled ring of unit direction vectors for shake/wiggle effects.
 */
public final class EffectRandom {
    private static final Vec2[] DIRECTIONS;

    static {
        int count = 30;
        List<Vec2> dirs = new ArrayList<>(count);
        float step = (float) (Math.PI * 2.0 / count);
        for (int i = 0; i < count; i++) {
            float rad = step * i;
            dirs.add(new Vec2(Mth.cos(rad), Mth.sin(rad)));
        }
        Collections.shuffle(dirs, new Random(0xC057A11BL));
        DIRECTIONS = dirs.toArray(Vec2[]::new);
    }

    private EffectRandom() {
    }

    public static Vec2 getRandomDirection(int seed) {
        return DIRECTIONS[Math.floorMod(seed, DIRECTIONS.length)];
    }
}
