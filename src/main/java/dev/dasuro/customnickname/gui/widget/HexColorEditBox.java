package dev.dasuro.customnickname.gui.widget;

import dev.dasuro.customnickname.config.NickEntry;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/**
 * {@link EditBox} restricted to an optional leading {@code #} followed by at most
 * 6 hexadecimal digits ({@code 0-9}, {@code A-F}, {@code a-f}).
 */
public class HexColorEditBox extends EditBox {
    public static final int MAX_HEX_DIGITS = 6;
    public static final int MAX_LENGTH_WITH_HASH = MAX_HEX_DIGITS + 1;

    public HexColorEditBox(Font font, int x, int y, int width, int height, Component message) {
        super(font, x, y, width, height, message);
        super.setMaxLength(MAX_LENGTH_WITH_HASH);
    }

    @Override
    public void setMaxLength(int maxLength) {
        super.setMaxLength(Math.min(maxLength, MAX_LENGTH_WITH_HASH));
    }

    @Override
    public void setValue(String value) {
        super.setValue(sanitizePartialHex(value));
    }

    @Override
    public void insertText(String text) {
        if (text == null) {
            return;
        }
        // Allow empty insertText (used by EditBox for Cut / Ctrl+X to delete selection).
        if (text.isEmpty()) {
            super.insertText(text);
            return;
        }

        String current = this.getValue();
        int[] selection = computeSelectionRange(current);
        String prefix = current.substring(0, selection[0]);
        String suffix = current.substring(selection[1]);

        boolean allowHash = prefix.isEmpty() && !suffix.startsWith("#");
        int remainingDigits = MAX_HEX_DIGITS - countHexDigits(prefix) - countHexDigits(suffix);
        String filtered = filterInsert(text, allowHash, remainingDigits);

        if (filtered.isEmpty()) {
            return;
        }
        super.insertText(filtered);
    }

    public boolean hasValidHex() {
        return NickEntry.isValidHex(this.getValue());
    }

    public Integer parseArgbOrNull() {
        return parseArgbOrNull(this.getValue());
    }

    public static Integer parseArgbOrNull(String raw) {
        if (!NickEntry.isValidHex(raw)) {
            return null;
        }
        String digits = raw.trim();
        if (digits.startsWith("#")) {
            digits = digits.substring(1);
        }
        try {
            return 0xFF000000 | Integer.parseInt(digits, 16);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    public static String sanitizePartialHex(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        return filterInsert(raw, true, MAX_HEX_DIGITS);
    }

    private int[] computeSelectionRange(String current) {
        int cursor = Math.clamp(this.getCursorPosition(), 0, current.length());
        String highlighted = this.getHighlighted();
        if (highlighted == null || highlighted.isEmpty()) {
            return new int[]{cursor, cursor};
        }
        int len = highlighted.length();
        if (cursor >= len && current.regionMatches(cursor - len, highlighted, 0, len)) {
            return new int[]{cursor - len, cursor};
        }
        if (cursor + len <= current.length() && current.regionMatches(cursor, highlighted, 0, len)) {
            return new int[]{cursor, cursor + len};
        }
        return new int[]{cursor, cursor};
    }

    private static String filterInsert(String raw, boolean allowHash, int maxDigits) {
        String trimmed = raw.trim();
        StringBuilder out = new StringBuilder(Math.min(trimmed.length(), MAX_LENGTH_WITH_HASH));
        boolean canTakeHash = allowHash;
        int digitsAdded = 0;

        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (c == '#' && canTakeHash && out.isEmpty()) {
                out.append('#');
                canTakeHash = false;
                continue;
            }
            canTakeHash = false;
            if (isHexDigit(c) && digitsAdded < maxDigits) {
                out.append(c);
                digitsAdded++;
            }
        }
        return out.toString();
    }

    private static int countHexDigits(String text) {
        int count = 0;
        for (int i = 0; i < text.length(); i++) {
            if (isHexDigit(text.charAt(i))) {
                count++;
            }
        }
        return count;
    }

    private static boolean isHexDigit(char c) {
        return (c >= '0' && c <= '9')
                || (c >= 'A' && c <= 'F')
                || (c >= 'a' && c <= 'f');
    }
}
