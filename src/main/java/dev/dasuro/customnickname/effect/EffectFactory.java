package dev.dasuro.customnickname.effect;

import dev.dasuro.customnickname.effect.impl.BounceEffect;
import dev.dasuro.customnickname.effect.impl.FadeEffect;
import dev.dasuro.customnickname.effect.impl.GlitchEffect;
import dev.dasuro.customnickname.effect.impl.GradientEffect;
import dev.dasuro.customnickname.effect.impl.NeonEffect;
import dev.dasuro.customnickname.effect.impl.PendulumEffect;
import dev.dasuro.customnickname.effect.impl.PulseColorEffect;
import dev.dasuro.customnickname.effect.impl.RainbowEffect;
import dev.dasuro.customnickname.effect.impl.ShadowEffect;
import dev.dasuro.customnickname.effect.impl.ShakeEffect;
import dev.dasuro.customnickname.effect.impl.SwingEffect;
import dev.dasuro.customnickname.effect.impl.TurbulenceEffect;
import dev.dasuro.customnickname.effect.impl.WaveEffect;
import dev.dasuro.customnickname.effect.impl.WiggleEffect;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

public final class EffectFactory {
    private static final Map<String, Function<EffectParams, Effect>> FACTORIES = new LinkedHashMap<>();
    private static final Map<String, String> ALIASES = new LinkedHashMap<>();

    static {
        register(ShakeEffect::new);
        register(WaveEffect::new);
        register(RainbowEffect::new);
        register(WiggleEffect::new);
        register(PulseColorEffect::new);
        register(BounceEffect::new);
        register(SwingEffect::new);
        register(ShadowEffect::new);
        register(FadeEffect::new);
        register(PendulumEffect::new);
        register(TurbulenceEffect::new);
        register(GlitchEffect::new);
        register(NeonEffect::new);
        register(GradientEffect::new);

        registerAlias("rainbow", "rainb");
        registerAlias("gradient", "grad");
    }

    private EffectFactory() {
    }

    public static synchronized void register(Function<EffectParams, Effect> factory) {
        Effect sample = factory.apply(EffectParams.EMPTY);
        FACTORIES.put(sample.getName().toLowerCase(Locale.ROOT), factory);
    }

    public static synchronized void registerAlias(String alias, String canonicalName) {
        ALIASES.put(alias.toLowerCase(Locale.ROOT), canonicalName.toLowerCase(Locale.ROOT));
    }

    public static String resolveCanonicalName(String rawName) {
        if (rawName == null) {
            return null;
        }
        String lower = rawName.toLowerCase(Locale.ROOT);
        if (FACTORIES.containsKey(lower)) {
            return lower;
        }
        String aliased = ALIASES.get(lower);
        return aliased != null && FACTORIES.containsKey(aliased) ? aliased : null;
    }

    public static boolean isKnownType(String rawName) {
        return resolveCanonicalName(rawName) != null;
    }

    public static Effect create(String type, EffectParams params) {
        String canonical = resolveCanonicalName(type);
        if (canonical == null) {
            throw new IllegalArgumentException("Unknown effect type: " + type);
        }
        Function<EffectParams, Effect> factory = FACTORIES.get(canonical);
        return factory.apply(params != null ? params : EffectParams.EMPTY);
    }

    public static Set<String> listTypes() {
        return Collections.unmodifiableSet(FACTORIES.keySet());
    }
}
