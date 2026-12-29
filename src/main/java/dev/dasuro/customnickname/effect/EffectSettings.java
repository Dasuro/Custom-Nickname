package dev.dasuro.customnickname.effect;

import java.util.List;

/**
 * Per-glyph mutable transform and color state passed through all active {@link Effect}s.
 */
public final class EffectSettings {
    public int codepoint;
    public final int index;
    public final boolean isShadow;
    public float x;
    public float y;
    public float r;
    public float g;
    public float b;
    public float a;
    public float scale = 1.0F;
    public float pendRad;
    public float rot;
    public float maskTop;
    public float maskBottom;
    public List<EffectSettings> siblings = List.of();
    public float shadowOffset;

    public EffectSettings(int codepoint, int index, boolean isShadow) {
        this.codepoint = codepoint;
        this.index = index;
        this.isShadow = isShadow;
    }

    public EffectSettings copy() {
        EffectSettings copy = new EffectSettings(codepoint, index, isShadow);
        copy.x = x;
        copy.y = y;
        copy.r = r;
        copy.g = g;
        copy.b = b;
        copy.a = a;
        copy.scale = scale;
        copy.pendRad = pendRad;
        copy.rot = rot;
        copy.maskTop = maskTop;
        copy.maskBottom = maskBottom;
        copy.siblings = siblings;
        copy.shadowOffset = shadowOffset;
        return copy;
    }
}
