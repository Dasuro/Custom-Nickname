package dev.dasuro.customnickname.config;

import dev.dasuro.customnickname.effect.EffectFactory;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

public class NickEntry {
    public static final String DEFAULT_GRADIENT_FROM = "#5BCEFA";
    public static final String DEFAULT_GRADIENT_TO = "#F5A9B8";

    private static final Pattern HEX_COLOR_PATTERN = Pattern.compile("^#?[0-9A-Fa-f]{6}$");

    public String username;
    public String nickname;
    public boolean showPrefix;
    public boolean showSuffix;
    public boolean rainbow;
    public float rainbowSpeed;

    public List<String> effects;
    public float effectSpeed;
    public float effectIntensity;
    public String gradientFrom;
    public String gradientTo;

    public NickEntry() {
        this.showPrefix = true;
        this.showSuffix = true;
        this.rainbow = false;
        this.rainbowSpeed = 1.0f;
        this.effects = new ArrayList<>();
        this.effectSpeed = 1.0f;
        this.effectIntensity = 1.0f;
        this.gradientFrom = DEFAULT_GRADIENT_FROM;
        this.gradientTo = DEFAULT_GRADIENT_TO;
    }

    public NickEntry(
            String username,
            String nickname,
            boolean showPrefix,
            boolean showSuffix,
            boolean rainbow,
            float rainbowSpeed
    ) {
        this();
        this.username = username;
        this.nickname = nickname;
        this.showPrefix = showPrefix;
        this.showSuffix = showSuffix;
        this.rainbow = rainbow;
        this.rainbowSpeed = rainbowSpeed;
    }

    public NickEntry copy() {
        NickEntry copy = new NickEntry();
        copy.username = this.username;
        copy.nickname = this.nickname;
        copy.showPrefix = this.showPrefix;
        copy.showSuffix = this.showSuffix;
        copy.rainbow = this.rainbow;
        copy.rainbowSpeed = this.rainbowSpeed;
        copy.effects = this.effects != null ? new ArrayList<>(this.effects) : new ArrayList<>();
        copy.effectSpeed = this.effectSpeed;
        copy.effectIntensity = this.effectIntensity;
        copy.gradientFrom = this.gradientFrom;
        copy.gradientTo = this.gradientTo;
        copy.sanitize();
        return copy;
    }

    /**
     * Ensures defaults and bounds after Gson deserialization (including older config files).
     */
    public void sanitize() {
        if (Float.isNaN(this.rainbowSpeed) || this.rainbowSpeed <= 0.0f) {
            this.rainbowSpeed = 1.0f;
        } else {
            this.rainbowSpeed = Math.clamp(this.rainbowSpeed, 0.1f, 5.0f);
        }

        if (Float.isNaN(this.effectSpeed) || this.effectSpeed <= 0.0f) {
            this.effectSpeed = 1.0f;
        } else {
            this.effectSpeed = Math.clamp(this.effectSpeed, 0.1f, 5.0f);
        }

        if (Float.isNaN(this.effectIntensity) || this.effectIntensity <= 0.0f) {
            this.effectIntensity = 1.0f;
        } else {
            this.effectIntensity = Math.clamp(this.effectIntensity, 0.2f, 3.0f);
        }

        this.gradientFrom = normalizeHex(this.gradientFrom, DEFAULT_GRADIENT_FROM);
        this.gradientTo = normalizeHex(this.gradientTo, DEFAULT_GRADIENT_TO);

        if (this.effects == null) {
            this.effects = new ArrayList<>();
            return;
        }

        Set<String> normalized = new LinkedHashSet<>();
        for (String raw : this.effects) {
            String canonical = EffectFactory.resolveCanonicalName(raw);
            if (canonical != null && !"rainb".equals(canonical)) {
                normalized.add(canonical);
            }
        }
        this.effects = new ArrayList<>(normalized);

        // Keep Rainbow and Gradient mutually exclusive when loaded if both got set.
        if (this.rainbow && this.effects.contains("grad")) {
            this.effects.remove("grad");
        }
    }

    public boolean hasEffect(String name) {
        String canonical = EffectFactory.resolveCanonicalName(name);
        if (canonical == null) {
            return false;
        }
        if ("rainb".equals(canonical)) {
            return this.rainbow;
        }
        return this.effects != null && this.effects.contains(canonical);
    }

    public void setEffect(String name, boolean enabled) {
        String canonical = EffectFactory.resolveCanonicalName(name);
        if (canonical == null) {
            return;
        }
        if (this.effects == null) {
            this.effects = new ArrayList<>();
        }
        if ("rainb".equals(canonical)) {
            this.rainbow = enabled;
            if (enabled) {
                this.effects.remove("grad");
            }
            return;
        }
        if ("grad".equals(canonical)) {
            if (enabled) {
                this.rainbow = false;
                if (!this.effects.contains("grad")) {
                    this.effects.add("grad");
                }
            } else {
                this.effects.remove("grad");
            }
            return;
        }
        if (enabled) {
            if (!this.effects.contains(canonical)) {
                this.effects.add(canonical);
            }
        } else {
            this.effects.remove(canonical);
        }
    }

    public void clearEffects() {
        this.rainbow = false;
        if (this.effects != null) {
            this.effects.clear();
        } else {
            this.effects = new ArrayList<>();
        }
        this.effectSpeed = 1.0f;
        this.effectIntensity = 1.0f;
        this.gradientFrom = DEFAULT_GRADIENT_FROM;
        this.gradientTo = DEFAULT_GRADIENT_TO;
    }

    public boolean hasAnyConfiguredEffect() {
        return this.rainbow || (this.effects != null && !this.effects.isEmpty());
    }

    public boolean hasAnyNonRainbowEffect() {
        return this.effects != null && !this.effects.isEmpty();
    }

    public boolean hasAnySpeedEffect() {
        if (this.rainbow) {
            return true;
        }
        if (this.effects == null || this.effects.isEmpty()) {
            return false;
        }
        for (String name : this.effects) {
            if (!"neon".equals(name) && !"shadow".equals(name)) {
                return true;
            }
        }
        return false;
    }

    public boolean hasAnyIntensityEffect() {
        if (this.effects == null || this.effects.isEmpty()) {
            return false;
        }
        for (String name : this.effects) {
            if (!"grad".equals(name)) {
                return true;
            }
        }
        return false;
    }

    public int getConfiguredEffectCount() {
        int count = this.rainbow ? 1 : 0;
        if (this.effects != null) {
            count += this.effects.size();
        }
        return count;
    }

    public static String normalizeHex(String raw, String fallback) {
        if (raw == null) {
            return fallback;
        }
        String trimmed = raw.trim();
        if (!HEX_COLOR_PATTERN.matcher(trimmed).matches()) {
            return fallback;
        }
        String digits = trimmed.startsWith("#") ? trimmed.substring(1) : trimmed;
        return "#" + digits.toUpperCase();
    }

    public static boolean isValidHex(String raw) {
        if (raw == null) {
            return false;
        }
        return HEX_COLOR_PATTERN.matcher(raw.trim()).matches();
    }
}
