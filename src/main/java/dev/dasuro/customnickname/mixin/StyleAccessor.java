package dev.dasuro.customnickname.mixin;

import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Style.class)
public interface StyleAccessor {
    @Invoker("<init>")
    static Style customnickname$create(
            TextColor color,
            Integer shadowColor,
            Boolean bold,
            Boolean italic,
            Boolean underlined,
            Boolean strikethrough,
            Boolean obfuscated,
            ClickEvent clickEvent,
            HoverEvent hoverEvent,
            String insertion,
            FontDescription font
    ) {
        throw new AssertionError();
    }
}
