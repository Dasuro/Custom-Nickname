package dev.dasuro.customnickname.gui;

import com.mojang.blaze3d.platform.cursor.CursorTypes;
import dev.dasuro.customnickname.config.NickEntry;
import dev.dasuro.customnickname.gui.widget.HexColorEditBox;
import dev.dasuro.customnickname.util.ColorParser;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Subscreen styled after the Rainbow toggle/slider layout to configure all
 * TextAnimator-style effects for a {@link NickEntry}.
 */
public class EffectsScreen extends Screen {
    private static final String I18N_BASE = "gui.customnickname.effects.";

    private static final String[] EFFECT_IDS = {
            "rainb", "grad", "wave", "bounce",
            "shake", "wiggle", "fade", "pulse",
            "swing", "pend", "turb", "glitch",
            "neon", "shadow"
    };

    private static final String[] SPEED_EFFECT_IDS = {
            "rainb", "grad", "wave", "bounce",
            "shake", "wiggle", "fade", "pulse",
            "swing", "pend", "turb", "glitch"
    };

    private static final String[] INTENSITY_EFFECT_IDS = {
            "wave", "bounce", "shake", "wiggle",
            "fade", "pulse", "swing", "pend",
            "turb", "glitch", "neon", "shadow"
    };

    private final Screen parent;
    private final NickEntry entry;

    private final List<Button> effectButtons = new ArrayList<>();
    private AbstractSliderButton speedSlider;
    private AbstractSliderButton intensitySlider;
    private HexColorEditBox gradientFromField;
    private HexColorEditBox gradientToField;
    private String fromFieldText;
    private String toFieldText;
    private boolean syncingGradientFields;
    private ColorPickerModal colorPickerModal;

    private static final int SWATCH_W = 16;
    private static final int SWATCH_H = 20;

    private int previewY = -1;
    private int gradRowY = -1;
    private int fromLabelX;
    private int toLabelX;
    private int fromSwatchX;
    private int toSwatchX;

    public EffectsScreen(Screen parent, NickEntry entry) {
        super(t("title"));
        this.parent = parent;
        this.entry = entry;
        this.entry.sanitize();
        this.fromFieldText = this.entry.gradientFrom;
        this.toFieldText = this.entry.gradientTo;
    }

    @Override
    protected void init() {
        if (this.colorPickerModal == null) {
            this.colorPickerModal = new ColorPickerModal(this.font);
        }
        this.colorPickerModal.setScreenSize(this.width, this.height);

        this.clearWidgets();
        this.effectButtons.clear();

        int x = 20;
        int w = this.width - 40;

        this.previewY = 25;

        int gridTop = this.previewY + this.font.lineHeight + 10;
        int cols = this.width >= 380 ? 4 : 3;
        int gap = 4;
        int btnH = 20;
        int btnW = (w - gap * (cols - 1)) / cols;

        for (int i = 0; i < EFFECT_IDS.length; i++) {
            String effectId = EFFECT_IDS[i];
            int col = i % cols;
            int row = i / cols;
            int bx = x + col * (btnW + gap);
            int by = gridTop + row * (btnH + gap);

            Button btn = Button.builder(
                            effectToggleLabel(effectId, entry.hasEffect(effectId)),
                            b -> {
                                boolean next = !entry.hasEffect(effectId);
                                entry.setEffect(effectId, next);
                                if ("grad".equals(effectId) && next) {
                                    // Rebuild cleanly on the next tick so the hex fields start fresh
                                    // (matches reopening the screen) without leaving focus on a removed button.
                                    scheduleRebuild();
                                } else {
                                    refreshEffectControls();
                                }
                            }
                    )
                    .bounds(bx, by, btnW, btnH)
                    .tooltip(Tooltip.create(t("tooltip." + effectId)))
                    .build();
            effectButtons.add(btn);
            this.addRenderableWidget(btn);
        }

        int rows = (EFFECT_IDS.length + cols - 1) / cols;
        int sliderY = gridTop + rows * (btnH + gap) + 4;
        int halfW = (w - 8) / 2;

        float initialSpeed = (entry.rainbow && !entry.hasAnyNonRainbowEffect())
                ? entry.rainbowSpeed
                : entry.effectSpeed;
        speedSlider = new AbstractSliderButton(
                x,
                sliderY,
                halfW,
                btnH,
                Component.empty(),
                Math.clamp((initialSpeed - 0.1f) / 4.9f, 0.0f, 1.0f)
        ) {
            {
                this.updateMessage();
            }

            @Override
            protected void updateMessage() {
                float speed = (float) (0.1f + this.value * 4.9f);
                entry.effectSpeed = speed;
                if (entry.rainbow) {
                    entry.rainbowSpeed = speed;
                }
                this.setMessage(t("speed", formatOneDecimal(speed)));
            }

            @Override
            protected void applyValue() {
            }
        };
        this.addRenderableWidget(speedSlider);

        intensitySlider = new AbstractSliderButton(
                x + halfW + 8,
                sliderY,
                halfW,
                btnH,
                Component.empty(),
                Math.clamp((entry.effectIntensity - 0.2f) / 2.8f, 0.0f, 1.0f)
        ) {
            {
                this.updateMessage();
            }

            @Override
            protected void updateMessage() {
                entry.effectIntensity = (float) (0.2f + this.value * 2.8f);
                this.setMessage(t("intensity", formatOneDecimal(entry.effectIntensity)));
            }

            @Override
            protected void applyValue() {
            }
        };
        this.addRenderableWidget(intensitySlider);

        this.gradRowY = sliderY + btnH + 6;
        int fromLabelW = this.font.width(t("gradient_from"));
        int toLabelW = this.font.width(t("gradient_to"));
        int swatchGap = 4;

        this.fromLabelX = x;
        int fromFieldX = x + fromLabelW + 4;
        int fromFieldW = Math.max(48, halfW - fromLabelW - 4 - swatchGap - SWATCH_W);
        this.fromSwatchX = fromFieldX + fromFieldW + swatchGap;

        gradientFromField = new HexColorEditBox(this.font, fromFieldX, gradRowY, fromFieldW, btnH, t("gradient_from"));
        gradientFromField.setResponder(val -> {
            if (syncingGradientFields) {
                return;
            }
            fromFieldText = val;
            if (NickEntry.isValidHex(val)) {
                entry.gradientFrom = NickEntry.normalizeHex(val, NickEntry.DEFAULT_GRADIENT_FROM);
            }
        });
        syncingGradientFields = true;
        gradientFromField.setValue(fromFieldText != null ? fromFieldText : entry.gradientFrom);
        syncingGradientFields = false;
        this.addRenderableWidget(gradientFromField);

        int rightStartX = x + halfW + 8;
        this.toLabelX = rightStartX;
        int toFieldX = rightStartX + toLabelW + 4;
        int toFieldW = Math.max(48, halfW - toLabelW - 4 - swatchGap - SWATCH_W);
        this.toSwatchX = toFieldX + toFieldW + swatchGap;

        gradientToField = new HexColorEditBox(this.font, toFieldX, gradRowY, toFieldW, btnH, t("gradient_to"));
        gradientToField.setResponder(val -> {
            if (syncingGradientFields) {
                return;
            }
            toFieldText = val;
            if (NickEntry.isValidHex(val)) {
                entry.gradientTo = NickEntry.normalizeHex(val, NickEntry.DEFAULT_GRADIENT_TO);
            }
        });
        syncingGradientFields = true;
        gradientToField.setValue(toFieldText != null ? toFieldText : entry.gradientTo);
        syncingGradientFields = false;
        this.addRenderableWidget(gradientToField);

        int bottomBtnW = 100;
        int bottomGap = 10;
        int bottomStartX = (this.width - (bottomBtnW * 2 + bottomGap)) / 2;
        int bottomY = this.height - 26;

        this.addRenderableWidget(
                Button.builder(t("button.done"), b -> this.onClose())
                        .bounds(bottomStartX, bottomY, bottomBtnW, 20)
                        .build()
        );

        this.addRenderableWidget(
                Button.builder(t("button.reset"), b -> {
                            entry.clearEffects();
                            fromFieldText = entry.gradientFrom;
                            toFieldText = entry.gradientTo;
                            scheduleRebuild();
                        })
                        .bounds(bottomStartX + bottomBtnW + bottomGap, bottomY, bottomBtnW, 20)
                        .build()
        );

        refreshEffectControls();
    }

    private void scheduleRebuild() {
        Minecraft.getInstance().execute(() -> {
            if (Minecraft.getInstance().gui.screen() == this) {
                this.rebuildWidgets();
            }
        });
    }

    private void refreshEffectControls() {
        for (int i = 0; i < EFFECT_IDS.length && i < effectButtons.size(); i++) {
            String effectId = EFFECT_IDS[i];
            effectButtons.get(i).setMessage(effectToggleLabel(effectId, entry.hasEffect(effectId)));
        }
        boolean hasSpeed = entry.hasAnySpeedEffect();
        boolean hasIntensity = entry.hasAnyIntensityEffect();
        boolean gradActive = entry.hasEffect("grad");
        if (speedSlider != null) {
            speedSlider.active = hasSpeed;
            speedSlider.setTooltip(buildEffectSpeedTooltip(entry));
        }
        if (intensitySlider != null) {
            intensitySlider.active = hasIntensity;
            intensitySlider.setTooltip(buildIntensityTooltip(entry));
        }
        applyGradientFieldState(gradientFromField, gradActive);
        applyGradientFieldState(gradientToField, gradActive);
    }

    private void applyGradientFieldState(HexColorEditBox field, boolean active) {
        if (field == null) {
            return;
        }
        field.active = active;
        field.setEditable(active);
        if (active) {
            field.setCanChangeValue(true);
        } else if (field.isFocused()) {
            this.setFocused(null);
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor context) {
        super.extractBackground(context);
        context.fill(0, 0, this.width, this.height, 0xC0101010);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor context) {
        int mouseX = context.mouseX();
        int mouseY = context.mouseY();
        float delta = context.partialTicks();

        super.extractRenderState(context);

        context.text(this.font, t("title"), 10, 8, 0xFFFFFF, true);

        if (previewY != -1) {
            int boxX = 20;
            int boxY = previewY - 4;
            int boxRight = this.width - 20;
            int boxBottom = previewY + this.font.lineHeight + 4;

            context.fill(boxX, boxY, boxRight, boxBottom, 0xFF555555);
            context.fill(boxX + 1, boxY + 1, boxRight - 1, boxBottom - 1, 0xFF111111);

            Component label = t("preview_label");
            context.text(this.font, label, boxX + 5, previewY, 0xFFAAAAAA, true);

            String baseName = (entry.username != null && !entry.username.isBlank()) ? entry.username : "Player";
            String rawNick = (entry.nickname != null && !ColorParser.strip(entry.nickname).isBlank())
                    ? entry.nickname
                    : baseName;
            NickEntry previewEntry = entry.copy();
            previewEntry.nickname = rawNick;
            Component previewText = ColorParser.buildNick(previewEntry, Component.literal(baseName));

            int previewX = boxX + 5 + this.font.width(label);
            int scissorRight = boxRight - 5;
            int scissorLeft = previewX - 2;
            if (scissorRight > scissorLeft) {
                context.enableScissor(scissorLeft, boxY, scissorRight, boxBottom);
            }
            context.text(this.font, previewText, previewX, previewY, 0xFFFFFFFF, true);
            if (scissorRight > scissorLeft) {
                context.disableScissor();
            }
        }

        if (gradRowY != -1) {
            boolean gradActive = entry.hasEffect("grad");
            boolean modalOpen = colorPickerModal != null && colorPickerModal.isOpen();
            int labelColor = gradActive ? 0xFFFFFFFF : 0xFF888888;
            int labelY = gradRowY + (SWATCH_H - this.font.lineHeight) / 2;
            context.text(this.font, t("gradient_from"), fromLabelX, labelY, labelColor, true);
            context.text(this.font, t("gradient_to"), toLabelX, labelY, labelColor, true);

            Integer fromArgb = gradientFromField != null ? gradientFromField.parseArgbOrNull() : null;
            Integer toArgb = gradientToField != null ? gradientToField.parseArgbOrNull() : null;

            boolean fromHovered = gradActive && !modalOpen && isOverSwatch(mouseX, mouseY, fromSwatchX, gradRowY);
            boolean toHovered = gradActive && !modalOpen && isOverSwatch(mouseX, mouseY, toSwatchX, gradRowY);

            drawColorSwatch(context, fromSwatchX, gradRowY, SWATCH_W, SWATCH_H, fromArgb, gradActive, fromHovered);
            drawColorSwatch(context, toSwatchX, gradRowY, SWATCH_W, SWATCH_H, toArgb, gradActive, toHovered);

            if (fromHovered || toHovered) {
                context.requestCursor(CursorTypes.POINTING_HAND);
                Integer hoveredArgb = fromHovered ? fromArgb : toArgb;
                context.setTooltipForNextFrame(
                        t(hoveredArgb != null ? "swatch_tooltip" : "swatch_tooltip_invalid"),
                        mouseX,
                        mouseY
                );
            }
        }

        if (colorPickerModal != null) {
            colorPickerModal.render(context, mouseX, mouseY, delta);
        }
    }

    private static void drawColorSwatch(
            GuiGraphicsExtractor context,
            int x,
            int y,
            int w,
            int h,
            Integer argb,
            boolean active,
            boolean hovered
    ) {
        int border;
        if (!active) {
            border = 0xFF555555;
        } else if (hovered) {
            border = 0xFFFFFFFF;
        } else if (argb == null) {
            border = 0xFF777777;
        } else {
            border = 0xFFA0A0A0;
        }

        int fill;
        if (argb == null) {
            // Leave preview empty when the typed hex code is incomplete/invalid.
            fill = active ? 0xFF111111 : 0x66111111;
        } else {
            fill = active ? argb : ((argb & 0x00FFFFFF) | 0x66000000);
        }
        context.fill(x, y, x + w, y + h, border);
        context.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
    }

    private boolean isOverSwatch(double mx, double my, int sx, int sy) {
        return mx >= sx && mx < sx + SWATCH_W && my >= sy && my < sy + SWATCH_H;
    }

    private void openColorPicker(boolean isFrom) {
        if (colorPickerModal == null) {
            colorPickerModal = new ColorPickerModal(this.font);
            colorPickerModal.setScreenSize(this.width, this.height);
        }
        this.setFocused(null);

        HexColorEditBox field = isFrom ? gradientFromField : gradientToField;
        String currentText = field != null ? field.getValue() : "";
        String fallbackHex = isFrom ? entry.gradientFrom : entry.gradientTo;
        Component title = t(isFrom ? "picker.title_from" : "picker.title_to");

        colorPickerModal.show(
                title,
                currentText,
                fallbackHex,
                hex -> applyPickedHex(isFrom, hex),
                () -> restoreGradientField(isFrom, colorPickerModal.getOriginalFieldText(), colorPickerModal.getOriginalEntryHex())
        );
    }

    private void applyPickedHex(boolean isFrom, String hex) {
        String normalized = NickEntry.normalizeHex(
                hex,
                isFrom ? NickEntry.DEFAULT_GRADIENT_FROM : NickEntry.DEFAULT_GRADIENT_TO
        );
        if (isFrom) {
            entry.gradientFrom = normalized;
            fromFieldText = normalized;
            setFieldTextSilently(gradientFromField, normalized);
        } else {
            entry.gradientTo = normalized;
            toFieldText = normalized;
            setFieldTextSilently(gradientToField, normalized);
        }
    }

    private void restoreGradientField(boolean isFrom, String fieldText, String entryHex) {
        if (isFrom) {
            entry.gradientFrom = entryHex;
            fromFieldText = fieldText;
            setFieldTextSilently(gradientFromField, fieldText);
        } else {
            entry.gradientTo = entryHex;
            toFieldText = fieldText;
            setFieldTextSilently(gradientToField, fieldText);
        }
    }

    private void setFieldTextSilently(HexColorEditBox field, String text) {
        if (field == null) {
            return;
        }
        syncingGradientFields = true;
        field.setValue(text);
        syncingGradientFields = false;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubleClick) {
        if (colorPickerModal != null && colorPickerModal.isOpen()) {
            return colorPickerModal.mouseClicked(click, doubleClick);
        }
        if (click.isLeftMouse() && entry.hasEffect("grad") && gradRowY != -1) {
            if (isOverSwatch(click.x(), click.y(), fromSwatchX, gradRowY)) {
                openColorPicker(true);
                return true;
            }
            if (isOverSwatch(click.x(), click.y(), toSwatchX, gradRowY)) {
                openColorPicker(false);
                return true;
            }
        }
        return super.mouseClicked(click, doubleClick);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent click) {
        if (colorPickerModal != null && colorPickerModal.isOpen()) {
            return colorPickerModal.mouseReleased(click);
        }
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent click, double deltaX, double deltaY) {
        if (colorPickerModal != null && colorPickerModal.isOpen()) {
            return colorPickerModal.mouseDragged(click, deltaX, deltaY);
        }
        return super.mouseDragged(click, deltaX, deltaY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (colorPickerModal != null && colorPickerModal.isOpen()) {
            return colorPickerModal.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(KeyEvent keyInput) {
        if (colorPickerModal != null && colorPickerModal.isOpen()) {
            return colorPickerModal.keyPressed(keyInput);
        }
        return super.keyPressed(keyInput);
    }

    @Override
    public boolean charTyped(CharacterEvent charInput) {
        if (colorPickerModal != null && colorPickerModal.isOpen()) {
            return colorPickerModal.charTyped(charInput);
        }
        return super.charTyped(charInput);
    }

    private static Component effectToggleLabel(String effectId, boolean enabled) {
        Component state = t(enabled ? "state.on" : "state.off")
                .copy()
                .withStyle(enabled ? ChatFormatting.GREEN : ChatFormatting.RED);
        return Component.translatable(I18N_BASE + "toggle", t("name." + effectId), state);
    }

    private static String formatOneDecimal(float value) {
        int tenths = Math.round(value * 10.0f);
        int abs = Math.abs(tenths);
        return (tenths < 0 ? "-" : "") + (abs / 10) + "." + (abs % 10);
    }

    private static Component t(String key, Object... args) {
        return Component.translatable(I18N_BASE + key, args);
    }

    public static Tooltip buildEffectsButtonTooltip(NickEntry entry) {
        if (entry == null || !entry.hasAnyConfiguredEffect()) {
            return Tooltip.create(t("tooltip.button_none"));
        }
        StringBuilder activeNames = new StringBuilder();
        for (String id : EFFECT_IDS) {
            if (entry.hasEffect(id)) {
                if (!activeNames.isEmpty()) {
                    activeNames.append(", ");
                }
                activeNames.append(t("name." + id).getString());
            }
        }
        return Tooltip.create(
                t("tooltip.active_prefix", activeNames.toString())
                        .copy()
                        .withStyle(ChatFormatting.GREEN)
        );
    }

    public static Tooltip buildEffectSpeedTooltip(NickEntry entry) {
        return Tooltip.create(buildAffectedEffectsText("tooltip.speed_prefix", "tooltip.active_prefix", SPEED_EFFECT_IDS, entry));
    }

    public static Tooltip buildIntensityTooltip(NickEntry entry) {
        return Tooltip.create(buildAffectedEffectsText("tooltip.intensity_prefix", "tooltip.active_prefix", INTENSITY_EFFECT_IDS, entry));
    }

    private static Component buildAffectedEffectsText(String prefixKey, String activePrefixKey, String[] effectIds, NickEntry entry) {
        StringBuilder allNames = new StringBuilder();
        StringBuilder activeNames = new StringBuilder();
        for (String id : effectIds) {
            String localized = t("name." + id).getString();
            if (!allNames.isEmpty()) {
                allNames.append(", ");
            }
            allNames.append(localized);
            if (entry != null && entry.hasEffect(id)) {
                if (!activeNames.isEmpty()) {
                    activeNames.append(", ");
                }
                activeNames.append(localized);
            }
        }
        net.minecraft.network.chat.MutableComponent out = Component.empty()
                .append(t(prefixKey, allNames.toString()));
        if (!activeNames.isEmpty()) {
            out.append(Component.literal("\n"))
                    .append(t(activePrefixKey, activeNames.toString()).copy().withStyle(ChatFormatting.GREEN));
        }
        return out;
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(parent);
    }
}
