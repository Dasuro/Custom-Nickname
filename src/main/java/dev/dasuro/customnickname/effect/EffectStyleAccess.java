package dev.dasuro.customnickname.effect;

import com.google.common.collect.ImmutableList;
import net.minecraft.network.chat.Style;

/**
 * Duck interface implemented on {@link Style} via mixin to carry active text effects.
 */
public interface EffectStyleAccess {
    static EffectStyleAccess of(Style style) {
        return (EffectStyleAccess) (Object) style;
    }

    ImmutableList<Effect> customnickname$getEffects();

    void customnickname$setEffects(ImmutableList<Effect> effects);

    /**
     * Returns a copy of this style carrying the given effects without mutating {@link Style#EMPTY}
     * or altering any vanilla formatting field.
     */
    Style customnickname$withEffects(ImmutableList<Effect> effects);
}
