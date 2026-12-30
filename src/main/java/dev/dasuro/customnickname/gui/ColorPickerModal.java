package dev.dasuro.customnickname.gui;

import dev.dasuro.customnickname.config.NickEntry;
import dev.dasuro.customnickname.gui.widget.HexColorEditBox;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.sdl.SDLKeycode;

import java.util.Locale;
import java.util.function.Consumer;

/**
 * Compact HSV color picker modal with a Saturation/Value square, vertical Hue bar,
 * old/new comparison swatch, and synchronized {@link HexColorEditBox}.
 */
public final class ColorPickerModal {
    private static final String I18N_BASE = "gui.customnickname.effects.picker.";

    private static final int BOX_PADDING = 8;
    private static final int TITLE_GAP = 6;
    private static final int BAR_GAP = 6;
    private static final int HUE_BAR_WIDTH = 14;
    private static final int ROW_GAP = 6;
    private static final int CONTROL_HEIGHT = 18;
    private static final int SWATCH_WIDTH = 34;
    private static final int BUTTON_HEIGHT = 20;
    private static final int BUTTON_GAP = 6;

    private static final int[] HUE_STOPS = {
            0xFFFF0000,
            0xFFFFFF00,
            0xFF00FF00,
            0xFF00FFFF,
            0xFF0000FF,
            0xFFFF00FF,
            0xFFFF0000
    };

    private enum DragTarget {
        NONE,
        SV,
        HUE
    }

    private final Font font;
    private final HexColorEditBox hexField;
    private final Button doneButton;
    private final Button cancelButton;

    private boolean open;
    private boolean syncingHex;
    private DragTarget dragTarget = DragTarget.NONE;

    private Component title = Component.empty();
    private int originalArgb = 0xFFFFFFFF;
    private String originalFieldText = "";
    private String originalEntryHex = NickEntry.DEFAULT_GRADIENT_FROM;

    private float hue;
    private float saturation = 1.0f;
    private float value = 1.0f;

    private Consumer<String> onColorChanged;
    private Runnable onCancel;

    private int screenWidth;
    private int screenHeight;

    private int boxX;
    private int boxY;
    private int boxWidth;
    private int boxHeight;

    private int svX;
    private int svY;
    private int svSize = 110;

    private int hueX;
    private int hueY;

    private int oldSwatchX;
    private int swatchY;
    private int halfSwatchW;

    public ColorPickerModal(Font font) {
        this.font = font;
        this.hexField = new HexColorEditBox(font, 0, 0, 80, CONTROL_HEIGHT, Component.literal("Hex"));
        this.hexField.setResponder(this::onHexFieldChanged);

        this.doneButton = Button.builder(Component.translatable(I18N_BASE + "done"), b -> confirm())
                .bounds(0, 0, 60, BUTTON_HEIGHT)
                .build();
        this.cancelButton = Button.builder(Component.translatable(I18N_BASE + "cancel"), b -> cancel())
                .bounds(0, 0, 60, BUTTON_HEIGHT)
                .build();
    }

    public void setScreenSize(int width, int height) {
        this.screenWidth = width;
        this.screenHeight = height;
        layout();
    }

    public void show(
            Component title,
            String initialFieldText,
            String fallbackHex,
            Consumer<String> onColorChanged,
            Runnable onCancel
    ) {
        this.title = title == null ? Component.empty() : title;
        this.originalFieldText = initialFieldText == null ? "" : initialFieldText;
        this.originalEntryHex = NickEntry.normalizeHex(fallbackHex, NickEntry.DEFAULT_GRADIENT_FROM);
        this.onColorChanged = onColorChanged;
        this.onCancel = onCancel;

        Integer parsed = HexColorEditBox.parseArgbOrNull(initialFieldText);
        if (parsed == null) {
            parsed = HexColorEditBox.parseArgbOrNull(this.originalEntryHex);
        }
        this.originalArgb = parsed != null ? parsed : 0xFFFFFFFF;
        setFromArgb(this.originalArgb, false);
        this.hexField.setFocused(false);
        this.dragTarget = DragTarget.NONE;
        this.open = true;
        layout();
    }

    public void confirm() {
        if (!this.open) {
            return;
        }
        this.open = false;
        this.dragTarget = DragTarget.NONE;
        this.hexField.setFocused(false);
        String hex = currentHex();
        if (this.onColorChanged != null) {
            this.onColorChanged.accept(hex);
        }
    }

    public void cancel() {
        if (!this.open) {
            return;
        }
        this.open = false;
        this.dragTarget = DragTarget.NONE;
        this.hexField.setFocused(false);
        if (this.onCancel != null) {
            this.onCancel.run();
        }
    }

    public boolean isOpen() {
        return this.open;
    }

    public String getOriginalFieldText() {
        return this.originalFieldText;
    }

    public String getOriginalEntryHex() {
        return this.originalEntryHex;
    }

    public void render(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
        if (!this.open) {
            return;
        }

        context.fill(0, 0, this.screenWidth, this.screenHeight, 0x99000000);

        // Modal frame
        context.fill(boxX, boxY, boxX + boxWidth, boxY + boxHeight, 0xFF5A5A5A);
        context.fill(boxX + 1, boxY + 1, boxX + boxWidth - 1, boxY + boxHeight - 1, 0xFF1A1A1A);

        // Title
        context.centeredText(
                this.font,
                this.title,
                boxX + boxWidth / 2,
                boxY + BOX_PADDING,
                0xFFFFFFFF
        );

        // SV square border & exact HSV gradient columns
        context.fill(svX - 1, svY - 1, svX + svSize + 1, svY + svSize + 1, 0xFFA0A0A0);
        for (int i = 0; i < svSize; i++) {
            float s = svSize <= 1 ? 0.0f : (float) i / (float) (svSize - 1);
            int topArgb = hsvToArgb(this.hue, s, 1.0f);
            context.fillGradient(svX + i, svY, svX + i + 1, svY + svSize, topArgb, 0xFF000000);
        }

        // SV cursor
        int cursorX = svX + Math.round(this.saturation * (svSize - 1));
        int cursorY = svY + Math.round((1.0f - this.value) * (svSize - 1));
        context.fill(cursorX - 3, cursorY - 3, cursorX + 4, cursorY + 4, 0xFF000000);
        context.fill(cursorX - 2, cursorY - 2, cursorX + 3, cursorY + 3, 0xFFFFFFFF);
        context.fill(cursorX - 1, cursorY - 1, cursorX + 2, cursorY + 2, currentArgb());

        // Hue bar border & 6 vertical gradient segments
        context.fill(hueX - 1, hueY - 1, hueX + HUE_BAR_WIDTH + 1, hueY + svSize + 1, 0xFFA0A0A0);
        for (int seg = 0; seg < 6; seg++) {
            int y0 = hueY + (seg * svSize) / 6;
            int y1 = hueY + ((seg + 1) * svSize) / 6;
            context.fillGradient(hueX, y0, hueX + HUE_BAR_WIDTH, y1, HUE_STOPS[seg], HUE_STOPS[seg + 1]);
        }

        // Hue indicator bar
        int hueLineY = hueY + Math.round(this.hue * (svSize - 1));
        context.fill(hueX - 2, hueLineY - 2, hueX + HUE_BAR_WIDTH + 2, hueLineY + 3, 0xFF000000);
        context.fill(hueX - 1, hueLineY - 1, hueX + HUE_BAR_WIDTH + 1, hueLineY + 2, 0xFFFFFFFF);
        context.fill(hueX, hueLineY, hueX + HUE_BAR_WIDTH, hueLineY + 1, hsvToArgb(this.hue, 1.0f, 1.0f));

        // Old | New comparison swatch
        int currentColor = currentArgb();
        context.fill(oldSwatchX - 1, swatchY - 1, oldSwatchX + halfSwatchW * 2 + 1, swatchY + CONTROL_HEIGHT + 1, 0xFFA0A0A0);
        context.fill(oldSwatchX, swatchY, oldSwatchX + halfSwatchW, swatchY + CONTROL_HEIGHT, this.originalArgb);
        context.fill(oldSwatchX + halfSwatchW, swatchY, oldSwatchX + halfSwatchW * 2, swatchY + CONTROL_HEIGHT, currentColor);

        this.hexField.extractRenderState(context);
        this.doneButton.extractRenderState(context);
        this.cancelButton.extractRenderState(context);
    }

    public boolean mouseClicked(MouseButtonEvent click, boolean doubleClick) {
        if (!this.open) {
            return false;
        }
        double mx = click.x();
        double my = click.y();

        if (!isInsideBox(mx, my)) {
            confirm();
            return true;
        }

        if (click.isLeftMouse()) {
            if (isInsideSv(mx, my)) {
                this.hexField.setFocused(false);
                this.dragTarget = DragTarget.SV;
                updateSvFromMouse(mx, my);
                return true;
            }
            if (isInsideHue(mx, my)) {
                this.hexField.setFocused(false);
                this.dragTarget = DragTarget.HUE;
                updateHueFromMouse(my);
                return true;
            }
            if (isInsideOldSwatch(mx, my)) {
                this.hexField.setFocused(false);
                setFromArgb(this.originalArgb, true);
                return true;
            }
        }

        if (this.doneButton.mouseClicked(click, doubleClick)) {
            this.hexField.setFocused(false);
            return true;
        }
        if (this.cancelButton.mouseClicked(click, doubleClick)) {
            this.hexField.setFocused(false);
            return true;
        }
        if (this.hexField.mouseClicked(click, doubleClick)) {
            this.hexField.setFocused(true);
            return true;
        }

        this.hexField.setFocused(false);
        return true;
    }

    public boolean mouseReleased(MouseButtonEvent click) {
        if (!this.open) {
            return false;
        }
        this.dragTarget = DragTarget.NONE;
        this.doneButton.mouseReleased(click);
        this.cancelButton.mouseReleased(click);
        this.hexField.mouseReleased(click);
        return true;
    }

    public boolean mouseDragged(MouseButtonEvent click, double deltaX, double deltaY) {
        if (!this.open) {
            return false;
        }
        if (this.dragTarget == DragTarget.SV) {
            updateSvFromMouse(click.x(), click.y());
            return true;
        }
        if (this.dragTarget == DragTarget.HUE) {
            updateHueFromMouse(click.y());
            return true;
        }
        this.hexField.mouseDragged(click, deltaX, deltaY);
        return true;
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        return this.open;
    }

    public boolean keyPressed(KeyEvent keyInput) {
        if (!this.open) {
            return false;
        }
        int keyCode = keyInput.key();
        if (keyCode == SDLKeycode.SDLK_ESCAPE) {
            cancel();
            return true;
        }
        if (keyCode == SDLKeycode.SDLK_RETURN || keyCode == SDLKeycode.SDLK_KP_ENTER) {
            confirm();
            return true;
        }
        if (this.hexField.isFocused()) {
            this.hexField.keyPressed(keyInput);
        }
        return true;
    }

    public boolean charTyped(CharacterEvent charInput) {
        if (!this.open) {
            return false;
        }
        if (this.hexField.isFocused()) {
            this.hexField.charTyped(charInput);
        }
        return true;
    }

    private void onHexFieldChanged(String raw) {
        if (this.syncingHex || !this.open) {
            return;
        }
        Integer parsed = HexColorEditBox.parseArgbOrNull(raw);
        if (parsed == null) {
            return;
        }
        float[] hsv = argbToHsv(parsed, this.hue);
        this.hue = hsv[0];
        this.saturation = hsv[1];
        this.value = hsv[2];
        if (this.onColorChanged != null) {
            this.onColorChanged.accept(formatHex(parsed));
        }
    }

    private void updateSvFromMouse(double mx, double my) {
        float denom = Math.max(1.0f, this.svSize - 1.0f);
        this.saturation = Math.clamp((float) (mx - this.svX) / denom, 0.0f, 1.0f);
        this.value = Math.clamp(1.0f - (float) (my - this.svY) / denom, 0.0f, 1.0f);
        pushColorUpdate();
    }

    private void updateHueFromMouse(double my) {
        float denom = Math.max(1.0f, this.svSize - 1.0f);
        this.hue = Math.clamp((float) (my - this.hueY) / denom, 0.0f, 1.0f);
        pushColorUpdate();
    }

    private void setFromArgb(int argb, boolean notify) {
        float[] hsv = argbToHsv(argb, this.hue);
        this.hue = hsv[0];
        this.saturation = hsv[1];
        this.value = hsv[2];
        String hex = formatHex(argb);
        this.syncingHex = true;
        this.hexField.setValue(hex);
        this.syncingHex = false;
        if (notify && this.onColorChanged != null) {
            this.onColorChanged.accept(hex);
        }
    }

    private void pushColorUpdate() {
        String hex = currentHex();
        this.syncingHex = true;
        this.hexField.setValue(hex);
        this.syncingHex = false;
        if (this.onColorChanged != null) {
            this.onColorChanged.accept(hex);
        }
    }

    private int currentArgb() {
        return hsvToArgb(this.hue, this.saturation, this.value);
    }

    private String currentHex() {
        return formatHex(currentArgb());
    }

    private void layout() {
        int fixedVertical = BOX_PADDING
                + this.font.lineHeight
                + TITLE_GAP
                + ROW_GAP
                + CONTROL_HEIGHT
                + ROW_GAP
                + BUTTON_HEIGHT
                + BOX_PADDING;

        int maxSv = Math.max(72, Math.min(120, this.screenHeight - fixedVertical - 16));
        int maxSvWidth = Math.max(72, Math.min(120, this.screenWidth - BOX_PADDING * 2 - BAR_GAP - HUE_BAR_WIDTH - 24));
        this.svSize = Math.min(maxSv, maxSvWidth);

        int contentW = this.svSize + BAR_GAP + HUE_BAR_WIDTH;
        this.boxWidth = contentW + BOX_PADDING * 2;
        this.boxHeight = fixedVertical + this.svSize;

        this.boxX = (this.screenWidth - this.boxWidth) / 2;
        this.boxY = (this.screenHeight - this.boxHeight) / 2;

        this.svX = this.boxX + BOX_PADDING;
        this.svY = this.boxY + BOX_PADDING + this.font.lineHeight + TITLE_GAP;

        this.hueX = this.svX + this.svSize + BAR_GAP;
        this.hueY = this.svY;

        this.swatchY = this.svY + this.svSize + ROW_GAP;
        this.oldSwatchX = this.svX;
        this.halfSwatchW = SWATCH_WIDTH / 2;

        int hexX = this.oldSwatchX + this.halfSwatchW * 2 + 6;
        int hexW = Math.max(54, contentW - this.halfSwatchW * 2 - 6);
        this.hexField.setX(hexX);
        this.hexField.setY(this.swatchY);
        this.hexField.setWidth(hexW);
        this.hexField.setHeight(CONTROL_HEIGHT);

        int btnY = this.swatchY + CONTROL_HEIGHT + ROW_GAP;
        int btnW = (contentW - BUTTON_GAP) / 2;
        this.doneButton.setX(this.svX);
        this.doneButton.setY(btnY);
        this.doneButton.setWidth(btnW);
        this.doneButton.setHeight(BUTTON_HEIGHT);

        this.cancelButton.setX(this.svX + contentW - btnW);
        this.cancelButton.setY(btnY);
        this.cancelButton.setWidth(btnW);
        this.cancelButton.setHeight(BUTTON_HEIGHT);
    }

    private boolean isInsideBox(double mx, double my) {
        return mx >= boxX && mx < boxX + boxWidth && my >= boxY && my < boxY + boxHeight;
    }

    private boolean isInsideSv(double mx, double my) {
        return mx >= svX && mx < svX + svSize && my >= svY && my < svY + svSize;
    }

    private boolean isInsideHue(double mx, double my) {
        return mx >= hueX && mx < hueX + HUE_BAR_WIDTH && my >= hueY && my < hueY + svSize;
    }

    private boolean isInsideOldSwatch(double mx, double my) {
        return mx >= oldSwatchX && mx < oldSwatchX + halfSwatchW
                && my >= swatchY && my < swatchY + CONTROL_HEIGHT;
    }

    private static String formatHex(int argb) {
        return String.format(Locale.ROOT, "#%06X", argb & 0x00FFFFFF);
    }

    public static int hsvToArgb(float h, float s, float v) {
        float hh = ((h % 1.0f) + 1.0f) % 1.0f;
        float ss = Math.clamp(s, 0.0f, 1.0f);
        float vv = Math.clamp(v, 0.0f, 1.0f);

        int sector = (int) (hh * 6.0f);
        float f = hh * 6.0f - sector;
        float p = vv * (1.0f - ss);
        float q = vv * (1.0f - f * ss);
        float t = vv * (1.0f - (1.0f - f) * ss);

        float r;
        float g;
        float b;
        switch (Math.floorMod(sector, 6)) {
            case 0 -> { r = vv; g = t; b = p; }
            case 1 -> { r = q; g = vv; b = p; }
            case 2 -> { r = p; g = vv; b = t; }
            case 3 -> { r = p; g = q; b = vv; }
            case 4 -> { r = t; g = p; b = vv; }
            default -> { r = vv; g = p; b = q; }
        }

        int ri = Math.round(r * 255.0f);
        int gi = Math.round(g * 255.0f);
        int bi = Math.round(b * 255.0f);
        return 0xFF000000 | (ri << 16) | (gi << 8) | bi;
    }

    public static float[] argbToHsv(int argb, float fallbackHue) {
        float r = ((argb >> 16) & 0xFF) / 255.0f;
        float g = ((argb >> 8) & 0xFF) / 255.0f;
        float b = (argb & 0xFF) / 255.0f;

        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float delta = max - min;

        float s = max == 0.0f ? 0.0f : delta / max;
        float h;
        if (delta == 0.0f) {
            h = fallbackHue;
        } else if (max == r) {
            h = ((g - b) / delta + (g < b ? 6.0f : 0.0f)) / 6.0f;
        } else if (max == g) {
            h = ((b - r) / delta + 2.0f) / 6.0f;
        } else {
            h = ((r - g) / delta + 4.0f) / 6.0f;
        }
        return new float[]{h, s, max};
    }
}
