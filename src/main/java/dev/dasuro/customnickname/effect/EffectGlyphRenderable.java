package dev.dasuro.customnickname.effect;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.dasuro.customnickname.effect.impl.NeonEffect;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.network.chat.Style;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/**
 * A {@link TextRenderable.Styled} wrapper applying rotation, pendulum swing, scaling,
 * neon outline passes, and vertical masking for a single {@link EffectSettings} layer.
 */
public final class EffectGlyphRenderable implements TextRenderable.Styled {
    private final TextRenderable.Styled delegate;
    private final TextRenderable.Styled neonDelegate;
    private final BakedGlyph glyph;
    private final NeonEffect neon;
    private final EffectSettings settings;
    private final int color;
    private final boolean bold;
    private final boolean italic;
    private final float pivotX;
    private final float depth;
    private final Style style;

    public EffectGlyphRenderable(
            TextRenderable.Styled delegate,
            TextRenderable.Styled neonDelegate,
            BakedGlyph glyph,
            NeonEffect neon,
            EffectSettings settings,
            int color,
            boolean bold,
            boolean italic,
            float pivotX,
            float depth,
            Style style
    ) {
        this.delegate = delegate;
        this.neonDelegate = neonDelegate;
        this.glyph = glyph;
        this.neon = neon;
        this.settings = settings;
        this.color = color;
        this.bold = bold;
        this.italic = italic;
        this.pivotX = pivotX;
        this.depth = depth;
        this.style = style;
    }

    @Override
    public Style style() {
        return style;
    }

    @Override
    public void render(Matrix4fc pose, VertexConsumer buffer, int packedLightCoords, boolean flat) {
        Matrix4fc matrix = pose;
        if (settings.rot != 0.0F) {
            matrix = rotated(pose, settings.rot, settings.x + pivotX, settings.y + 4.5F);
        } else if (settings.pendRad != 0.0F) {
            matrix = rotated(pose, settings.pendRad, settings.x + pivotX, settings.y);
        }
        if (settings.scale != 1.0F) {
            matrix = scaled(matrix, settings.scale, settings.x + pivotX, settings.y + 4.5F);
        }
        if (depth != 0.0F && !flat) {
            matrix = new Matrix4f(matrix).translate(0.0F, 0.0F, depth);
        }

        if (neon != null && neonDelegate != null) {
            for (int i = 0; i < neon.passes; i++) {
                float angle = (float) (Math.PI * 2.0 * i / neon.passes);
                float dx = (float) Math.cos(angle) * neon.radius;
                float dy = (float) Math.sin(angle) * neon.radius;
                Matrix4f offset = new Matrix4f(matrix).translate(dx, dy, 0.0F);
                neonDelegate.render(offset, buffer, packedLightCoords, flat);
            }
        }

        if ((settings.maskTop != 0.0F || settings.maskBottom != 0.0F) && glyph instanceof EffectBakedGlyphAccess bakedGlyph) {
            bakedGlyph.customnickname$renderMasked(
                    settings.x,
                    settings.y,
                    color,
                    bold,
                    italic,
                    settings.maskTop,
                    settings.maskBottom,
                    matrix,
                    buffer,
                    packedLightCoords
            );
        } else {
            delegate.render(matrix, buffer, packedLightCoords, flat);
        }
    }

    private static Matrix4f rotated(Matrix4fc pose, float rad, float pivotX, float pivotY) {
        Matrix4f matrix = new Matrix4f(pose);
        matrix.translate(pivotX, pivotY, 0.0F);
        matrix.rotateZ(rad);
        matrix.translate(-pivotX, -pivotY, 0.0F);
        return matrix;
    }

    private static Matrix4f scaled(Matrix4fc pose, float scale, float pivotX, float pivotY) {
        Matrix4f matrix = new Matrix4f(pose);
        matrix.translate(pivotX, pivotY, 0.0F);
        matrix.scale(scale, scale, 1.0F);
        matrix.translate(-pivotX, -pivotY, 0.0F);
        return matrix;
    }

    @Override
    public RenderType renderType(Font.DisplayMode displayMode) {
        return delegate.renderType(displayMode);
    }

    @Override
    public GpuTextureView textureView() {
        return delegate.textureView();
    }

    @Override
    public GuiPipeline guiPipeline() {
        return delegate.guiPipeline();
    }

    @Override
    public float left() {
        return delegate.left();
    }

    @Override
    public float top() {
        return delegate.top();
    }

    @Override
    public float right() {
        return delegate.right();
    }

    @Override
    public float bottom() {
        return delegate.bottom();
    }

    @Override
    public float activeRight() {
        return delegate.activeRight();
    }
}
