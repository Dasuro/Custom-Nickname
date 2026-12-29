package dev.dasuro.customnickname.util;

import dev.dasuro.customnickname.config.NickConfig;
import dev.dasuro.customnickname.config.NickEntry;
import dev.dasuro.customnickname.config.StorageConfig;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.contents.ObjectContents;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.scores.PlayerTeam;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class NickDisplayBuilder {

    private static final String MC_NAME_CHARS = "[A-Za-z0-9_]";

    private static int cachedConfigVersion = -1;
    private static Pattern cachedNamePattern = null;
    private static Map<String, NickEntry> cachedEntriesByLowerName = Map.of();

    private NickDisplayBuilder() {
    }

    public static MutableComponent buildStyledBaseName(String currentName, Component styleSource, PlayerTeam team) {
        String safeName = currentName != null ? currentName : "";

        MutableComponent styledName = extractStyledNameComponent(styleSource, safeName);
        if (styledName != null && !styledName.getString().isEmpty()) {
            return styledName;
        }

        if (team != null) {
            return team.getColor()
                    .<MutableComponent>map(color ->
                            Component.literal(safeName)
                                    .withStyle(style ->
                                            style.withColor(
                                                    color.textColor()
                                            )
                                    )
                    )
                    .orElseGet(() -> Component.literal(safeName));
        }

        return Component.literal(safeName);
    }

    public static MutableComponent buildDisplay(NickEntry nick, PlayerTeam team, MutableComponent nickComponent) {
        return buildDisplay(nick, team, nickComponent, null);
    }

    public static MutableComponent buildDisplay(NickEntry nick, PlayerTeam team, MutableComponent nickComponent, MutableComponent serverOriginalName) {
        MutableComponent full = Component.empty();

        if (team != null && nick.showPrefix) {
            full.append(team.getPlayerPrefix());
        }

        full.append(nickComponent);

        if (team != null && nick.showSuffix) {
            full.append(team.getPlayerSuffix());
        }

        appendServerColorMarker(full, nick, serverOriginalName, team);

        if (StorageConfig.isShowIndicator()) {
            full.append(
                    Component.literal(StorageConfig.INDICATOR)
                            .withColor(0xFFFF00)
            );
        }

        return full;
    }

    public static MutableComponent replaceInOriginalOrFallback(MutableComponent original, String currentName, NickEntry nick, PlayerTeam team, boolean keepOriginalWhenNameNotFound, boolean strictHideAffixesWhenDisabled) {
        if (currentName == null || currentName.isBlank()) {
            return buildDisplay(nick, team, ColorParser.buildNick(nick, Component.literal("")));
        }

        if (isAlreadyProcessed(original)) {
            return original.copy();
        }

        boolean allowMissingTeamAffixesFallback = !keepOriginalWhenNameNotFound;
        MutableComponent replaced = replaceInsideOriginal(original, currentName, nick, team, allowMissingTeamAffixesFallback, strictHideAffixesWhenDisabled);
        if (replaced != null) {
            return replaced;
        }

        if (keepOriginalWhenNameNotFound && original != null) {
            if (StorageConfig.isTabTextFallback()) {
                MutableComponent textMatched = replaceConfiguredNamesInComponent(original, team);
                if (textMatched != null) {
                    return textMatched;
                }
            }
            if (strictHideAffixesWhenDisabled
                    && (!nick.showPrefix || !nick.showSuffix)) {
                MutableComponent baseName = buildStyledBaseName(currentName, original, team);
                MutableComponent nickComponent = ColorParser.buildNick(nick, baseName);
                return buildDisplay(nick, team, nickComponent, baseName);
            }
            return original;
        }

        MutableComponent baseName = buildStyledBaseName(currentName, original, team);
        MutableComponent nickComponent = ColorParser.buildNick(nick, baseName);

        return buildDisplay(nick, team, nickComponent, baseName);
    }

    public static String extractSearchableText(Component text) {
        if (text == null) {
            return "";
        }
        List<FlattenedToken> tokens = new ArrayList<>();
        flattenTokens(text, Style.EMPTY, tokens, new int[]{0});
        StringBuilder rawBuilder = new StringBuilder();
        for (FlattenedToken token : tokens) {
            if (token instanceof StyledSegment seg) {
                rawBuilder.append(seg.text());
            }
        }
        return rawBuilder.toString();
    }

    /**
     * Fallback replacer for server-generated/fake tab list entries whose UUID or
     * GameProfile name does not match a configured player entry. Replaces all
     * standalone configured usernames in one pass while preserving surrounding
     * server text, styles, and inline object components (e.g. player heads).
     *
     * @return the rebuilt component, or {@code null} if no configured username matched.
     */
    public static MutableComponent replaceConfiguredNamesInComponent(MutableComponent original, PlayerTeam team) {
        if (original == null || isAlreadyProcessed(original)) {
            return null;
        }

        ensureNameCache();
        Pattern pattern = cachedNamePattern;
        Map<String, NickEntry> entriesByLowerName = cachedEntriesByLowerName;
        if (pattern == null || entriesByLowerName.isEmpty()) {
            return null;
        }

        List<FlattenedToken> tokens = new ArrayList<>();
        flattenTokens(original, Style.EMPTY, tokens, new int[]{0});
        if (tokens.isEmpty()) {
            return null;
        }

        StringBuilder rawBuilder = new StringBuilder();
        for (FlattenedToken token : tokens) {
            if (token instanceof StyledSegment seg) {
                rawBuilder.append(seg.text());
            }
        }

        String raw = rawBuilder.toString();
        if (raw.isEmpty()) {
            return null;
        }

        Matcher matcher = pattern.matcher(raw);
        List<NameMatch> matches = null;
        while (matcher.find()) {
            String key = matcher.group(1).toLowerCase(Locale.ROOT);
            NickEntry entry = entriesByLowerName.get(key);
            if (entry == null) {
                continue;
            }
            if (matches == null) {
                matches = new ArrayList<>();
            }
            matches.add(new NameMatch(matcher.start(1), matcher.end(1), entry));
        }

        if (matches == null || matches.isEmpty()) {
            return null;
        }

        MutableComponent result = Component.empty();
        int pos = 0;
        int mi = 0;

        for (FlattenedToken token : tokens) {
            if (token instanceof ObjectSegment obj) {
                while (mi < matches.size() && matches.get(mi).end() <= obj.rawPos()) {
                    mi++;
                }
                boolean insideMatch = mi < matches.size()
                        && obj.rawPos() > matches.get(mi).start()
                        && obj.rawPos() < matches.get(mi).end();
                if (!insideMatch) {
                    result.append(obj.component().copy());
                }
                continue;
            }

            StyledSegment seg = (StyledSegment) token;
            int segStart = pos;
            int segEnd = pos + seg.text().length();
            pos = segEnd;

            int cursor = segStart;
            while (cursor < segEnd) {
                while (mi < matches.size() && matches.get(mi).end() <= cursor) {
                    mi++;
                }

                if (mi >= matches.size() || segEnd <= matches.get(mi).start()) {
                    result.append(
                            Component.literal(seg.text().substring(cursor - segStart))
                                    .setStyle(seg.style())
                    );
                    break;
                }

                NameMatch match = matches.get(mi);
                if (cursor < match.start()) {
                    result.append(
                            Component.literal(seg.text().substring(cursor - segStart, match.start() - segStart))
                                    .setStyle(seg.style())
                    );
                    cursor = match.start();
                }

                if (cursor == match.start()) {
                    MutableComponent baseName = reconstructRange(tokens, match.start(), match.end(), false, false);
                    if (baseName == null || baseName.getString().isEmpty()) {
                        baseName = buildStyledBaseName(match.entry().username, null, team);
                    }
                    MutableComponent nickComponent = ColorParser.buildNick(match.entry(), baseName);
                    result.append(nickComponent);
                    appendServerColorMarker(result, match.entry(), baseName, team);
                }

                cursor = Math.min(segEnd, match.end());
                if (cursor == match.end()) {
                    mi++;
                }
            }
        }

        if (StorageConfig.isShowIndicator()) {
            result.append(
                    Component.literal(StorageConfig.INDICATOR)
                            .withColor(0xFFFF00)
            );
        }

        return result;
    }

    private static void ensureNameCache() {
        int currentVersion = NickConfig.getVersion();
        if (cachedConfigVersion == currentVersion) {
            return;
        }

        Map<String, NickEntry> all = NickConfig.getAll();
        if (all.isEmpty()) {
            cachedEntriesByLowerName = Map.of();
            cachedNamePattern = null;
            cachedConfigVersion = currentVersion;
            return;
        }

        List<NickEntry> candidates = new ArrayList<>();
        Map<String, NickEntry> byLower = new HashMap<>();
        for (NickEntry entry : all.values()) {
            if (entry == null || entry.username == null || entry.username.isBlank()) {
                continue;
            }
            String lower = entry.username.toLowerCase(Locale.ROOT);
            if (!byLower.containsKey(lower)) {
                byLower.put(lower, entry);
                candidates.add(entry);
            }
        }

        if (candidates.isEmpty()) {
            cachedEntriesByLowerName = Map.of();
            cachedNamePattern = null;
            cachedConfigVersion = currentVersion;
            return;
        }

        candidates.sort(Comparator.comparingInt((NickEntry e) -> e.username.length()).reversed());
        List<String> quoted = new ArrayList<>(candidates.size());
        for (NickEntry entry : candidates) {
            quoted.add(Pattern.quote(entry.username));
        }

        cachedEntriesByLowerName = byLower;
        cachedNamePattern = Pattern.compile(
                "(?i)(?<!" + MC_NAME_CHARS + ")(" + String.join("|", quoted) + ")(?!" + MC_NAME_CHARS + ")"
        );
        cachedConfigVersion = currentVersion;
    }

    private static MutableComponent replaceInsideOriginal(MutableComponent original, String currentName, NickEntry nick, PlayerTeam team, boolean allowMissingTeamAffixesFallback, boolean strictHideAffixesWhenDisabled) {
        if (original == null || currentName == null || currentName.isBlank()) {
            return null;
        }

        List<FlattenedToken> tokens = new ArrayList<>();
        flattenTokens(original, Style.EMPTY, tokens, new int[]{0});
        if (tokens.isEmpty()) return null;

        StringBuilder rawBuilder = new StringBuilder();
        for (FlattenedToken token : tokens) {
            if (token instanceof StyledSegment seg) {
                rawBuilder.append(seg.text());
            }
        }

        String raw = rawBuilder.toString();
        if (raw.isEmpty()) return null;

        int start = findStandaloneName(raw, currentName);
        if (start < 0) return null;
        int end = start + currentName.length();

        MutableComponent baseName;
        MutableComponent extractedName = reconstructRange(tokens, start, end, false, false);
        if (extractedName != null && !extractedName.getString().isEmpty()) {
            baseName = extractedName;
        } else {
            baseName = buildStyledBaseName(currentName, null, team);
        }

        String beforeName = raw.substring(0, start);
        String afterName = raw.substring(end);
        boolean hasPrefixObjects = hasObjectInRange(tokens, 0, start);
        boolean hasSuffixObjects = hasObjectInRange(tokens, end, raw.length());
        String teamPrefix = team != null
                ? team.getPlayerPrefix().getString()
                : "";
        String teamSuffix = team != null
                ? team.getPlayerSuffix().getString()
                : "";

        MutableComponent result = Component.empty();

        if (nick.showPrefix) {
            if (!beforeName.isEmpty() || hasPrefixObjects) {
                result.append(reconstructRange(tokens, 0, start, true, true));
            } else if (allowMissingTeamAffixesFallback
                    && team != null
                    && !teamPrefix.isEmpty()) {
                result.append(team.getPlayerPrefix());
            }
        } else if (!beforeName.isEmpty() && !strictHideAffixesWhenDisabled) {
            String nonPrefix = removeLeadingTeamPart(beforeName, teamPrefix);
            if (!nonPrefix.isEmpty()) {
                int nonPrefixStart = start - nonPrefix.length();
                if (nonPrefixStart >= 0) {
                    result.append(reconstructRange(tokens, nonPrefixStart, start, true, true));
                }
            }
        }

        result.append(ColorParser.buildNick(nick, baseName));

        if (nick.showSuffix) {
            if (!afterName.isEmpty() || hasSuffixObjects) {
                result.append(reconstructRange(tokens, end, raw.length(), true, true));
            } else if (allowMissingTeamAffixesFallback
                    && team != null
                    && !teamSuffix.isEmpty()) {
                result.append(team.getPlayerSuffix());
            }
        } else if (!afterName.isEmpty() && !strictHideAffixesWhenDisabled) {
            String nonSuffix = removeLeadingTeamPart(afterName, teamSuffix);
            if (!nonSuffix.isEmpty()) {
                int nonSuffixStart = raw.length() - nonSuffix.length();
                if (nonSuffixStart >= end) {
                    result.append(
                            reconstructRange(
                                    tokens,
                                    nonSuffixStart,
                                    raw.length(),
                                    true,
                                    true
                            )
                    );
                }
            }
        }

        appendServerColorMarker(result, nick, baseName, team);

        if (StorageConfig.isShowIndicator()) {
            result.append(
                    Component.literal(StorageConfig.INDICATOR)
                            .withColor(0xFFFF00)
            );
        }

        return result;
    }

    private static String removeLeadingTeamPart(String text, String teamPart) {
        if (text == null
                || text.isEmpty()
                || teamPart == null
                || teamPart.isEmpty()) {
            return text;
        }

        if (text.startsWith(teamPart)) {
            return text.substring(teamPart.length());
        }

        String trimmedTeam = teamPart.trim();
        if (!trimmedTeam.isEmpty() && text.startsWith(trimmedTeam)) {
            return text.substring(trimmedTeam.length());
        }

        int ws = 0;
        while (ws < text.length() && Character.isWhitespace(text.charAt(ws))) {
            ws++;
        }

        if (ws > 0) {
            String noLeadingWs = text.substring(ws);
            if (noLeadingWs.startsWith(teamPart)) {
                return noLeadingWs.substring(teamPart.length());
            }
            if (!trimmedTeam.isEmpty() && noLeadingWs.startsWith(trimmedTeam)) {
                return noLeadingWs.substring(trimmedTeam.length());
            }
        }

        return text;
    }

    private static int findStandaloneName(String raw, String name) {
        String rawLower = raw.toLowerCase(Locale.ROOT);
        String nameLower = name.toLowerCase(Locale.ROOT);

        int index = rawLower.indexOf(nameLower);
        while (index >= 0) {
            int end = index + name.length();
            boolean leftOk = isLeftBoundary(raw, index);
            boolean rightOk = isRightBoundary(raw, end);
            if (leftOk && rightOk) return index;
            index = rawLower.indexOf(nameLower, index + 1);
        }
        return -1;
    }

    private static boolean isLeftBoundary(String raw, int index) {
        return index <= 0 || !isNameChar(raw.charAt(index - 1));
    }

    private static boolean isRightBoundary(String raw, int index) {
        return index >= raw.length() || !isNameChar(raw.charAt(index));
    }

    private static boolean isNameChar(char c) {
        return (c >= 'A' && c <= 'Z')
                || (c >= 'a' && c <= 'z')
                || (c >= '0' && c <= '9')
                || c == '_';
    }

    private static void flattenText(Component text, List<StyledSegment> out) {
        List<FlattenedToken> tokens = new ArrayList<>();
        flattenTokens(text, Style.EMPTY, tokens, new int[]{0});
        for (FlattenedToken token : tokens) {
            if (token instanceof StyledSegment seg) {
                out.add(seg);
            }
        }
    }

    private static void flattenTokens(Component text, Style inheritedStyle, List<FlattenedToken> out, int[] rawLength) {
        if (text == null) return;

        Style effectiveStyle = resolveStyle(inheritedStyle, text.getStyle());

        if (text.getContents() instanceof PlainTextContents plain) {
            appendFormattedLiteral(plain.text(), effectiveStyle, out, rawLength);
        } else if (text.getContents() instanceof ObjectContents) {
            // Preserve inline object components (e.g. player head sprites / atlas sprites)
            // verbatim instead of flattening them to fallback text like "[unknown player head]".
            out.add(new ObjectSegment(text.plainCopy().setStyle(effectiveStyle), rawLength[0]));
        } else if (text.getContents() instanceof TranslatableContents tc) {
            Object[] args = tc.getArgs();
            if (args != null && args.length > 0) {
                for (Object arg : args) {
                    if (arg instanceof Component argText) {
                        flattenTokens(argText, effectiveStyle, out, rawLength);
                    } else if (arg instanceof String argStr
                            && !argStr.isEmpty()) {
                        appendFormattedLiteral(argStr, effectiveStyle, out, rawLength);
                    }
                }
            } else if (tc.getFallback() != null && !tc.getFallback().isEmpty()) {
                appendFormattedLiteral(tc.getFallback(), effectiveStyle, out, rawLength);
            }
        } else {
            String fallback = text.plainCopy().getString();
            if (fallback != null && !fallback.isEmpty()) {
                appendFormattedLiteral(fallback, effectiveStyle, out, rawLength);
            }
        }

        for (Component sibling : text.getSiblings()) {
            flattenTokens(sibling, effectiveStyle, out, rawLength);
        }
    }

    private static boolean hasObjectInRange(List<FlattenedToken> tokens, int start, int end) {
        for (FlattenedToken token : tokens) {
            if (token instanceof ObjectSegment obj && obj.rawPos() >= start && obj.rawPos() <= end) {
                return true;
            }
        }
        return false;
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

    private static void appendFormattedLiteral(String raw, Style baseStyle, List<FlattenedToken> out, int[] rawLength) {
        if (raw == null || raw.isEmpty()) return;

        Style current = baseStyle != null ? baseStyle : Style.EMPTY;

        if (raw.indexOf('§') == -1) {
            out.add(new StyledSegment(raw, current));
            rawLength[0] += raw.length();
            return;
        }

        StringBuilder buf = new StringBuilder();
        int i = 0;
        while (i < raw.length()) {
            if (raw.charAt(i) == '§') {
                int hexColor = parseHexColorAt(raw, i);
                if (hexColor >= 0) {
                    flushStyledSegment(out, buf, current, rawLength);
                    current = current.withColor(TextColor.fromRgb(hexColor));
                    i += 14;
                    continue;
                }

                if (i + 1 < raw.length()) {
                    char code = Character.toLowerCase(raw.charAt(i + 1));
                    if (isLegacySectionCode(code)) {
                        flushStyledSegment(out, buf, current, rawLength);
                        current = applyLegacyCode(current, code);
                        i += 2;
                        continue;
                    }
                }
            }

            buf.append(raw.charAt(i));
            i++;
        }

        flushStyledSegment(out, buf, current, rawLength);
    }

    private static void flushStyledSegment(
            List<FlattenedToken> out,
            StringBuilder buf,
            Style style,
            int[] rawLength
    ) {
        if (buf.length() == 0) return;
        String text = buf.toString();
        out.add(new StyledSegment(text, style));
        rawLength[0] += text.length();
        buf.setLength(0);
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

    private static int parseHexColorAt(String raw, int index) {
        if (raw == null || index < 0 || index + 13 >= raw.length()) {
            return -1;
        }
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

    private static Style applyLegacyCode(Style style, char code) {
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

    private static MutableComponent extractStyledNameComponent(
            Component text,
            String currentName
    ) {
        if (text == null || currentName == null || currentName.isBlank()) {
            return null;
        }

        List<StyledSegment> segments = new ArrayList<>();
        flattenText(text, segments);
        if (segments.isEmpty()) return null;

        StringBuilder rawBuilder = new StringBuilder();
        for (StyledSegment seg : segments) {
            rawBuilder.append(seg.text());
        }

        String raw = rawBuilder.toString();
        if (raw.isEmpty()) return null;

        int start = findStandaloneName(raw, currentName);
        if (start < 0) return null;

        return reconstructRange(segments, start, start + currentName.length());
    }

    private static MutableComponent reconstructRange(List<FlattenedToken> tokens, int start, int end, boolean includeStartObjects, boolean includeEndObjects) {
        MutableComponent result = Component.empty();
        int pos = 0;

        for (FlattenedToken token : tokens) {
            if (token instanceof ObjectSegment obj) {
                int objPos = obj.rawPos();
                boolean inside = objPos > start && objPos < end;
                boolean atStart = includeStartObjects && objPos == start;
                boolean atEnd = includeEndObjects && objPos == end;
                if (inside || atStart || atEnd) {
                    result.append(obj.component().copy());
                }
                continue;
            }

            StyledSegment seg = (StyledSegment) token;
            int segStart = pos;
            int segEnd = pos + seg.text().length();
            pos = segEnd;

            if (segEnd <= start || segStart >= end) continue;

            int from = Math.max(start - segStart, 0);
            int to = Math.min(end - segStart, seg.text().length());
            if (from < to) {
                result.append(
                        Component.literal(seg.text().substring(from, to))
                                .setStyle(seg.style())
                );
            }
        }

        return result;
    }

    private static MutableComponent reconstructRange(List<StyledSegment> segments, int start, int end) {
        MutableComponent result = Component.empty();
        int pos = 0;

        for (StyledSegment seg : segments) {
            int segStart = pos;
            int segEnd = pos + seg.text().length();
            pos = segEnd;

            if (segEnd <= start) continue;
            if (segStart >= end) break;

            int from = Math.max(start - segStart, 0);
            int to = Math.min(end - segStart, seg.text().length());
            if (from < to) {
                result.append(
                        Component.literal(seg.text().substring(from, to))
                                .setStyle(seg.style())
                );
            }
        }

        return result;
    }

    private static Style extractFirstStyle(Component text) {
        if (text == null) return Style.EMPTY;

        List<StyledSegment> segments = new ArrayList<>();
        flattenText(text, segments);

        for (StyledSegment seg : segments) {
            if (!seg.text().isEmpty()
                    && seg.style() != null
                    && !seg.style().equals(Style.EMPTY)) {
                return seg.style();
            }
        }

        return Style.EMPTY;
    }

    public static boolean shouldShowServerColorMarker(NickEntry nick) {
        if (nick == null || !StorageConfig.isShowServerColorMarker()) {
            return false;
        }
        if (nick.rainbow || nick.hasEffect("grad")) return true;
        return ColorParser.hasActualColorCodes(nick.nickname)
                || ColorParser.hasColorfulEffectTag(nick.nickname);
    }

    public static void appendServerColorMarker(MutableComponent out, NickEntry nick, Component serverOriginalName, PlayerTeam team) {
        if (out == null || !shouldShowServerColorMarker(nick)) return;

        Integer color = null;

        Style nameStyle = extractFirstStyle(serverOriginalName);
        if (nameStyle != null
                && nameStyle != Style.EMPTY
                && nameStyle.getColor() != null) {
            color = nameStyle.getColor().getValue();
        }

        if (color == null && team != null) {
            color = team.getColor()
                    .map(teamColor -> teamColor.textColor())
                    .filter(Objects::nonNull)
                    .map(textColor -> textColor.getValue())
                    .orElse(null);
        }

        MutableComponent marker = Component.literal(
                StorageConfig.SERVER_COLOR_MARKER
        );
        if (color != null) {
            marker = marker.withColor(color);
        }

        out.append(marker);
    }

    private static boolean isAlreadyProcessed(Component text) {
        if (text == null) return false;

        String raw = text.getString();
        if (raw == null || raw.isEmpty()) return false;

        String indicator = StorageConfig.INDICATOR;
        if (indicator != null && !indicator.isBlank()) {
            String trimmed = indicator.trim();
            if (!trimmed.isEmpty() && raw.contains(trimmed)) {
                return true;
            }
        }

        String marker = StorageConfig.SERVER_COLOR_MARKER;
        if (marker != null && !marker.isBlank()) {
            String trimmed = marker.trim();
            if (!trimmed.isEmpty() && raw.contains(trimmed)) {
                return true;
            }
        }

        return false;
    }

    private sealed interface FlattenedToken permits StyledSegment, ObjectSegment {
    }

    private record StyledSegment(String text, Style style) implements FlattenedToken {
    }

    private record ObjectSegment(Component component, int rawPos) implements FlattenedToken {
    }

    private record NameMatch(int start, int end, NickEntry entry) {
    }
}