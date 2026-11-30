package ua.zentix.incoming.client.far;

import java.util.Locale;

/**
 * Minecraft-native strike smoke (prototype of the strike-smoke review's alternative "native"): the same matter, places,
 * times and life as the baked puffs ({@link SmokePuffs}: cloud, ground dust, fire plumes), drawn the way Minecraft draws
 * its own smoke: pixel-art sprites at vanilla texture resolution, lit flat by the light map like vanilla particles, with
 * presentation opacity and tone. On by default on the prototype branch; {@code -Dincoming.smoke.native=false} or
 * {@code INCOMING_SMOKE_NATIVE=0} draws the baked puffs, numbers by {@code incoming.smoke.native.<name>} or {@code INCOMING_SMOKE_NATIVE_<NAME>}.
 */
public final class NativeSmoke {
    private NativeSmoke() {}

    private static String raw(String name) {
        String key = name.isEmpty() ? "incoming.smoke.native" : "incoming.smoke.native." + name;
        String env = name.isEmpty() ? "INCOMING_SMOKE_NATIVE" : "INCOMING_SMOKE_NATIVE_" + name.toUpperCase(Locale.ROOT);
        String v = System.getProperty(key);
        return v != null ? v : System.getenv(env);
    }

    private static double number(String name, double fallback) {
        String v = raw(name);
        if (v == null || v.isBlank()) return fallback;
        try {
            return Double.parseDouble(v.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /** Native drawing on. */
    public static final boolean ON;
    /**
     * Texel size, m (presentation: a block, as the reference mod's billboards carry it; vanilla smoke sprites are 16 texels
     * across a quad of under a metre, too fine for a cloud tens of metres wide).
     */
    public static final float TEXEL;
    /** Frame cells that keep one sprite while the cloud grows (whole-sprite steps as vanilla's age animation). */
    public static final float CELLS;
    /** presentation: sky light on the flat sprite against the baked maps' mean (vanilla particle: the light map alone). */
    public static final float SKY;
    /** presentation: opacity of a sprite against the matter's (a solid texel disc covers more of its quad than a baked frame). */
    public static final float ALPHA;
    /**
     * presentation: ground dust (skirt and ejecta curtain, looks EJECTA/CRUSH) attenuation against the matter's. The model's
     * skirt is τ 2–15 at its foot where footage (Mk-82 drop 5) reads τ 0.35–0.55 (launch-report §3, matter cause still open:
     * COMBIC skirt size classes); light, thin dust until the matter carries it.
     */
    public static final float GROUND;
    /** presentation: screen tone floor the matter's colour is lifted to (0: the law's thick-layer colour). */
    public static final float LIFT;

    static {
        String on = raw("");
        ON = on == null || !(on.equals("0") || on.equalsIgnoreCase("false"));
        TEXEL = (float) number("texel", 1.25);
        CELLS = (float) number("cells", 4);
        SKY = (float) number("sky", 1.0);
        ALPHA = (float) number("alpha", 0.7);
        LIFT = (float) number("lift", 0);
        GROUND = (float) number("ground", 0.1);
    }

    /** Screen colour of a channel after the tone lift. */
    public static float tone(float c) {
        return LIFT + (1 - LIFT) * c;
    }

    /** Uniform {@code FxNative}: on, texel size, cells per sprite, sky scale. */
    public static float[] uniform() {
        return new float[]{ON ? 1 : 0, TEXEL, CELLS, SKY};
    }
}
