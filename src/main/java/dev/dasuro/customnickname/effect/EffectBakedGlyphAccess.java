package dev.dasuro.customnickname.effect;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4fc;

/**
 * Duck interface implemented on {@code BakedSheetGlyph} to support vertically masked rendering (used by Glitch).
 */
public interface EffectBakedGlyphAccess {
    void customnickname$renderMasked(float x, float y, int color, boolean bold, boolean italic, float maskTop, float maskBottom, Matrix4fc pose, VertexConsumer buffer, int packedLightCoords);
}
