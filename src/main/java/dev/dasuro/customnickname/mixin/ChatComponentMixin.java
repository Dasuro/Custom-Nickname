package dev.dasuro.customnickname.mixin;

import dev.dasuro.customnickname.config.NickConfig;
import dev.dasuro.customnickname.config.NickEntry;
import dev.dasuro.customnickname.config.StorageConfig;
import dev.dasuro.customnickname.util.ColorParser;
import dev.dasuro.customnickname.util.NickDisplayBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Mixin(ChatComponent.class)
public class ChatComponentMixin {

    @Unique
    private static final String MC_NAME_CHARS = "[A-Za-z0-9_]";


    @ModifyVariable(
            method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V",
            at = @At("HEAD"),
            argsOnly = true
    )
    private Component customnickname$onAddMessage(Component original) {
        return customnickname$transformIncomingMessage(original);
    }

    @Unique
    private Component customnickname$transformIncomingMessage(Component original) {
        MutableComponent result = replaceNamesInTree(original);
        boolean senderHasNick = isChatMessageFromNickedSender(original);


        // Show exactly one indicator at the very end when either
        // a name got replaced or the sender itself is nicked.
        if (StorageConfig.isShowIndicator() && (result != original || senderHasNick)) {
            // Strip leaked indicators only from the sender argument (chat.type.* arg0),
            // so user-written message content is not modified.
            MutableComponent cleaned = stripIndicatorFromChatSender(result);
            MutableComponent out = Component.empty();
            out.append(cleaned);
            out.append(Component.literal(StorageConfig.INDICATOR).withColor(0xFFFF00));
            return out;
        }

        return result;
    }

    @Unique
    private boolean isChatMessageFromNickedSender(Component text) {
        if (text == null) return false;
        if (text.getContents() instanceof TranslatableContents tc && tc.getKey().startsWith("chat.type.")) {
            Object[] args = tc.getArgs();
            if (args != null && args.length > 0) {
                return isNickedSenderArg(args[0]);
            }
        }
        for (Component sibling : text.getSiblings()) {
            if (isChatMessageFromNickedSender(sibling)) {
                return true;
            }
        }

        return false;
    }

    @Unique
    private boolean isNickedSenderArg(Object arg) {
        if (arg instanceof Component tArg) {
            String full = tArg.getString();
            if (full != null && (full.contains(StorageConfig.INDICATOR.trim()) || full.contains(StorageConfig.SERVER_COLOR_MARKER.trim()))) {
                return true;
            }

            UUID senderUuid = extractEntityUuid(tArg);
            if (senderUuid != null) {
                return NickConfig.get(senderUuid) != null;
            }

            return resolveNickFromSenderText(full) != null;
        }

        if (arg instanceof String sArg) {
            if (sArg.contains(StorageConfig.INDICATOR.trim()) || sArg.contains(StorageConfig.SERVER_COLOR_MARKER.trim())) {
                return true;
            }

            return resolveNickFromSenderText(sArg) != null;
        }

        return false;
    }

    @Unique
    private MutableComponent stripIndicatorFromChatSender(Component text) {
        if (text == null) return Component.empty();

        if (text.getContents() instanceof TranslatableContents tc && tc.getKey().startsWith("chat.type.")) {
            Object[] args = tc.getArgs();
            if (args.length > 0) {
                Object[] newArgs = args.clone();
                Object senderArg = newArgs[0];

                if (senderArg instanceof Component senderText) {
                    newArgs[0] = stripIndicator(senderText);
                } else if (senderArg instanceof String senderStr) {
                    newArgs[0] = senderStr.replace(StorageConfig.INDICATOR, "")
                            .replace(StorageConfig.INDICATOR.trim(), "");
                }

                MutableComponent rebuilt = Component.translatable(tc.getKey(), newArgs).setStyle(text.getStyle());
                for (Component sibling : text.getSiblings()) {
                    rebuilt.append(stripIndicatorFromChatSender(sibling));
                }
                return rebuilt;
            }
        }

        // Non-chat nodes are kept untouched so message text stays exactly as sent.
        return asMutable(text);
    }

    /**
     * Recursively strips all occurrences of the indicator string from a Text tree
     * so we can append exactly one at the very end.
     */
    @Unique
    private MutableComponent stripIndicator(Component text) {
        String indicator = StorageConfig.INDICATOR;

        MutableComponent result;
        if (text.getContents() instanceof PlainTextContents plain) {
            String raw = plain.text();
            String stripped = raw.replace(indicator, "").replace(indicator.trim(), "");
            result = Component.literal(stripped).setStyle(text.getStyle());
        } else {
            result = text.plainCopy().setStyle(text.getStyle());
        }

        for (Component sibling : text.getSiblings()) {
            // Skip siblings that are exactly the indicator
            String sibStr = sibling.getString();
            if (sibStr.equals(indicator) || sibStr.equals(indicator.trim())) {
                continue;
            }
            result.append(stripIndicator(sibling));
        }

        return result;
    }

    @Unique
    private MutableComponent replaceNamesInTree(Component text) {
        if (text == null) {
            return Component.empty();
        }

        return replaceNamesInTree(text, Style.EMPTY);
    }


    @Unique
    private MutableComponent replaceNamesInTree(Component text, Style inheritedStyle) {
        // Resolve the effective style for this node: the node's own style
        // layered on top of what it inherits from its parent.  When we rebuild
        // fragments we must use this so that "inherited gray" is not lost and
        // replaced with white (Style.EMPTY).
        Style effectiveStyle = resolveStyle(inheritedStyle, text.getStyle());

        NickEntry wholeGradientName =
                resolveConfiguredNickByExactName(text.getString());

        if (wholeGradientName != null
                && !customnickname$containsOwnMarkers(text)) {
            return replaceWholeNameComponent(text, wholeGradientName, effectiveStyle);
        }

        MutableComponent directSiblingReplacement =
                replaceGradientNameInDirectSiblings(text, effectiveStyle);

        if (directSiblingReplacement != null) {
            return directSiblingReplacement;
        }

        // For nodes with interactive styles (ClickEvent / HoverEvent), we still
        // want to replace names but must preserve the interactive events on the
        // result so that links / tooltips / run-command actions are not lost.
        boolean interactive = hasInteractiveStyle(text);

        if (text.getContents() instanceof PlainTextContents plain) {
            String raw = plain.text();
            MutableComponent replaced = replaceConfiguredNamesOnePass(raw, effectiveStyle);
            if (replaced == null) {
                // No name found in this node's own text.
                // For interactive nodes we still must process siblings –
                // on 1.8 servers the name might be in a child of this node.
                if (interactive) {
                    return rebuildWithNewSiblingsPreserveInteractive(text, effectiveStyle);
                }
                return rebuildWithNewSiblings(text, effectiveStyle);
            }

            // Wrap 'replaced' in a container that carries the original node's
            // style (and interactive events, if any).  This is critical because
            // 'replaced' is a Text.empty() with Style.EMPTY – any siblings that
            // inherit their style from the parent would lose the original color
            // (e.g. the dark-gray colon ": " or the message color) when
            // re-parented under the replacement node.  By preserving the
            // original style on the wrapper, sibling style inheritance works
            // exactly as before.
            Style originalNodeStyle = text.getStyle();
            boolean needsWrapper = interactive
                    || (originalNodeStyle != null && !originalNodeStyle.equals(Style.EMPTY));
            if (needsWrapper) {
                // Use the full original style (color, bold, click/hover, etc.)
                // so that both visual and interactive properties are preserved.
                Style wrapperStyle = originalNodeStyle != null ? originalNodeStyle : Style.EMPTY;
                if (interactive && (wrapperStyle.getClickEvent() == null && wrapperStyle.getHoverEvent() == null)) {
                    // Fallback: copy interactive events from the node style
                    Style src = text.getStyle();
                    if (src != null) {
                        wrapperStyle = wrapperStyle.withClickEvent(src.getClickEvent())
                                                   .withHoverEvent(src.getHoverEvent());
                    }
                }
                MutableComponent wrapper = Component.empty().setStyle(wrapperStyle);
                wrapper.append(replaced);
                replaced = wrapper;
            }

            for (Component sibling : text.getSiblings()) {
                replaced.append(replaceNamesInTree(sibling, effectiveStyle));
            }
            return replaced;
        }

        if (text.getContents() instanceof TranslatableContents tc) {

            Object[] args = tc.getArgs();
            if (args != null && args.length > 0) {
                Object[] newArgs = args.clone();
                boolean changed = false;

                // For chat messages (chat.type.text, chat.type.emote, etc.)
                // argument 0 is the player name – use exact matching.
                // argument 1+ is the message body – still replace names but
                // via the generic tree walk so that all occurrences are caught
                // (e.g. when a player mentions another player in chat).
                boolean isChatMessage = tc.getKey().startsWith("chat.type.");

                for (int i = 0; i < newArgs.length; i++) {
                    Object a = newArgs[i];

                    if (a instanceof Component tArg) {
                        if (isChatMessage && i == 0) {
                            // Sender argument: strict replacement only (UUID/exact).
                            // Do not run generic tree fallback here to avoid double remaps.
                            MutableComponent replacedArg = replacePlayerNameArgumentIfExact(tArg, effectiveStyle);
                            if (replacedArg != tArg) {
                                newArgs[i] = replacedArg;
                                changed = true;
                            }
                        } else {
                            // Message body or non-chat translatable: use tree walk
                            // so every occurrence of a configured name is replaced.
                            MutableComponent deeper = replaceNamesInTree(tArg, effectiveStyle);
                            if (deeper != tArg) {
                                newArgs[i] = deeper;
                                changed = true;
                            }
                        }
                    } else if (a instanceof String sArg) {
                        if (isChatMessage && i == 0) {
                            MutableComponent asText = Component.literal(sArg);
                            MutableComponent replacedArg = replacePlayerNameArgumentIfExact(asText, effectiveStyle);
                            if (replacedArg != asText) {
                                newArgs[i] = replacedArg;
                                changed = true;
                            }
                        } else {
                            // Message body as plain string: run one-pass replacement
                            MutableComponent replaced = replaceConfiguredNamesOnePass(sArg, effectiveStyle);
                            if (replaced != null) {
                                newArgs[i] = replaced;
                                changed = true;
                            }
                        }
                    }
                }

                if (changed) {
                    MutableComponent rebuilt = Component.translatable(tc.getKey(), newArgs).setStyle(text.getStyle());
                    for (Component sibling : text.getSiblings()) {
                        rebuilt.append(replaceNamesInTree(sibling, effectiveStyle));
                    }
                    return rebuilt;
                }
            }
        }

        if (interactive) {
            return rebuildWithNewSiblingsPreserveInteractive(text, effectiveStyle);
        }
        return rebuildWithNewSiblings(text, effectiveStyle);
    }


    /**
     * Resolves the effective style by layering the child's own style on top of
     * the inherited parent style.  The child's explicitly-set fields win;
     * anything not set on the child falls back to the parent (inherited) style.
     */
    @Unique
    private Style resolveStyle(Style parent, Style child) {
        if (child == null || child.equals(Style.EMPTY)) return parent;
        if (parent == null || parent.equals(Style.EMPTY)) return child;
        return child.applyTo(parent);
    }

    @Unique
    private MutableComponent replacePlayerNameArgumentIfExact(Component tArg, Style inheritedStyle) {
        boolean hasMarkers = customnickname$containsOwnMarkers(tArg);
        boolean hasEffects = customnickname$hasEffects(tArg);

        UUID senderUuid = extractEntityUuid(tArg);
        if (senderUuid != null) {
            NickEntry entry = NickConfig.get(senderUuid);
            if (entry != null) {
                boolean needsEffects = !hasEffects
                        && (entry.hasAnyConfiguredEffect() || ColorParser.hasEffectTags(entry.nickname));
                if (hasMarkers && !needsEffects) {
                    return asMutable(tArg);
                }
                return replaceExactSenderComponent(tArg, entry);
            }
            return asMutable(tArg);
        }

        // Also match via insertion / SuggestCommand("/tell <name> ") in case
        // a sender component was already renamed without a ShowEntity hover.
        String stylePlayerName = extractSenderNameFromStyle(tArg);
        if (stylePlayerName != null) {
            NickEntry byStyleName = resolveNickByOnlineName(stylePlayerName);
            if (byStyleName != null) {
                boolean needsEffects = !hasEffects
                        && (byStyleName.hasAnyConfiguredEffect() || ColorParser.hasEffectTags(byStyleName.nickname));
                if (hasMarkers && !needsEffects) {
                    return asMutable(tArg);
                }
                return replaceExactSenderComponent(tArg, byStyleName);
            }
        }

        if (hasMarkers) {
            return asMutable(tArg);
        }

        NickEntry byVisibleName = resolveNickFromSenderText(tArg.getString());
        if (byVisibleName != null) {
            return replaceExactSenderComponent(tArg, byVisibleName);
        }

        String full = tArg.getString();
        if (full == null || full.isBlank()) return asMutable(tArg);

        String cleaned = normalizePossiblePlayerName(full);
        if (cleaned == null) return asMutable(tArg);

        NickEntry byOnline = resolveNickByOnlineName(cleaned);
        if (byOnline != null) {
            return replaceExactSenderComponent(tArg, byOnline);
        }

        return asMutable(tArg);
    }

    @Unique
    private MutableComponent asMutable(Component component) {
        return component instanceof MutableComponent mutable ? mutable : component.copy();
    }


    @Unique
    private NickEntry resolveNickByOnlineName(String name) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getConnection() == null) return null;

        for (PlayerInfo ple : mc.getConnection().getOnlinePlayers()) {
            if (ple == null || ple.getProfile() == null) continue;
            String onlineName = ple.getProfile().name();
            if (onlineName != null && onlineName.equalsIgnoreCase(name)) {
                UUID uuid = ple.getProfile().id();
                if (uuid == null) return null;
                return NickConfig.get(uuid);
            }
        }
        return null;
    }

    /**
     * Matches either a full hex color sequence (§x§R§R§G§G§B§B)
     * or a single legacy formatting code (§ + one character). */
    @Unique
    private static final Pattern SECTION_CODE_PATTERN = Pattern.compile("(?i)§x(§[0-9a-f]){6}|§[0-9a-fk-or]");

    @Unique
    private boolean isLegacySectionCode(char code) {
        return (code >= '0' && code <= '9') || (code >= 'a' && code <= 'f') || (code >= 'k' && code <= 'o') || code == 'r';
    }

    @Unique
    private boolean isHexDigit(char c) {
        char lower = Character.toLowerCase(c);
        return (lower >= '0' && lower <= '9') || (lower >= 'a' && lower <= 'f');
    }

    @Unique
    private int parseHexColorAt(String raw, int index) {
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

    @Unique
    private String stripSectionCodes(String text) {
        if (text == null || text.isEmpty()) return "";
        return SECTION_CODE_PATTERN.matcher(text).replaceAll("");
    }

    @Unique
    private String normalizePossiblePlayerName(String text) {
        if (text == null || text.isBlank()) return null;
        String cleaned = stripKnownMarkers(text).trim();
        if (cleaned.isEmpty()) return null;
        String withoutSections = stripSectionCodes(cleaned).trim();
        if (withoutSections.isEmpty()) return null;
        if (withoutSections.indexOf(' ') >= 0) return null;
        for (int i = 0; i < withoutSections.length(); i++) {
            char c = withoutSections.charAt(i);
            if (!Character.isLetterOrDigit(c) && c != '_') {
                return null;
            }
        }
        return withoutSections;
    }

    @Unique
    private NickEntry resolveNickFromSenderText(String text) {
        String candidate = normalizePossiblePlayerName(text);
        return candidate != null ? resolveNickByOnlineName(candidate) : null;
    }

    @Unique
    private MutableComponent replaceExactSenderComponent(
            Component original,
            NickEntry entry
    ) {
        if (original == null || entry == null) {
            return asMutable(original);
        }

        String fullName = original.getString();
        String currentName = normalizePossiblePlayerName(fullName);

        /*
         * A normal channel name or one formatted using a JSON gradient appears as
         * complete, visible text despite
         * many child components:
         *
         * original.getString() -> “Dasuro”
         *
         * Therefore, replace the entire channel name instead of searching for
         * “Dasuro” within the old component tree.
         */
        if (currentName != null && !currentName.isBlank()) {
            MutableComponent originalName = original.copy();

            MutableComponent nick = ColorParser.buildNick(entry, originalName);
            NickDisplayBuilder.appendServerColorMarker(nick, entry, originalName, null);

            /*
             * Hover, click, and other styles from the original sender
             * are preserved in the wrapper.
             */
            MutableComponent wrapper = Component.empty()
                    .setStyle(original.getStyle());
            wrapper.append(nick);

            return wrapper;
        }

        /*
         * Only if the sender is not a single MC name—for example, due to a prefix or
         * suffix—will your existing fallback remain in place.
         */

        String fallbackName = entry.username;
        if (fallbackName == null || fallbackName.isBlank()) {
            return asMutable(original);
        }

        MutableComponent replaced = NickDisplayBuilder.replaceInOriginalOrFallback(asMutable(original), fallbackName, entry, null, true, true);

        return replaced != null ? replaced : asMutable(original);
    }

    @Unique
    private NickEntry resolveConfiguredNickByExactName(String text) {
        String name = normalizePossiblePlayerName(text);

        if (name == null || name.isBlank()) {
            return null;
        }

        for (NickEntry entry : NickConfig.getAll().values()) {
            if (entry == null || entry.username == null) {
                continue;
            }

            if (entry.username.equalsIgnoreCase(name)) {
                return entry;
            }
        }

        return null;
    }

    @Unique
    private MutableComponent replaceWholeNameComponent(Component original, NickEntry entry, Style effectiveStyle) {
        String visibleName = normalizePossiblePlayerName(original.getString());

        if (visibleName == null || visibleName.isBlank()) {
            return asMutable(original);
        }

        /*
         * Important:
         * Do not use Component.literal(visibleName).setStyle(effectiveStyle).
         *
         * The original Component contains the individual characters of the
         * server gradient and their colors. ColorParser can retrieve these colors using
         * extractStyledChars(...) and scale them to fit the nickname.
         */
        MutableComponent serverOriginalName = original.copy();

        if (serverOriginalName.getStyle().getColor() == null) {
            serverOriginalName.setStyle(resolveStyle(effectiveStyle, serverOriginalName.getStyle()));
        }

        MutableComponent nick = ColorParser.buildNick(entry, serverOriginalName);

        NickDisplayBuilder.appendServerColorMarker(nick, entry, serverOriginalName, null);

        Style originalStyle = original.getStyle();

        if (originalStyle != null
                && (originalStyle.getClickEvent() != null
                || originalStyle.getHoverEvent() != null)) {
            return Component.empty()
                    .setStyle(originalStyle)
                    .append(nick);
        }

        return nick;
    }

    @Unique
    private MutableComponent replaceConfiguredNamesOnePass(String raw, Style effectiveStyle) {
        if (customnickname$containsOwnMarkers(raw)) return null;
        if (raw == null || raw.isEmpty()) return null;

        Collection<NickEntry> entries = NickConfig.getAll().values();
        if (entries.isEmpty()) return null;

        List<NickEntry> candidates = new ArrayList<>(entries);
        candidates.sort(Comparator.comparingInt((NickEntry ne) -> ne.username == null ? 0 : ne.username.length()).reversed());

        List<String> names = new ArrayList<>();
        for (NickEntry ne : candidates) {
            if (ne == null || ne.username == null || ne.username.isBlank()) continue;
            names.add(Pattern.quote(ne.username));
        }
        if (names.isEmpty()) return null;

        Pattern p = Pattern.compile(
                "(?i)(?<!" + MC_NAME_CHARS + ")(" + String.join("|", names) + ")(?!" + MC_NAME_CHARS + ")"
        );

        // Strip §-codes for matching purposes, but keep a mapping from
        // stripped-index → original-index so we can slice the original string.
        String stripped = SECTION_CODE_PATTERN.matcher(raw).replaceAll("");
        Matcher m = p.matcher(stripped);
        if (!m.find()) return null;

        // Build index map: strippedPos → originalPos
        int[] toOriginal = buildStrippedToOriginalMap(raw);

        m.reset();
        MutableComponent out = Component.empty();
        // Tracks position in the *original* (un-stripped) string so that
        // §-codes that appear before the first visible character are not lost.
        int lastOriginal = 0;
        // Tracks the "active" style produced by §-codes seen so far in the
        // original string.  Starts from the inherited effective style so that
        // a parent's color is used until a §-code overrides it.
        Style sectionStyle = effectiveStyle;

        while (m.find()) {
            // Grab the "before" segment from the original string.
            // Use lastOriginal (not toOriginal[lastStripped]) so that leading
            // §-codes before the first visible character are included.
            int origStart = toOriginal[m.start()];
            if (lastOriginal < origStart) {
                String before = raw.substring(lastOriginal, origStart);
                if (!before.isEmpty()) {
                    sectionStyle = appendParsedSectionCodes(out, before, sectionStyle);
                }
            }

            String matchedName = m.group(1);

            NickEntry matched = null;
            for (NickEntry ne : candidates) {
                if (ne == null || ne.username == null) continue;
                if (ne.username.equalsIgnoreCase(matchedName)) {
                    matched = ne;
                    break;
                }
            }

            if (matched == null) {
                out.append(Component.literal(matchedName).setStyle(sectionStyle));
            } else {
                MutableComponent nameOriginal = Component.literal(matchedName).setStyle(sectionStyle);
                // Don't apply team color as fallback – the server's intended
                // styling (e.g. gray names) should be respected.
                MutableComponent replaced = ColorParser.buildNick(matched, nameOriginal);
                NickDisplayBuilder.appendServerColorMarker(replaced, matched, nameOriginal, null);
                out.append(replaced);
            }

            lastOriginal = toOriginal[m.end()];
        }

        // Tail
        if (lastOriginal < raw.length()) {
            String tail = raw.substring(lastOriginal);
            if (!tail.isEmpty()) {
                appendParsedSectionCodes(out, tail, sectionStyle);
            }
        }

        return out;
    }

    /**
     * Builds an array where index i (position in the stripped string) maps to the
     * corresponding position in the original string (which may contain §-codes).
     * The array length equals stripped.length() + 1 (the extra entry maps the
     * "end-of-stripped" position to its original counterpart).
     */
    @Unique
    private int[] buildStrippedToOriginalMap(String raw) {
        // First pass: determine stripped length
        String stripped = SECTION_CODE_PATTERN.matcher(raw).replaceAll("");
        int[] map = new int[stripped.length() + 1];

        int si = 0; // stripped index
        int oi = 0; // original index
        while (oi < raw.length()) {
            if (parseHexColorAt(raw, oi) >= 0) {
                oi += 14;
                continue;
            }
            if (oi + 1 < raw.length() && raw.charAt(oi) == '§') {
                char code = Character.toLowerCase(raw.charAt(oi + 1));
                if (isLegacySectionCode(code)) {
                    oi += 2;
                    continue;
                }
            }
            map[si] = oi;
            si++;
            oi++;
        }
        // Map the "past-the-end" position
        map[si] = oi;
        return map;
    }

    @Unique
    private UUID extractEntityUuid(Component text) {
        HoverEvent hover = text.getStyle() != null ? text.getStyle().getHoverEvent() : null;
        if (hover instanceof HoverEvent.ShowEntity showEntity && hover.action() == HoverEvent.Action.SHOW_ENTITY) {
            HoverEvent.EntityTooltipInfo entity = showEntity.entity();
            if (entity != null && entity.uuid != null) {
                return entity.uuid;
            }
        }

        for (Component sibling : text.getSiblings()) {
            UUID found = extractEntityUuid(sibling);
            if (found != null) return found;
        }
        return null;
    }

    @Unique
    private String extractSenderNameFromStyle(Component text) {
        if (text == null) return null;
        Style style = text.getStyle();
        if (style != null) {
            String insertion = style.getInsertion();
            if (insertion != null && !insertion.isBlank()) {
                String normalized = normalizePossiblePlayerName(insertion);
                if (normalized != null) return normalized;
            }
            if (style.getClickEvent() instanceof net.minecraft.network.chat.ClickEvent.SuggestCommand suggest) {
                String cmd = suggest.command();
                if (cmd != null) {
                    String trimmed = cmd.trim();
                    if (trimmed.startsWith("/tell ") || trimmed.startsWith("/msg ") || trimmed.startsWith("/w ")) {
                        int sp = trimmed.indexOf(' ');
                        if (sp >= 0 && sp + 1 < trimmed.length()) {
                            String candidate = trimmed.substring(sp + 1).trim();
                            int nextSp = candidate.indexOf(' ');
                            if (nextSp > 0) candidate = candidate.substring(0, nextSp);
                            String normalized = normalizePossiblePlayerName(candidate);
                            if (normalized != null) return normalized;
                        }
                    }
                }
            }
        }
        for (Component sibling : text.getSiblings()) {
            String found = extractSenderNameFromStyle(sibling);
            if (found != null) return found;
        }
        return null;
    }

    /**
     * Returns true if the node's own Style has a ClickEvent or HoverEvent.
     * We must not restructure such nodes because that would destroy the
     * interactive behaviour (links, tooltips, run-command, etc.).
     */
    @Unique
    private boolean hasInteractiveStyle(Component text) {
        net.minecraft.network.chat.Style style = text.getStyle();
        if (style == null) return false;
        return style.getClickEvent() != null || style.getHoverEvent() != null;
    }

    /**
     * Parses a raw string that may contain §-formatting codes and appends the
     * resulting styled text segments to {@code out}.  Returns the style that is
     * "active" at the end of the string (i.e. the last §-code's effect) so
     * that subsequent segments (like the matched player name) inherit the
     * correct color / formatting.
     *
     * @param out       the MutableText to append segments to
     * @param raw       the raw string potentially containing §-codes
     * @param baseStyle the style active before this segment
     * @return the style active after processing all §-codes in {@code raw}
     */
    @Unique
    private Style appendParsedSectionCodes(MutableComponent out, String raw, Style baseStyle) {
        if (raw == null || raw.isEmpty()) return baseStyle;

        // Fast path: no §-codes at all
        if (raw.indexOf('§') == -1) {
            out.append(Component.literal(raw).setStyle(baseStyle));
            return baseStyle;
        }

        Style current = baseStyle;
        StringBuilder buf = new StringBuilder();
        int i = 0;
        while (i < raw.length()) {
            if (raw.charAt(i) == '§') {
                int hexColor = parseHexColorAt(raw, i);
                if (hexColor >= 0) {
                    if (!buf.isEmpty()) {
                        out.append(Component.literal(buf.toString()).setStyle(current));
                        buf.setLength(0);
                    }
                    current = current.withColor(TextColor.fromRgb(hexColor));
                    i += 14;
                    continue;
                }
                if (i + 1 < raw.length()) {
                    char code = Character.toLowerCase(raw.charAt(i + 1));
                    if (isLegacySectionCode(code)) {
                        if (!buf.isEmpty()) {
                            out.append(Component.literal(buf.toString()).setStyle(current));
                            buf.setLength(0);
                        }
                        current = applyLegacyCode(current, code);
                        i += 2;
                        continue;
                    }
                }
            }
            buf.append(raw.charAt(i));
            i++;
        }
        // Flush remaining text
        if (!buf.isEmpty()) {
            out.append(Component.literal(buf.toString()).setStyle(current));
        }
        return current;
    }

    /**
     * Applies a single legacy §-code character to the given style.
     * Handles color codes (0-9, a-f), formatting codes (k-o), and reset (r).
     */
    @Unique
    private Style applyLegacyCode(Style style, char code) {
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
            default  -> style;
        };
    }

    @Unique
    private String stripKnownMarkers(String text) {
        if (text == null || text.isEmpty()) return "";
        return text.replace(StorageConfig.INDICATOR, "")
                .replace(StorageConfig.INDICATOR.trim(), "")
                .replace(StorageConfig.SERVER_COLOR_MARKER, "")
                .replace(StorageConfig.SERVER_COLOR_MARKER.trim(), "");
    }

    @Unique
    private MutableComponent rebuildWithNewSiblings(Component text, Style inheritedStyle) {
        List<Component> siblings = text.getSiblings();
        if (siblings.isEmpty()) return asMutable(text);

        Style effectiveStyle = resolveStyle(inheritedStyle, text.getStyle());

        boolean anyChanged = false;
        List<MutableComponent> newSiblings = new ArrayList<>(siblings.size());
        for (Component sibling : siblings) {
            MutableComponent processed = replaceNamesInTree(sibling, effectiveStyle);
            newSiblings.add(processed);
            if (processed != sibling) anyChanged = true;
        }

        // If nothing changed, return the original object to preserve identity
        // and avoid unnecessary reconstruction that could lose subtle state.
        if (!anyChanged) return asMutable(text);

        MutableComponent rebuilt = text.plainCopy().setStyle(text.getStyle());
        for (MutableComponent s : newSiblings) {
            rebuilt.append(s);
        }
        return rebuilt;
    }

    /**
     * Like {@link #rebuildWithNewSiblings} but used for nodes that carry
     * interactive events (ClickEvent / HoverEvent).  Processes siblings
     * recursively and, if anything changed, rebuilds the node while
     * preserving the original interactive style so that click-to-reply,
     * hover-to-show-player-info, etc. are not lost.
     */
    @Unique
    private MutableComponent rebuildWithNewSiblingsPreserveInteractive(Component text, Style inheritedStyle) {
        List<Component> siblings = text.getSiblings();
        if (siblings.isEmpty()) return asMutable(text);

        Style effectiveStyle = resolveStyle(inheritedStyle, text.getStyle());

        boolean anyChanged = false;
        List<MutableComponent> newSiblings = new ArrayList<>(siblings.size());
        for (Component sibling : siblings) {
            MutableComponent processed = replaceNamesInTree(sibling, effectiveStyle);
            newSiblings.add(processed);
            if (processed != sibling) anyChanged = true;
        }

        if (!anyChanged) return asMutable(text);

        // Rebuild: keep the original content and style (including interactive events)
        MutableComponent rebuilt = text.plainCopy().setStyle(text.getStyle());
        for (MutableComponent s : newSiblings) {
            rebuilt.append(s);
        }
        return rebuilt;
    }

    @Unique
    private boolean customnickname$containsOwnMarkers(Component text) {
        if (text == null) return false;
        return customnickname$containsOwnMarkers(text.getString())
                || customnickname$hasEffects(text);
    }

    @Unique
    private boolean customnickname$hasEffects(Component text) {
        if (text == null) return false;
        Style style = text.getStyle();
        if (style != null
                && !dev.dasuro.customnickname.effect.EffectStyleAccess.of(style)
                        .customnickname$getEffects().isEmpty()) {
            return true;
        }
        for (Component sibling : text.getSiblings()) {
            if (customnickname$hasEffects(sibling)) {
                return true;
            }
        }
        return false;
    }

    @Unique
    private boolean customnickname$containsOwnMarkers(String text) {
        if (text == null || text.isEmpty()) return false;

        String indicator = StorageConfig.INDICATOR;
        if (indicator != null && !indicator.isBlank()) {
            String trimmed = indicator.trim();
            if (!trimmed.isEmpty() && text.contains(trimmed)) {
                return true;
            }
        }

        String marker = StorageConfig.SERVER_COLOR_MARKER;
        if (marker != null && !marker.isBlank()) {
            String trimmed = marker.trim();
            if (!trimmed.isEmpty() && text.contains(trimmed)) {
                return true;
            }
        }

        return false;
    }

    @Unique
    private MutableComponent replaceGradientNameInDirectSiblings(Component parent, Style inheritedStyle) {
        if (parent == null
                || customnickname$containsOwnMarkers(parent)
                || containsLegacyFormatting(parent)) {
            return null;
        }

        List<Component> siblings = parent.getSiblings();

        if (siblings.isEmpty()) {
            return null;
        }

        List<DirectTextPiece> pieces = new ArrayList<>();
        StringBuilder visibleText = new StringBuilder();

        for (Component sibling : siblings) {
            if (!collectFlatTextPieces(sibling, inheritedStyle, pieces, visibleText)) {
                return null;
            }
        }

        if (visibleText.isEmpty()) {
            return null;
        }

        List<NickEntry> entries = new ArrayList<>(NickConfig.getAll().values());

        entries.removeIf(entry ->
                entry == null
                        || entry.username == null
                        || entry.username.isBlank()
        );

        if (entries.isEmpty()) {
            return null;
        }

        entries.sort(
                Comparator.comparingInt(
                        (NickEntry entry) -> entry.username.length()
                ).reversed()
        );

        String visible = visibleText.toString();
        List<DirectGradientMatch> matches = new ArrayList<>();

        int cursor = 0;

        while (cursor < visible.length()) {
            NickEntry matchedEntry = null;
            int matchedEnd = -1;

            for (NickEntry entry : entries) {
                String username = entry.username;
                int end = cursor + username.length();

                if (end > visible.length()) {
                    continue;
                }

                if (!visible.regionMatches(true, cursor, username, 0, username.length())) {
                    continue;
                }

                if (!isNameBoundary(visible, cursor, end)) {
                    continue;
                }

                matchedEntry = entry;
                matchedEnd = end;
                break;
            }

            if (matchedEntry != null) {
                matches.add(new DirectGradientMatch(cursor, matchedEnd, matchedEntry));

                cursor = matchedEnd;
            } else {
                cursor++;
            }
        }

        if (matches.isEmpty()) {
            return null;
        }

        MutableComponent rebuilt = parent.plainCopy()
                .setStyle(parent.getStyle());

        int previousEnd = 0;

        for (DirectGradientMatch match : matches) {
            appendDirectRange(rebuilt, pieces, previousEnd, match.start(), inheritedStyle);

            // Den ursprünglichen Namen mitsamt den einzelnen Server-Farben
            // zusammensetzen. ColorParser kann daraus den Verlauf übernehmen.
            MutableComponent originalGradientName = Component.empty();

            for (DirectTextPiece piece : pieces) {
                boolean overlaps = match.start() < piece.end()
                        && match.end() > piece.start();

                if (!overlaps) {
                    continue;
                }

                int partStart = Math.max(piece.start(), match.start());
                int partEnd = Math.min(piece.end(), match.end());

                if (partStart < partEnd) {
                    originalGradientName.append(
                            copyDirectTextRange(piece, partStart, partEnd)
                    );
                }
            }

            MutableComponent nickname = ColorParser.buildNick(
                    match.entry(),
                    originalGradientName
            );

            NickDisplayBuilder.appendServerColorMarker(nickname, match.entry(), originalGradientName, null);

            rebuilt.append(nickname);

            previousEnd = match.end();
        }

        appendDirectRange(rebuilt, pieces, previousEnd, visible.length(), inheritedStyle);

        return rebuilt;
    }

    @Unique
    private boolean collectFlatTextPieces(
            Component component,
            Style inheritedStyle,
            List<DirectTextPiece> pieces,
            StringBuilder visibleText
    ) {
        if (!(component.getContents() instanceof PlainTextContents plain)) {
            return false;
        }

        Style effectiveStyle = resolveStyle(
                inheritedStyle,
                component.getStyle()
        );

        String ownText = plain.text();

        if (!ownText.isEmpty()) {
            int start = visibleText.length();

            visibleText.append(ownText);

            int end = visibleText.length();

            pieces.add(new DirectTextPiece(ownText, start, end, effectiveStyle));
        }

        for (Component sibling : component.getSiblings()) {
            if (!collectFlatTextPieces(sibling, effectiveStyle, pieces, visibleText)) {
                return false;
            }
        }

        return true;
    }

    @Unique
    private void appendDirectRange(
            MutableComponent out,
            List<DirectTextPiece> pieces,
            int start,
            int end,
            Style inheritedStyle
    ) {
        if (start >= end) {
            return;
        }

        for (DirectTextPiece piece : pieces) {
            boolean overlaps = start < piece.end() && end > piece.start();

            if (!overlaps) {
                continue;
            }

            int partStart = Math.max(start, piece.start());
            int partEnd = Math.min(end, piece.end());

            if (partStart < partEnd) {
                out.append(copyDirectTextRange(piece, partStart, partEnd));
            }
        }
    }

    @Unique
    private MutableComponent copyDirectTextRange(
            DirectTextPiece piece,
            int absoluteStart,
            int absoluteEnd
    ) {
        int localStart = absoluteStart - piece.start();
        int localEnd = absoluteEnd - piece.start();

        localStart = Math.max(
                0,
                Math.min(localStart, piece.text().length())
        );
        localEnd = Math.max(
                localStart,
                Math.min(localEnd, piece.text().length())
        );

        return Component.literal(
                piece.text().substring(localStart, localEnd)
        ).setStyle(piece.style());
    }

    @Unique
    private record DirectTextPiece(String text, int start, int end, Style style) { }

    @Unique
    private record DirectGradientMatch(int start, int end, NickEntry entry) { }

    @Unique
    private boolean isNameBoundary(String text, int start, int end) {
        boolean validBefore = start == 0
                || !isMinecraftNameCharacter(text.charAt(start - 1));

        boolean validAfter = end >= text.length()
                || !isMinecraftNameCharacter(text.charAt(end));

        return validBefore && validAfter;
    }

    @Unique
    private boolean isMinecraftNameCharacter(char character) {
        return (character >= 'A' && character <= 'Z')
                || (character >= 'a' && character <= 'z')
                || (character >= '0' && character <= '9')
                || character == '_';
    }

    @Unique
    private boolean containsLegacyFormatting(Component component) {
        if (component == null) {
            return false;
        }

        if (component.getContents() instanceof PlainTextContents plain
                && plain.text().indexOf('§') >= 0) {
            return true;
        }

        for (Component sibling : component.getSiblings()) {
            if (containsLegacyFormatting(sibling)) {
                return true;
            }
        }

        return false;
    }
}
