package dev.dasuro.customnickname.util;

import com.google.common.collect.ImmutableList;
import dev.dasuro.customnickname.config.NickEntry;
import dev.dasuro.customnickname.effect.Effect;
import dev.dasuro.customnickname.effect.EffectFactory;
import dev.dasuro.customnickname.effect.EffectParams;
import dev.dasuro.customnickname.effect.EffectStyleAccess;
import dev.dasuro.customnickname.effect.impl.RainbowEffect;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.contents.ObjectContents;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ColorParser {

    /** Matches hex color codes, legacy & codes, and candidate <effect ...> / </effect> tags. */
    private static final Pattern TOKEN_PATTERN = Pattern.compile(
            "&#([0-9A-Fa-f]{6})|&([0-9a-fk-orA-FK-OR])|<(/?)([^<>]+)>"
    );

    /** Matches only actual color codes: hex &#RRGGBB or legacy &0-9, &a-f (no formatting codes). */
    private static final Pattern ACTUAL_COLOR_PATTERN = Pattern.compile(
            "&#[0-9A-Fa-f]{6}|&[0-9a-fA-F]"
    );

    /** Matches only formatting codes: &l, &o, &n, &m, &k, &r (case-insensitive). */
    private static final Pattern FORMATTING_ONLY_PATTERN = Pattern.compile(
            "&[k-orK-OR]"
    );

    /** Matches candidate effect tags like {@code <wave a=2>} or {@code </wave>}. */
    private static final Pattern TAG_PATTERN = Pattern.compile(
            "<(/?)([^<>]+)>"
    );

    /** Matches a trailing, incomplete hex color introducer that can happen while typing/pasting. */
    private static final Pattern TRAILING_INCOMPLETE_HEX = Pattern.compile(
            "&#[0-9A-Fa-f]{0,5}$"
    );

    /**
     * A single visible character together with its style.
     * For rainbow parsing this style contains only formatting and effects.
     * For extracted server text it contains the full effective style.
     */
    private record StyledChar(String character, Style style) {
    }

    public static MutableComponent buildNick(NickEntry nick, MutableComponent serverOriginal) {
        if (nick == null) return Component.empty();

        String nickname = nick.nickname;
        if (nickname == null) nickname = "";

        boolean useConfiguredColorEffect = nick.rainbow || nick.hasEffect("grad");
        MutableComponent base;
        if (useConfiguredColorEffect) {
            List<StyledChar> chars = parseToStyledChars(nickname);
            base = buildFromStyledChars(chars);
        } else if (hasActualColorCodes(nickname)) {
            base = parse(nickname);
        } else if (hasFormattingOnlyCodes(nickname) || hasEffectTags(nickname)) {
            base = parseWithOriginalColor(nickname, serverOriginal);
        } else {
            base = applyOriginalStyle(nickname, serverOriginal);
        }

        if (nick.hasAnyConfiguredEffect()) {
            Effect colorEffect = buildConfiguredColorEffect(nick);
            List<Effect> motionEffects = buildConfiguredMotionEffects(nick);

            if (colorEffect != null || !motionEffects.isEmpty()) {
                base = applyConfiguredEffects(base, colorEffect, motionEffects);
            }
        }

        // Bake a fallback RGB TextColor for colorful effects (rainbow/grad) so renderers
        // that strip custom Style fields (e.g. LabyMod) still display colors instead of white.
        base = bakeColorfulFallbackColors(base);

        return inheritNameInteraction(base, serverOriginal);
    }

    public static MutableComponent parse(String input) {
        if (input == null || input.isEmpty()) return Component.empty();

        input = TRAILING_INCOMPLETE_HEX.matcher(input).replaceAll("");

        MutableComponent result = Component.empty();
        Matcher matcher = TOKEN_PATTERN.matcher(input);
        int lastEnd = 0;
        Style currentStyle = Style.EMPTY;
        List<Effect> effectStack = new ArrayList<>();

        while (matcher.find()) {
            if (matcher.start() > lastEnd) {
                result.append(
                        Component.literal(input.substring(lastEnd, matcher.start()))
                                .setStyle(currentStyle)
                );
            }

            if (matcher.group(1) != null) {
                int rgb = Integer.parseInt(matcher.group(1), 16);
                currentStyle = currentStyle.withColor(TextColor.fromRgb(rgb));
            } else if (matcher.group(2) != null) {
                char code = Character.toLowerCase(matcher.group(2).charAt(0));
                currentStyle = applyLegacy(currentStyle, code);
                if (code == 'r' && !effectStack.isEmpty()) {
                    currentStyle = withEffects(currentStyle, ImmutableList.copyOf(effectStack));
                }
            } else {
                boolean isClosing = "/".equals(matcher.group(3));
                String tagContent = matcher.group(4);
                if (handleEffectTag(isClosing, tagContent, effectStack)) {
                    currentStyle = withEffects(currentStyle, ImmutableList.copyOf(effectStack));
                } else {
                    result.append(
                            Component.literal(matcher.group(0))
                                    .setStyle(currentStyle)
                    );
                }
            }

            lastEnd = matcher.end();
        }

        if (lastEnd < input.length()) {
            result.append(
                    Component.literal(input.substring(lastEnd))
                            .setStyle(currentStyle)
            );
        }

        return result;
    }

    private static MutableComponent inheritNameInteraction(
            MutableComponent nickname,
            Component originalName
    ) {
        Style source = null;

        for (StyledChar character : extractStyledChars(originalName)) {
            Style style = character.style();
            if (style.getClickEvent() == null) {
                continue;
            }

            if (source == null) {
                source = style;
            } else if (!source.getClickEvent().equals(style.getClickEvent())) {
                // Do not turn different commands into one clickable area.
                return nickname;
            }
        }

        if (source == null) {
            return nickname;
        }

        Style interaction = Style.EMPTY
                .withClickEvent(source.getClickEvent())
                .withHoverEvent(source.getHoverEvent())
                .withInsertion(source.getInsertion());

        return Component.empty().setStyle(interaction).append(nickname);
    }

    /**
     * Parses formatting codes and inline effect tags from the nickname and returns one
     * StyledChar per visible character. Color codes are ignored because rainbow or
     * server-color fallback provides the color; formatting codes and effects are preserved.
     */
    private static List<StyledChar> parseToStyledChars(String input) {
        List<StyledChar> result = new ArrayList<>();
        if (input == null || input.isEmpty()) return result;

        input = TRAILING_INCOMPLETE_HEX.matcher(input).replaceAll("");

        Matcher matcher = TOKEN_PATTERN.matcher(input);
        int lastEnd = 0;
        Style formatting = Style.EMPTY;
        List<Effect> effectStack = new ArrayList<>();

        while (matcher.find()) {
            if (matcher.start() > lastEnd) {
                appendCodePointChars(input.substring(lastEnd, matcher.start()), formatting, result);
            }

            if (matcher.group(1) != null) {
                // Hex color ignored here (provided by rainbow or server original).
            } else if (matcher.group(2) != null) {
                char code = Character.toLowerCase(matcher.group(2).charAt(0));
                if (code == 'r') {
                    formatting = withEffects(Style.EMPTY, ImmutableList.copyOf(effectStack));
                } else if (isFormattingCode(code)) {
                    formatting = applyFormattingOnly(formatting, code);
                }
            } else {
                boolean isClosing = "/".equals(matcher.group(3));
                String tagContent = matcher.group(4);
                if (handleEffectTag(isClosing, tagContent, effectStack)) {
                    formatting = withEffects(formatting, ImmutableList.copyOf(effectStack));
                } else {
                    appendCodePointChars(matcher.group(0), formatting, result);
                }
            }

            lastEnd = matcher.end();
        }

        if (lastEnd < input.length()) {
            appendCodePointChars(input.substring(lastEnd), formatting, result);
        }

        return result;
    }

    private static MutableComponent buildFromStyledChars(List<StyledChar> chars) {
        MutableComponent result = Component.empty();
        if (chars == null || chars.isEmpty()) return result;

        for (StyledChar sc : chars) {
            Style style = sc.style() != null ? sc.style() : Style.EMPTY;
            result.append(Component.literal(sc.character()).setStyle(style));
        }

        return result;
    }

    private static Effect buildConfiguredColorEffect(NickEntry nick) {
        if (nick.rainbow) {
            float speed = nick.rainbowSpeed > 0.0f ? nick.rainbowSpeed : 1.0f;
            return RainbowEffect.legacyWave(speed);
        }
        if (nick.hasEffect("grad")) {
            float speed = nick.effectSpeed > 0.0f ? nick.effectSpeed : 1.0f;
            String from = NickEntry.normalizeHex(nick.gradientFrom, NickEntry.DEFAULT_GRADIENT_FROM);
            String to = NickEntry.normalizeHex(nick.gradientTo, NickEntry.DEFAULT_GRADIENT_TO);
            Map<String, Object> params = new LinkedHashMap<>();
            params.put("from", from);
            params.put("to", to);
            params.put("hue", Boolean.TRUE);
            params.put("f", (double) (speed * 0.5f));
            params.put("sp", 16.0);
            return EffectFactory.create("grad", new EffectParams(params));
        }
        return null;
    }

    private static List<Effect> buildConfiguredMotionEffects(NickEntry nick) {
        if (nick.effects == null || nick.effects.isEmpty()) {
            return List.of();
        }
        float speed = nick.effectSpeed > 0.0f ? nick.effectSpeed : 1.0f;
        float intensity = nick.effectIntensity > 0.0f ? nick.effectIntensity : 1.0f;
        List<Effect> result = new ArrayList<>(nick.effects.size());

        for (String rawName : nick.effects) {
            String name = EffectFactory.resolveCanonicalName(rawName);
            if (name == null || "rainb".equals(name) || "grad".equals(name)) {
                continue;
            }
            result.add(createConfiguredEffect(name, speed, intensity));
        }
        return result;
    }

    private static Effect createConfiguredEffect(String canonicalName, float speed, float intensity) {
        Map<String, Object> p = new LinkedHashMap<>();
        switch (canonicalName) {
            case "wave", "bounce" -> {
                p.put("a", (double) intensity);
                p.put("f", (double) speed);
                p.put("w", 1.0);
            }
            case "shake", "turb" -> {
                p.put("a", (double) intensity);
                p.put("f", (double) speed);
            }
            case "wiggle" -> {
                p.put("a", (double) intensity);
                p.put("f", (double) speed);
                p.put("w", 1.0);
            }
            case "fade" -> {
                p.put("a", (double) Math.clamp(1.0f - 0.7f * intensity, 0.05f, 0.9f));
                p.put("f", (double) speed);
                p.put("w", 0.3);
            }
            case "pulse" -> {
                p.put("base", (double) Math.clamp(1.0f - 0.25f * intensity, 0.2f, 0.9f));
                p.put("a", (double) intensity);
                p.put("f", (double) speed);
                p.put("w", 0.3);
            }
            case "swing" -> {
                p.put("a", (double) intensity);
                p.put("f", (double) speed);
                p.put("w", 0.4);
            }
            case "pend" -> {
                p.put("f", (double) speed);
                p.put("a", (double) (20.0f * intensity));
                p.put("r", 0.0);
            }
            case "glitch" -> {
                p.put("f", (double) speed);
                p.put("j", (double) (0.015f * intensity));
                p.put("b", (double) (0.003f * intensity));
                p.put("s", (double) (0.08f * intensity));
            }
            case "neon" -> {
                p.put("p", 8.0);
                p.put("r", (double) Math.clamp(1.5f * intensity, 0.5f, 4.0f));
                p.put("a", (double) Math.clamp(0.12f * intensity, 0.04f, 0.35f));
            }
            case "shadow" -> {
                p.put("x", (double) (0.5f * intensity));
                p.put("y", (double) (0.5f * intensity));
                p.put("c", "000000");
                p.put("a", 0.9);
            }
            default -> {
            }
        }
        return EffectFactory.create(canonicalName, new EffectParams(p));
    }

    private static MutableComponent applyConfiguredEffects(
            MutableComponent component,
            Effect colorEffect,
            List<Effect> motionEffects
    ) {
        Style baseStyle = component.getStyle() != null ? component.getStyle() : Style.EMPTY;
        boolean hasOwnText = component.getContents() instanceof PlainTextContents plain && !plain.text().isEmpty();
        Style targetStyle = hasOwnText ? mergeConfiguredEffects(baseStyle, colorEffect, motionEffects) : baseStyle;

        MutableComponent rebuilt = component.plainCopy().setStyle(targetStyle);
        for (Component sibling : component.getSiblings()) {
            MutableComponent mutableSibling = sibling instanceof MutableComponent m ? m : sibling.copy();
            rebuilt.append(applyConfiguredEffects(mutableSibling, colorEffect, motionEffects));
        }
        return rebuilt;
    }

    private static Style mergeConfiguredEffects(Style style, Effect colorEffect, List<Effect> motionEffects) {
        ImmutableList<Effect> existing = EffectStyleAccess.of(style).customnickname$getEffects();
        ImmutableList.Builder<Effect> builder = ImmutableList.builder();
        boolean changed = false;

        if (colorEffect != null && !hasColorfulEffect(existing)) {
            builder.add(colorEffect);
            changed = true;
        }
        for (Effect motion : motionEffects) {
            if (!containsEffectNamed(existing, motion.getName())) {
                builder.add(motion);
                changed = true;
            }
        }

        if (!changed) {
            return style;
        }
        builder.addAll(existing);
        return withEffects(style, builder.build());
    }

    private static boolean containsEffectNamed(ImmutableList<Effect> effects, String canonicalName) {
        for (Effect effect : effects) {
            if (effect.getName().equals(canonicalName)) {
                return true;
            }
        }
        return false;
    }

    public static MutableComponent applyOriginalStyle(String newText, MutableComponent original) {
        if (newText == null || newText.isEmpty()) return Component.empty();

        List<String> targetChars = splitVisibleChars(newText);
        if (targetChars.isEmpty()) return Component.empty();

        List<StyledChar> sourceChars = extractStyledChars(original);

        MutableComponent result = Component.empty();
        for (int i = 0; i < targetChars.size(); i++) {
            Style mapped = mapOriginalStyle(sourceChars, i, targetChars.size());
            result.append(
                    Component.literal(targetChars.get(i)).setStyle(mapped)
            );
        }

        return result;
    }

    /** Returns true only if the input contains actual color codes (hex or legacy 0-9, a-f). */
    public static boolean hasActualColorCodes(String input) {
        if (input == null || input.isEmpty()) return false;
        return ACTUAL_COLOR_PATTERN.matcher(input).find();
    }

    /** Returns true if the input contains formatting-only codes (l, o, n, m, k, r). */
    public static boolean hasFormattingOnlyCodes(String input) {
        if (input == null || input.isEmpty()) return false;
        return FORMATTING_ONLY_PATTERN.matcher(input).find();
    }

    /** Returns true if the input contains at least one valid inline effect tag (e.g. {@code <wave>}). */
    public static boolean hasEffectTags(String input) {
        if (input == null || input.indexOf('<') < 0) return false;
        Matcher matcher = TAG_PATTERN.matcher(input);
        while (matcher.find()) {
            boolean isClosing = "/".equals(matcher.group(1));
            if (isValidEffectTag(isClosing, matcher.group(2))) {
                return true;
            }
        }
        return false;
    }

    /** Returns true if the input contains a colorful inline effect tag (e.g. {@code <rainb>} or {@code <grad>}). */
    public static boolean hasColorfulEffectTag(String input) {
        if (input == null || input.indexOf('<') < 0) return false;
        Matcher matcher = TAG_PATTERN.matcher(input);
        while (matcher.find()) {
            if ("/".equals(matcher.group(1))) continue;
            try {
                Effect effect = Effect.create(matcher.group(2));
                if (effect.isColorful()) {
                    return true;
                }
            } catch (IllegalArgumentException ignored) {
            }
        }
        return false;
    }

    /**
     * Parses formatting codes (&l, &o, ...) and inline effect tags (<wave>, <neon>, ...)
     * from the nickname, while keeping the server color / gradient from the original player name.
     */
    public static MutableComponent parseWithOriginalColor(
            String input,
            MutableComponent serverOriginal
    ) {
        if (input == null || input.isEmpty()) return Component.empty();

        List<StyledChar> nicknameChars = parseToStyledChars(input);
        if (nicknameChars.isEmpty()) return Component.empty();

        List<StyledChar> sourceChars = extractStyledChars(serverOriginal);

        MutableComponent result = Component.empty();
        for (int i = 0; i < nicknameChars.size(); i++) {
            StyledChar nickChar = nicknameChars.get(i);
            Style originalMapped = mapOriginalStyle(
                    sourceChars,
                    i,
                    nicknameChars.size()
            );
            Style merged = overlayFormatting(originalMapped, nickChar.style());

            result.append(
                    Component.literal(nickChar.character()).setStyle(merged)
            );
        }

        return result;
    }

    public static String strip(String input) {
        if (input == null || input.isEmpty()) return "";

        String stripped = input.replaceAll(
                "&#[0-9A-Fa-f]{6}|&[0-9a-fk-orA-FK-OR]",
                ""
        );

        if (stripped.indexOf('<') < 0) {
            return stripped;
        }

        Matcher matcher = TAG_PATTERN.matcher(stripped);
        StringBuilder sb = null;
        int lastEnd = 0;
        while (matcher.find()) {
            boolean isClosing = "/".equals(matcher.group(1));
            if (isValidEffectTag(isClosing, matcher.group(2))) {
                if (sb == null) {
                    sb = new StringBuilder(stripped.length());
                }
                sb.append(stripped, lastEnd, matcher.start());
                lastEnd = matcher.end();
            }
        }
        if (sb == null) {
            return stripped;
        }
        sb.append(stripped, lastEnd, stripped.length());
        return sb.toString();
    }

    private static boolean handleEffectTag(boolean isClosing, String tagContent, List<Effect> stack) {
        if (tagContent == null) return false;
        String trimmed = tagContent.trim();
        if (trimmed.isEmpty()) return false;

        if (isClosing) {
            String canonical = EffectFactory.resolveCanonicalName(trimmed);
            if (canonical == null) return false;
            for (int i = stack.size() - 1; i >= 0; i--) {
                if (stack.get(i).getName().equals(canonical)) {
                    stack.remove(i);
                    break;
                }
            }
            return true;
        }

        try {
            Effect effect = Effect.create(trimmed);
            stack.add(effect);
            return true;
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    private static boolean isValidEffectTag(boolean isClosing, String tagContent) {
        if (tagContent == null) return false;
        String trimmed = tagContent.trim();
        if (trimmed.isEmpty()) return false;
        if (isClosing) {
            return EffectFactory.isKnownType(trimmed);
        }
        try {
            Effect.create(trimmed);
            return true;
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    private static Style withEffects(Style base, ImmutableList<Effect> effects) {
        Style safeBase = base != null ? base : Style.EMPTY;
        return EffectStyleAccess.of(safeBase).customnickname$withEffects(effects);
    }

    private static boolean hasColorfulEffect(ImmutableList<Effect> effects) {
        for (Effect effect : effects) {
            if (effect.isColorful()) {
                return true;
            }
        }
        return false;
    }

    private static MutableComponent bakeColorfulFallbackColors(MutableComponent root) {
        if (root == null || !containsColorfulEffect(root)) {
            return root;
        }
        return bakeColorfulFallbackColors(root, Style.EMPTY, new int[]{0});
    }

    private static boolean containsColorfulEffect(Component component) {
        if (component == null) {
            return false;
        }
        Style style = component.getStyle();
        if (style != null && hasColorfulEffect(EffectStyleAccess.of(style).customnickname$getEffects())) {
            return true;
        }
        for (Component sibling : component.getSiblings()) {
            if (containsColorfulEffect(sibling)) {
                return true;
            }
        }
        return false;
    }

    private static MutableComponent bakeColorfulFallbackColors(
            Component component,
            Style inheritedStyle,
            int[] charIndex
    ) {
        Style effectiveStyle = resolveStyle(inheritedStyle, component.getStyle());
        ImmutableList<Effect> effects = EffectStyleAccess.of(effectiveStyle).customnickname$getEffects();
        boolean colorful = hasColorfulEffect(effects);

        MutableComponent rebuilt;
        if (component.getContents() instanceof PlainTextContents plain) {
            String text = plain.text();
            if (text.isEmpty()) {
                rebuilt = component.plainCopy().setStyle(component.getStyle());
            } else if (!colorful) {
                charIndex[0] += text.codePointCount(0, text.length());
                rebuilt = component.plainCopy().setStyle(component.getStyle());
            } else {
                rebuilt = Component.empty().setStyle(component.getStyle());
                int i = 0;
                while (i < text.length()) {
                    int cp = text.codePointAt(i);
                    int index = charIndex[0]++;
                    int fallbackRgb = sampleColorfulFallbackRgb(cp, index, effectiveStyle, effects);
                    Style charStyle = effectiveStyle.withColor(TextColor.fromRgb(fallbackRgb));
                    rebuilt.append(Component.literal(new String(Character.toChars(cp))).setStyle(charStyle));
                    i += Character.charCount(cp);
                }
            }
        } else {
            rebuilt = component.plainCopy().setStyle(component.getStyle());
        }

        for (Component sibling : component.getSiblings()) {
            rebuilt.append(bakeColorfulFallbackColors(sibling, effectiveStyle, charIndex));
        }

        return rebuilt;
    }

    private static int sampleColorfulFallbackRgb(
            int codepoint,
            int index,
            Style style,
            ImmutableList<Effect> effects
    ) {
        int baseRgb = style.getColor() != null ? style.getColor().getValue() : 0xFFFFFF;
        dev.dasuro.customnickname.effect.EffectSettings settings =
                new dev.dasuro.customnickname.effect.EffectSettings(codepoint, index, false);
        settings.r = ((baseRgb >> 16) & 0xFF) / 255.0F;
        settings.g = ((baseRgb >> 8) & 0xFF) / 255.0F;
        settings.b = (baseRgb & 0xFF) / 255.0F;
        settings.a = 1.0F;

        for (int i = effects.size() - 1; i >= 0; i--) {
            Effect effect = effects.get(i);
            if (effect.isColorful()) {
                effect.apply(settings);
            }
        }

        int r = Math.round(Math.clamp(settings.r, 0.0F, 1.0F) * 255.0F);
        int g = Math.round(Math.clamp(settings.g, 0.0F, 1.0F) * 255.0F);
        int b = Math.round(Math.clamp(settings.b, 0.0F, 1.0F) * 255.0F);
        return (r << 16) | (g << 8) | b;
    }

    private static List<StyledChar> extractStyledChars(Component text) {
        List<StyledChar> result = new ArrayList<>();
        flattenText(text, Style.EMPTY, result);
        return result;
    }

    private static void flattenText(
            Component text,
            Style inheritedStyle,
            List<StyledChar> out
    ) {
        if (text == null) return;

        Style effectiveStyle = resolveStyle(inheritedStyle, text.getStyle());

        if (text.getContents() instanceof PlainTextContents plain) {
            appendFormattedLiteralAsChars(plain.text(), effectiveStyle, out);
        } else if (text.getContents() instanceof ObjectContents) {
            // Skip inline object components (e.g. player heads) so their fallback text
            // does not skew style/gradient extraction.
        } else if (text.getContents() instanceof TranslatableContents tc) {
            Object[] args = tc.getArgs();
            if (args != null) {
                for (Object arg : args) {
                    if (arg instanceof Component argText) {
                        flattenText(argText, effectiveStyle, out);
                    } else if (arg instanceof String argStr && !argStr.isEmpty()) {
                        appendFormattedLiteralAsChars(
                                argStr,
                                effectiveStyle,
                                out
                        );
                    }
                }
            }
        } else {
            String fallback = text.plainCopy().getString();
            if (fallback != null && !fallback.isEmpty()) {
                appendFormattedLiteralAsChars(fallback, effectiveStyle, out);
            }
        }

        for (Component sibling : text.getSiblings()) {
            flattenText(sibling, effectiveStyle, out);
        }
    }

    private static void appendFormattedLiteralAsChars(String raw, Style baseStyle, List<StyledChar> out) {
        if (raw == null || raw.isEmpty()) return;

        Style current = baseStyle != null ? baseStyle : Style.EMPTY;
        int i = 0;

        while (i < raw.length()) {
            if (raw.charAt(i) == '§') {
                int hexColor = parseSectionHexColorAt(raw, i);
                if (hexColor >= 0) {
                    current = current.withColor(TextColor.fromRgb(hexColor));
                    i += 14;
                    continue;
                }

                if (i + 1 < raw.length()) {
                    char code = Character.toLowerCase(raw.charAt(i + 1));
                    if (isLegacySectionCode(code)) {
                        current = applyLegacy(current, code);
                        i += 2;
                        continue;
                    }
                }
            }

            int cp = raw.codePointAt(i);
            out.add(
                    new StyledChar(
                            new String(Character.toChars(cp)),
                            current
                    )
            );
            i += Character.charCount(cp);
        }
    }

    private static void appendCodePointChars(String text, Style style, List<StyledChar> out) {
        if (text == null || text.isEmpty()) return;

        int i = 0;
        while (i < text.length()) {
            int cp = text.codePointAt(i);
            out.add(
                    new StyledChar(
                            new String(Character.toChars(cp)),
                            style
                    )
            );
            i += Character.charCount(cp);
        }
    }

    private static List<String> splitVisibleChars(String text) {
        List<String> result = new ArrayList<>();
        if (text == null || text.isEmpty()) return result;

        int i = 0;
        while (i < text.length()) {
            int cp = text.codePointAt(i);
            result.add(new String(Character.toChars(cp)));
            i += Character.charCount(cp);
        }

        return result;
    }

    private static Style resolveStyle(Style parent, Style child) {
        if (child == null || child.equals(Style.EMPTY)) {
            return parent != null ? parent : Style.EMPTY;
        }
        if (parent == null || parent.equals(Style.EMPTY)) {
            return child;
        }
        return child.applyTo(parent);
    }

    private static Style mapOriginalStyle(List<StyledChar> sourceChars, int targetIndex, int targetLength) {
        if (sourceChars == null || sourceChars.isEmpty()) {
            return Style.EMPTY;
        }

        double sourcePos = computeSourcePosition(targetIndex, targetLength, sourceChars.size());

        int nearestIndex = clamp(
                (int) Math.round(sourcePos),
                0,
                sourceChars.size() - 1
        );

        Style base = sourceChars.get(nearestIndex).style();
        if (base == null) {
            base = Style.EMPTY;
        }

        Integer interpolatedColor = interpolateColor(sourceChars, sourcePos);
        if (interpolatedColor != null) {
            base = base.withColor(TextColor.fromRgb(interpolatedColor));
        }

        return base;
    }

    private static double computeSourcePosition(int targetIndex, int targetLength, int sourceLength) {
        if (sourceLength <= 1) return 0.0;
        if (targetLength <= 1) return (sourceLength - 1) / 2.0;

        return (double) targetIndex * (sourceLength - 1)
                / (double) (targetLength - 1);
    }

    private static Integer interpolateColor(List<StyledChar> sourceChars, double sourcePos) {
        if (sourceChars == null || sourceChars.isEmpty()) return null;

        int leftIndex = clamp((int) Math.floor(sourcePos), 0, sourceChars.size() - 1);
        int rightIndex = clamp((int) Math.ceil(sourcePos), 0, sourceChars.size() - 1);

        Integer leftColor = getColorValue(sourceChars.get(leftIndex).style());
        Integer rightColor = getColorValue(sourceChars.get(rightIndex).style());

        if (leftIndex == rightIndex) {
            return leftColor != null ? leftColor : rightColor;
        }

        if (leftColor == null && rightColor == null) return null;
        if (leftColor == null) return rightColor;
        if (rightColor == null) return leftColor;

        double t = sourcePos - leftIndex;

        int lr = (leftColor >> 16) & 0xFF;
        int lg = (leftColor >> 8) & 0xFF;
        int lb = leftColor & 0xFF;

        int rr = (rightColor >> 16) & 0xFF;
        int rg = (rightColor >> 8) & 0xFF;
        int rb = rightColor & 0xFF;

        int r = (int) Math.round(lr + (rr - lr) * t);
        int g = (int) Math.round(lg + (rg - lg) * t);
        int b = (int) Math.round(lb + (rb - lb) * t);

        return (r << 16) | (g << 8) | b;
    }

    private static Integer getColorValue(Style style) {
        if (style == null || style.getColor() == null) return null;
        return style.getColor().getValue();
    }

    private static Style overlayFormatting(Style base, Style formattingOnly) {
        Style result = base != null ? base : Style.EMPTY;
        if (formattingOnly == null || formattingOnly.equals(Style.EMPTY)) {
            return result;
        }

        if (Boolean.TRUE.equals(formattingOnly.isBold())) {
            result = result.withBold(true);
        }
        if (Boolean.TRUE.equals(formattingOnly.isItalic())) {
            result = result.withItalic(true);
        }
        if (Boolean.TRUE.equals(formattingOnly.isUnderlined())) {
            result = result.withUnderlined(true);
        }
        if (Boolean.TRUE.equals(formattingOnly.isStrikethrough())) {
            result = result.withStrikethrough(true);
        }
        if (Boolean.TRUE.equals(formattingOnly.isObfuscated())) {
            result = result.withObfuscated(true);
        }

        ImmutableList<Effect> effects = EffectStyleAccess.of(formattingOnly).customnickname$getEffects();
        if (!effects.isEmpty()) {
            result = withEffects(result, effects);
        }

        return result;
    }

    /** Returns true for formatting (non-color) legacy codes: l, o, n, m, k. */
    private static boolean isFormattingCode(char code) {
        return code == 'l'
                || code == 'o'
                || code == 'n'
                || code == 'm'
                || code == 'k';
    }

    /** Applies only formatting flags (bold, italic, etc.) to the style. */
    private static Style applyFormattingOnly(Style style, char code) {
        return switch (code) {
            case 'l' -> style.withBold(true);
            case 'o' -> style.withItalic(true);
            case 'n' -> style.withUnderlined(true);
            case 'm' -> style.withStrikethrough(true);
            case 'k' -> style.withObfuscated(true);
            default -> style;
        };
    }

    private static boolean isLegacySectionCode(char code) {
        return (code >= '0' && code <= '9')
                || (code >= 'a' && code <= 'f')
                || (code >= 'k' && code <= 'o')
                || code == 'r';
    }

    private static boolean isHexDigit(char c) {
        char lower = Character.toLowerCase(c);
        return (lower >= '0' && lower <= '9')
                || (lower >= 'a' && lower <= 'f');
    }

    private static int parseSectionHexColorAt(String raw, int index) {
        if (raw == null || index < 0 || index + 13 >= raw.length()) return -1;
        if (raw.charAt(index) != '§') return -1;
        if (Character.toLowerCase(raw.charAt(index + 1)) != 'x') return -1;

        StringBuilder hex = new StringBuilder(6);
        for (int off = 2; off < 14; off += 2) {
            if (raw.charAt(index + off) != '§') return -1;

            char digit = raw.charAt(index + off + 1);
            if (!isHexDigit(digit)) return -1;

            hex.append(digit);
        }

        try {
            return Integer.parseInt(hex.toString(), 16);
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static Style applyLegacy(Style style, char code) {
        return switch (code) {
            case '0' -> style.withColor(TextColor.fromRgb(0x000000));
            case '1' -> style.withColor(TextColor.fromRgb(0x0000AA));
            case '2' -> style.withColor(TextColor.fromRgb(0x00AA00));
            case '3' -> style.withColor(TextColor.fromRgb(0x00AAAA));
            case '4' -> style.withColor(TextColor.fromRgb(0xAA0000));
            case '5' -> style.withColor(TextColor.fromRgb(0xAA00AA));
            case '6' -> style.withColor(TextColor.fromRgb(0xFFAA00));
            case '7' -> style.withColor(TextColor.fromRgb(0xAAAAAA));
            case '8' -> style.withColor(TextColor.fromRgb(0x555555));
            case '9' -> style.withColor(TextColor.fromRgb(0x5555FF));
            case 'a' -> style.withColor(TextColor.fromRgb(0x55FF55));
            case 'b' -> style.withColor(TextColor.fromRgb(0x55FFFF));
            case 'c' -> style.withColor(TextColor.fromRgb(0xFF5555));
            case 'd' -> style.withColor(TextColor.fromRgb(0xFF55FF));
            case 'e' -> style.withColor(TextColor.fromRgb(0xFFFF55));
            case 'f' -> style.withColor(TextColor.fromRgb(0xFFFFFF));
            case 'l' -> style.withBold(true);
            case 'o' -> style.withItalic(true);
            case 'n' -> style.withUnderlined(true);
            case 'm' -> style.withStrikethrough(true);
            case 'k' -> style.withObfuscated(true);
            case 'r' -> Style.EMPTY;
            default -> style;
        };
    }
}
