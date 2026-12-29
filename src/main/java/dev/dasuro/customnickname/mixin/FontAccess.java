package dev.dasuro.customnickname.mixin;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.network.chat.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Font.class)
public interface FontAccess {
    @Invoker("getGlyph")
    BakedGlyph customnickname$getGlyph(int codepoint, Style style);

    @Accessor("provider")
    Font.Provider customnickname$getProvider();
}
