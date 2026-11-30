package ua.zentix.incoming.client.fx.layer;

import net.minecraft.client.renderer.ShaderInstance;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Presentation: quiet smoke (technique "soft" of the strike-smoke review, not for release). All smoke and dust of
 * conventional strikes and launches (baked puffs, and the quads {@link FxQuads#quiet}: particles, trail ribbons, the veil)
 * take Minecraft's fog colour over their own light as the air light in front of distant smoke (a constant share
 * {@code lift} and Koschmieder haze of visibility {@code haze} blocks: the footage's hazy-city air, 6–10 km, against the
 * world air's 20 km clear day, which lifts smoke 150–500 m away by only 3–9 %), an opacity scale, a desaturation, and a
 * floor on the detail of the puff frames ({@code detail} blocks per texel, the frame's coarser copy). The light ground
 * dust (the skirt's {@code ground} Gaussians) can be drawn as a thin low haze: wider by {@code dustSpread} across, its
 * optical depth scaled by {@code dustK}.
 * <p>
 * The look ships with the defaults below. For tuning only, with {@code -Dincoming.soft=<file>} the values are reread
 * once a second from that file, {@code key=value} pairs separated by spaces or lines; absent keys
 * keep the prototype's look ({@code LIFT}...); {@code lift=0 opacity=1 desat=0 haze=0 detail=0 dustK=1 dustSpread=1}
 * turns it all off. Dust: the skirt's optical depth at the foot is 2–15 against the footage's 0.35–0.55, so
 * {@code dustK} 0.1 (column depth unchanged by the spread: mass grows with its area).
 */
public final class SoftLook {
    // the prototype's look: the defaults the comparison is filmed with (a file overrides them)
    static final float LIFT = 0.15f, OPACITY = 0.8f, DESAT = 0.4f, HAZE = 6000, DETAIL = 2, DUST_K = 0.1f, DUST_SPREAD = 1.5f;
    static float lift = LIFT, opacity = OPACITY, desat = DESAT, haze = HAZE, detail = DETAIL;
    private static float dustK = DUST_K, dustSpread = DUST_SPREAD;
    private static long read;

    private SoftLook() {
    }

    static void bind(ShaderInstance s) {
        reread();
        boolean on = lift > 0 || opacity != 1 || desat > 0 || haze > 0;
        s.safeGetUniform("FxSoft").set(lift, on ? opacity : 0, desat, haze);
        s.safeGetUniform("FxSoftDetail").set(detail, 0f, 0f, 0f);
    }

    /** Optical-depth scale of the ground dust skirt (1 — as the model gives it). */
    public static double dustK() {
        reread();
        return dustK;
    }

    /** Horizontal spread of the ground dust skirt's Gaussians (1 — as the model gives it). */
    public static double dustSpread() {
        reread();
        return dustSpread;
    }

    private static void reread() {
        long now = System.currentTimeMillis();
        if (now - read < 1000) return;
        read = now;
        String name = System.getProperty("incoming.soft");
        if (name == null) return;
        Path file = Path.of(name);
        float l = LIFT, o = OPACITY, d = DESAT, h = HAZE, t = DETAIL, dk = DUST_K, ds = DUST_SPREAD;
        if (Files.exists(file)) {
            try {
                for (String pair : Files.readString(file).trim().split("\\s+")) {
                    String[] kv = pair.split("=");
                    if (kv.length != 2) continue;
                    float v = Float.parseFloat(kv[1]);
                    switch (kv[0]) {
                        case "lift" -> l = v;
                        case "opacity" -> o = v;
                        case "desat" -> d = v;
                        case "haze" -> h = v;
                        case "detail" -> t = v;
                        case "dustK" -> dk = v;
                        case "dustSpread" -> ds = v;
                        default -> {
                        }
                    }
                }
            } catch (Exception e) {
                return;
            }
        }
        lift = l;
        opacity = o;
        desat = d;
        haze = h;
        detail = t;
        dustK = dk;
        dustSpread = ds;
    }

    public static String describe() {
        return String.format(Locale.ROOT, "soft lift %.2f opacity %.2f desat %.2f haze %.0f detail %.2f dustK %.2f dustSpread %.2f", lift, opacity,
                desat, haze, detail, dustK, dustSpread);
    }
}
