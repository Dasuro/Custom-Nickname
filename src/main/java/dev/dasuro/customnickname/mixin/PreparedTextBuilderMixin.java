package dev.dasuro.customnickname.mixin;

import com.google.common.collect.ImmutableList;
import com.mojang.blaze3d.font.GlyphInfo;
import dev.dasuro.customnickname.effect.Effect;
import dev.dasuro.customnickname.effect.EffectGlyphRenderable;
import dev.dasuro.customnickname.effect.EffectSettings;
import dev.dasuro.customnickname.effect.EffectStyleAccess;
import dev.dasuro.customnickname.effect.impl.NeonEffect;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.EmptyArea;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.ARGB;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

@Mixin(targets = "net.minecraft.client.gui.Font$PreparedTextBuilder")
public abstract class PreparedTextBuilderMixin {
    @Shadow
    @Final
    private Font this$0;
    @Shadow
    @Final
    private boolean drawShadow;
    @Shadow
    @Final
    private boolean includeEmpty;
    @Shadow
    private float x;
    @Shadow
    private float y;

    @Shadow
    private int getTextColor(TextColor textColor) {
        throw new AssertionError();
    }

    @Shadow
    private int getShadowColor(Style style, int textColor) {
        throw new AssertionError();
    }

    @Shadow
    private void addGlyph(TextRenderable.Styled glyph) {
        throw new AssertionError();
    }

    @Shadow
    private void addEffect(TextRenderable effect) {
        throw new AssertionError();
    }

    @Shadow
    private void addEmptyGlyph(EmptyArea emptyArea) {
        throw new AssertionError();
    }

    @Shadow
    private void markBackground(float x, float y, float advance) {
        throw new AssertionError();
    }

    /**
     * Tracks the true visual glyph index across sibling literals, because
     * {@code StringDecomposer.iterateFormatted(FormattedText, ...)} resets {@code position}
     * to 0 for each component sibling (which breaks gradients/rainbow/waves on colored names).
     */
    @Unique
    private int customnickname$charIndex = 0;

    @Inject(method = "accept(ILnet/minecraft/network/chat/Style;I)Z", at = @At("HEAD"), cancellable = true)
    private void customnickname$acceptWithEffects(int position, Style style, int codepoint, CallbackInfoReturnable<Boolean> cir) {
        int visualIndex = this.customnickname$charIndex++;
        ImmutableList<Effect> effects = EffectStyleAccess.of(style).customnickname$getEffects();
        if (effects.isEmpty()) {
            return;
        }

        FontAccess font = (FontAccess) this$0;
        BakedGlyph glyph = font.customnickname$getGlyph(codepoint, style);
        GlyphInfo glyphInfo = glyph.info();
        int textColor = this.getTextColor(style.getColor());
        int shadowColor = this.getShadowColor(style, textColor);
        boolean bold = style.isBold();
        float advance = glyphInfo.getAdvance(bold);
        float boldOffset = bold ? glyphInfo.getBoldOffset() : 0.0F;
        float shadowOffset = this.drawShadow ? glyphInfo.getShadowOffset() : 0.0F;

        if (shadowColor != 0 && ARGB.alpha(shadowColor) != 0) {
            customnickname$addPass(
                    codepoint,
                    style,
                    effects,
                    glyph,
                    this.x + shadowOffset,
                    this.y + shadowOffset,
                    shadowColor,
                    true,
                    visualIndex,
                    advance,
                    boldOffset,
                    shadowOffset
            );
        }

        customnickname$addPass(
                codepoint,
                style,
                effects,
                glyph,
                this.x,
                this.y,
                textColor,
                false,
                visualIndex,
                advance,
                boldOffset,
                shadowOffset
        );

        float effectX0 = position == 0 ? this.x - 1.0F : this.x;
        if (style.isUnderlined()) {
            this.addEffect(font.customnickname$getProvider()
                    .effect()
                    .createEffect(effectX0, this.y + 9.0F - 1.0F, this.x + advance, this.y + 9.0F, 0.01F, textColor, shadowColor, shadowOffset));
        }
        if (style.isStrikethrough()) {
            this.addEffect(font.customnickname$getProvider()
                    .effect()
                    .createEffect(effectX0, this.y + 4.5F - 1.0F, this.x + advance, this.y + 4.5F, 0.01F, textColor, shadowColor, shadowOffset));
        }

        this.markBackground(this.x, this.y, advance);
        this.x += advance;
        cir.setReturnValue(true);
    }

    @Unique
    private void customnickname$addPass(
            int codepoint,
            Style style,
            ImmutableList<Effect> effects,
            BakedGlyph glyph,
            float x,
            float y,
            int color,
            boolean isShadow,
            int index,
            float advance,
            float boldOffset,
            float shadowOffset
    ) {
        EffectSettings settings = new EffectSettings(codepoint, index, isShadow);
        settings.x = x;
        settings.y = y;
        settings.r = ARGB.redFloat(color);
        settings.g = ARGB.greenFloat(color);
        settings.b = ARGB.blueFloat(color);
        settings.a = ARGB.alphaFloat(color);
        settings.shadowOffset = shadowOffset;
        List<EffectSettings> siblings = new ArrayList<>(1);
        siblings.add(settings);
        settings.siblings = siblings;

        for (int i = effects.size() - 1; i >= 0; i--) {
            Effect effect = effects.get(i);
            int size = siblings.size();
            for (int j = 0; j < size; j++) {
                effect.apply(siblings.get(j));
            }
        }

        NeonEffect neon = null;
        for (Effect effect : effects) {
            if (effect instanceof NeonEffect neonEffect) {
                neon = neonEffect;
            }
        }

        boolean bold = style.isBold();
        boolean italic = style.isItalic();
        float pivotX = advance / 2.0F;

        for (EffectSettings sibling : siblings) {
            if (sibling.a <= 0.0F) {
                continue;
            }
            int argb = ARGB.colorFromFloat(
                    Math.clamp(sibling.a, 0.0F, 1.0F),
                    Math.clamp(sibling.r, 0.0F, 1.0F),
                    Math.clamp(sibling.g, 0.0F, 1.0F),
                    Math.clamp(sibling.b, 0.0F, 1.0F)
            );
            TextRenderable.Styled delegate = glyph.createGlyph(sibling.x, sibling.y, argb, 0, style, boldOffset, 0.0F);
            if (delegate == null) {
                if (!isShadow && includeEmpty) {
                    this.addEmptyGlyph(new EmptyArea(this.x, this.y, advance, 7.0F, 9.0F, style));
                }
                continue;
            }

            TextRenderable.Styled neonDelegate = null;
            if (neon != null && !isShadow) {
                int neonColor = ARGB.colorFromFloat(
                        Math.clamp(sibling.a * neon.alphaMul, 0.0F, 1.0F),
                        Math.clamp(sibling.r, 0.0F, 1.0F),
                        Math.clamp(sibling.g, 0.0F, 1.0F),
                        Math.clamp(sibling.b, 0.0F, 1.0F)
                );
                neonDelegate = glyph.createGlyph(sibling.x, sibling.y, neonColor, 0, style, boldOffset, 0.0F);
            }

            this.addGlyph(new EffectGlyphRenderable(
                    delegate,
                    neonDelegate,
                    glyph,
                    neon,
                    sibling,
                    argb,
                    bold,
                    italic,
                    pivotX,
                    isShadow ? 0.0F : Font.SHADOW_DEPTH,
                    style
            ));
        }
    }
}
