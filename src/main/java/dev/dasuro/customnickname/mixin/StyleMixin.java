package dev.dasuro.customnickname.mixin;

import com.google.common.collect.ImmutableList;
import dev.dasuro.customnickname.effect.Effect;
import dev.dasuro.customnickname.effect.EffectStyleAccess;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Objects;

@Mixin(Style.class)
public class StyleMixin implements EffectStyleAccess {
    @Shadow @Final private TextColor color;
    @Shadow @Final private Integer shadowColor;
    @Shadow @Final private Boolean bold;
    @Shadow @Final private Boolean italic;
    @Shadow @Final private Boolean underlined;
    @Shadow @Final private Boolean strikethrough;
    @Shadow @Final private Boolean obfuscated;
    @Shadow @Final private ClickEvent clickEvent;
    @Shadow @Final private HoverEvent hoverEvent;
    @Shadow @Final private String insertion;
    @Shadow @Final private FontDescription font;

    @Unique
    private ImmutableList<Effect> customnickname$effects = ImmutableList.of();

    @Override
    public ImmutableList<Effect> customnickname$getEffects() {
        return customnickname$effects;
    }

    @Override
    public void customnickname$setEffects(ImmutableList<Effect> effects) {
        this.customnickname$effects = effects != null ? effects : ImmutableList.of();
    }

    @Override
    public Style customnickname$withEffects(ImmutableList<Effect> effects) {
        ImmutableList<Effect> normalized = effects != null ? effects : ImmutableList.of();
        if (Objects.equals(this.customnickname$effects, normalized)) {
            return (Style) (Object) this;
        }
        Style copy = StyleAccessor.customnickname$create(
                color,
                shadowColor,
                bold,
                italic,
                underlined,
                strikethrough,
                obfuscated,
                clickEvent,
                hoverEvent,
                insertion,
                font
        );
        EffectStyleAccess.of(copy).customnickname$setEffects(normalized);
        return copy;
    }

    @Inject(
            method = {
                    "withColor(Lnet/minecraft/network/chat/TextColor;)Lnet/minecraft/network/chat/Style;",
                    "withColor(Lnet/minecraft/ChatFormatting;)Lnet/minecraft/network/chat/Style;",
                    "withColor(I)Lnet/minecraft/network/chat/Style;",
                    "withShadowColor(I)Lnet/minecraft/network/chat/Style;",
                    "withoutShadow()Lnet/minecraft/network/chat/Style;",
                    "withBold(Ljava/lang/Boolean;)Lnet/minecraft/network/chat/Style;",
                    "withItalic(Ljava/lang/Boolean;)Lnet/minecraft/network/chat/Style;",
                    "withUnderlined(Ljava/lang/Boolean;)Lnet/minecraft/network/chat/Style;",
                    "withStrikethrough(Ljava/lang/Boolean;)Lnet/minecraft/network/chat/Style;",
                    "withObfuscated(Ljava/lang/Boolean;)Lnet/minecraft/network/chat/Style;",
                    "withClickEvent(Lnet/minecraft/network/chat/ClickEvent;)Lnet/minecraft/network/chat/Style;",
                    "withHoverEvent(Lnet/minecraft/network/chat/HoverEvent;)Lnet/minecraft/network/chat/Style;",
                    "withInsertion(Ljava/lang/String;)Lnet/minecraft/network/chat/Style;",
                    "withFont(Lnet/minecraft/network/chat/FontDescription;)Lnet/minecraft/network/chat/Style;",
                    "applyFormat(Lnet/minecraft/ChatFormatting;)Lnet/minecraft/network/chat/Style;",
                    "applyLegacyFormat(Lnet/minecraft/ChatFormatting;)Lnet/minecraft/network/chat/Style;",
                    "applyFormats([Lnet/minecraft/ChatFormatting;)Lnet/minecraft/network/chat/Style;"
            },
            at = @At("RETURN")
    )
    private void customnickname$copyEffects(CallbackInfoReturnable<Style> cir) {
        Style self = (Style) (Object) this;
        Style result = cir.getReturnValue();
        if (result == null || self == result || result == Style.EMPTY) {
            return;
        }
        if (customnickname$effects.isEmpty()) {
            return;
        }
        EffectStyleAccess.of(result).customnickname$setEffects(customnickname$effects);
    }

    @Inject(method = "applyTo(Lnet/minecraft/network/chat/Style;)Lnet/minecraft/network/chat/Style;", at = @At("RETURN"))
    private void customnickname$applyToEffects(Style parent, CallbackInfoReturnable<Style> cir) {
        Style self = (Style) (Object) this;
        Style result = cir.getReturnValue();
        if (result == null || self == result || parent == result || result == Style.EMPTY) {
            return;
        }
        ImmutableList<Effect> selfEffects = customnickname$effects;
        ImmutableList<Effect> parentEffects = parent != null
                ? EffectStyleAccess.of(parent).customnickname$getEffects()
                : ImmutableList.of();
        if (selfEffects.isEmpty() && parentEffects.isEmpty()) {
            return;
        }
        EffectStyleAccess.of(result).customnickname$setEffects(selfEffects.isEmpty() ? parentEffects : selfEffects);
    }

    @Inject(method = "equals", at = @At("HEAD"), cancellable = true)
    private void customnickname$equalsEffects(Object obj, CallbackInfoReturnable<Boolean> cir) {
        if (this != obj && obj instanceof EffectStyleAccess other) {
            if (!Objects.equals(this.customnickname$effects, other.customnickname$getEffects())) {
                cir.setReturnValue(false);
            }
        }
    }

    @Inject(method = "hashCode", at = @At("RETURN"), cancellable = true)
    private void customnickname$hashCodeEffects(CallbackInfoReturnable<Integer> cir) {
        if (!customnickname$effects.isEmpty()) {
            cir.setReturnValue(31 * cir.getReturnValue() + customnickname$effects.hashCode());
        }
    }
}
