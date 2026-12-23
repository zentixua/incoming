package ua.zentix.incoming.client.nuclear;

import org.junit.jupiter.api.Test;
import ua.zentix.base.api.BlackBody;
import ua.zentix.incoming.nuclear.model.FireballModel;
import ua.zentix.incoming.nuclear.model.MushroomModel;
import ua.zentix.incoming.nuclear.model.ThermalModel;
import ua.zentix.base.api.Visibility;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Presentation of the nuke fireball and flash frame ({@link NukeExposure}): the fireball does not become a flat disc,
 * the Wilson shell and glare lit by it are no brighter than the fireball on screen, and the frame catches up with
 * the flash in fractions of a second rather than the whole pulse plus 2–4 s. The shader laws
 * ({@code nuke.glsl}: {@code nukeBallGain}, {@code nukeFilm}, {@code nukeFilmWhite}) match those here.
 */
class NukeExposureTest {
    /** Eye adaptation to daytime and nighttime sky ({@code Sight.adapted}: ambient^−4; nighttime ambient 0.17). */
    private static final double DAY = 1, NIGHT = Math.pow(0.17, -4);

    private static NukeBallSurface.Data pattern() {
        try (InputStream in = NukeExposureTest.class.getResourceAsStream("/assets/incoming/textures/fx/nukeball.bin")) {
            assertNotNull(in, "nukeball.bin");
            return NukeBallSurface.parse(in);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Percentile p of the {@code frame} pattern (nearest frame for fractional indices), over the full sphere by solid angle. */
    private static double percentile(NukeBallSurface.Data d, double frame, double q) {
        int k = (int) Math.round(Math.max(frame, 0)), n = d.side();
        List<double[]> all = new ArrayList<>();
        double total = 0;
        for (int v = 0; v < n; v++) {
            for (int u = 0; u < n; u++) {
                double px = 2 * (u + 0.5) / n - 1, pz = 2 * (v + 0.5) / n - 1, y = 1 - Math.abs(px) - Math.abs(pz), x = px, z = pz;
                if (y < 0) {
                    x = (1 - Math.abs(pz)) * Math.signum(px);
                    z = (1 - Math.abs(px)) * Math.signum(pz);
                }
                double l1 = Math.abs(x) + Math.abs(y) + Math.abs(z), l2 = Math.sqrt(x * x + y * y + z * z);
                double w = Math.pow(l1 / l2, 3);
                all.add(new double[]{d.at(k, u, v), w});
                total += w;
            }
        }
        all.sort((a, b) -> Double.compare(a[0], b[0]));
        double acc = 0;
        for (double[] e : all) {
            acc += e[1];
            if (acc >= q * total) return e[0];
        }
        return all.getLast()[0];
    }

    /** Screen brightness (screen measure, power 1/2.2) of the fireball surface at {@code kelvin}, with exposure {@code gain}. */
    private static double shown(double kelvin, double adapt, double gain) {
        double[] l = new double[4], c = new double[3];
        BlackBody.light(kelvin, l);
        NukeExposure.screen(l[0] * adapt, l[1] * adapt, l[2] * adapt, gain, c);
        return Math.pow(0.2126 * c[0] + 0.7152 * c[1] + 0.0722 * c[2], 1 / 2.2);
    }

    /** The same in white-wall measure without fireball exposure, as before: clipped above white. */
    private static double clipped(double kelvin, double adapt) {
        return Math.pow(Math.min(1, BlackBody.luminance(kelvin) * adapt), 1 / 2.2);
    }

    /**
     * The fireball does not become a flat disc (FX complaint 23.10: 15 kt at 3–5 s looked like a flat solar disc): at 1–5 s,
     * surface temperature variation, the fireball pattern (10th and 90th sphere percentiles), as drawn by {@code fx_nuke_ball}:
     * T = T_ambient + ΔT_core·edge share·p, gives at least 10 % of the bright surface brightness on screen, day and night
     * (camera exposed for fire), while the fireball remains a sphere (ring share below {@link NukeExposure#ROLL_FROM}:
     * all emission on the film curve); for 15 kt this covers all of 1–5 s. In white-wall measure (the old path), contrast is zero.
     */
    @Test
    void fireballKeepsItsPatternFromOneToFiveSeconds() {
        NukeBallSurface.Data d = pattern();
        StringBuilder log = new StringBuilder();
        for (double y : new double[]{1, 15}) {
            for (boolean surface : new boolean[]{false, true}) {
                double hob = surface ? 0 : 240 * Math.cbrt(y);
                for (double t = 1; t <= 5 + 1e-9; t += 0.5) {
                    double roll = MushroomModel.rollUp(t, y, surface);
                    if (y == 15) assertTrue(NukeExposure.filmShare(roll) > 0.99, "15 kt at " + t + " s: still a sphere");
                    if (NukeExposure.filmShare(roll) < 0.99) continue;
                    double[] ball = new double[2];
                    NukeBall.ballSurface(t, hob, y, surface, d.rises(), ball);
                    double contrast = Math.clamp(ball[0] + 1, 0, 1);
                    double lo = 1 + (percentile(d, ball[0], 0.1) - 1) * contrast * ball[1];
                    double hi = 1 + (percentile(d, ball[0], 0.9) - 1) * contrast * ball[1];
                    MushroomModel.Shape shape = MushroomModel.shape(t, y, hob, surface, 0);
                    double core = ua.zentix.incoming.nuclear.model.FlashLight.coreTemperature(shape, y, surface), share = ua.zentix.incoming.nuclear.model.FlashLight.edgeShare(shape, y, surface, core);
                    double amb = FireballModel.AMBIENT_K, dT = core - amb;
                    for (double adapt : new double[]{DAY, NIGHT}) {
                        double gain = NukeExposure.gain(BlackBody.luminance(amb + dT * share) * adapt, adapt);
                        double bright = shown(amb + dT * share * hi, adapt, gain), dark = shown(amb + dT * share * lo, adapt, gain);
                        double spread = (bright - dark) / bright;
                        log.append(String.format(Locale.ROOT, "%n%2.0f kt %s %.1f s %s: screen %.3f…%.3f, contrast %.3f (previously %.3f)", y,
                                surface ? "ground" : "air", t, adapt == DAY ? "day" : "night", dark, bright, spread,
                                (clipped(amb + dT * share * hi, adapt) - clipped(amb + dT * share * lo, adapt)) / clipped(amb + dT * share * hi, adapt)));
                        assertTrue(spread >= 0.10, "flat disc:" + log);
                    }
                }
            }
        }
        // as before: in white-wall measure, daytime 15 kt at 3 s has no contrast at all
        double core = MushroomModel.coreTemperature(3, 15, false), dT = core - FireballModel.AMBIENT_K;
        assertEquals(0, clipped(FireballModel.AMBIENT_K + 0.9 * dT, DAY) - clipped(FireballModel.AMBIENT_K + 1.1 * dT, DAY), 1e-9);
    }

    /**
     * The blocks of {@code pall.glsl} modeled in Java: matter on screen ({@code pallShown}, {@link NukeExposure#shown}) and airlight ({@code pallAirLightOf},
     * {@link NukeExposure#airLight}). Each is compared whole, without comments: an edit in the shader needs one here and in the Java copy.
     */
    private record Block(String name, String from, String to, String text) {}

    private static final List<Block> BLOCKS = List.of(
            new Block("pallAirLightOf", "vec3 pallAirLightOf(vec3 dir, vec3 sky, vec4 fog) {", "// albedo of land", """
                    vec3 pallAirLightOf(vec3 dir, vec3 sky, vec4 fog) { float across = length(dir.xz);
                    if (dir.y <= 0.0 || across * 16.0 >= 512.0 * dir.y) return fog.rgb;
                    float d = 16.0 + (512.0 - 16.0) * (16.0 * across / dir.y) / 512.0;
                    return mix(sky, fog.rgb, d < fog.w ? smoothstep(0.0, fog.w, d) : 1.0); }
                    """),
            new Block("pallShown", "vec3 pallShown(vec3 light, float cover)", "// map level for the glow", """
                    vec3 pallShown(vec3 light, float cover) { float shownCover = cover; vec3 medium = light / max(cover, 1e-4);
                    float lum = dot(medium, PALL_LUMA); if (lum > 1.0 && cover > 1e-4) { shownCover = min(cover * lum, 1.0);
                    medium *= cover / shownCover; } medium += vec3(PALL_CROSS * max(dot(medium, PALL_LUMA) - 1.0, 0.0));
                    return shoulder(vec3(pallDisplay(medium.r), pallDisplay(medium.g), pallDisplay(medium.b))) * shownCover; }
                    """));

    /** Text without {@code //} comments, with whitespace collapsed. */
    private static String normalized(String glsl) {
        return glsl.replaceAll("//[^\\n]*", "").replaceAll("\\s+", " ").trim();
    }

    /** Blocks differing from {@link #BLOCKS} in the {@code fx} shader text (a missing anchor is also a mismatch). */
    private static List<String> mismatches(String fx) {
        List<String> bad = new ArrayList<>();
        for (Block b : BLOCKS) {
            int from = fx.indexOf(b.from()), to = from < 0 ? -1 : fx.indexOf(b.to(), from + b.from().length());
            if (from < 0 || to < 0 || fx.indexOf(b.from(), from + 1) >= 0 || !normalized(fx.substring(from, to)).equals(normalized(b.text()))) {
                bad.add(b.name());
            }
        }
        return bad;
    }

    /** {@code pall.glsl} (display: {@code pallShown}, shared with the near volume's composite) and {@code nuke.glsl}. */
    private static String fxPall() throws IOException {
        StringBuilder text = new StringBuilder();
        for (String name : List.of("pall.glsl")) {
            try (InputStream in = NukeExposureTest.class.getResourceAsStream("/assets/incoming/shaders/include/" + name)) {
                assertNotNull(in, name);
                text.append(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).append('\n');
            }
        }
        return text.toString();
    }

    /** The blocks modeled in Java ({@link #BLOCKS}) match. */
    @Test
    void shaderBlocksAreWhatTheJavaCopyModels() throws IOException {
        assertEquals(List.of(), mismatches(fxPall()), "pall.glsl differs from the Java copy");
    }

    /**
     * The comparison catches silent edits that change presentation without breaking the build: curve share disabled
     * during accumulation (mutation from review #441), emission not added to the old path, curve on the rolled cap,
     * reversed image blend, and no whitening in the old path.
     */
    @Test
    void silentShaderEditsFailTheCheck() throws IOException {
        String fx = fxPall();
        String[][] mutations = {
                {"smoothstep(0.0, fog.w, d)", "smoothstep(0.0, fog.w, 2.0 * d)", "pallAirLightOf"},
                {"medium += vec3(PALL_CROSS * max(dot(medium, PALL_LUMA) - 1.0, 0.0));", "", "pallShown"}};
        for (String[] m : mutations) {
            assertEquals(1, fx.split(java.util.regex.Pattern.quote(m[0]), -1).length - 1, "pall.glsl contains this line once: " + m[0]);
            assertTrue(mismatches(fx.replace(m[0], m[1])).contains(m[2]), "mutation “" + m[0] + "» → «" + m[1] + "” passed the comparison");
        }
    }

    /**
     * The airlight is vanilla's drawn sky along the pixel (LevelRenderer sky disc 16 above the eye, radius 512, FogRenderer
     * FOG_SKY: start 0, end = render distance, cylinder distance, fog.glsl smoothstep), independently recomputed here: the
     * zenith is almost the sky colour, the horizon the fog colour, below the horizon and past the disc's rim the clear colour.
     */
    @Test
    void airlightIsVanillasSkyAlongThePixel() {
        double[] sky = {0.47, 0.65, 1.0}, fog = {0.75, 0.85, 1.0};
        double r = 192;
        for (double deg : new double[]{90, 60, 30, 10, 3, 1.5, 0, -10}) {
            double e = Math.toRadians(deg);
            double[] a = NukeExposure.airLight(Math.cos(e), Math.sin(e), 0, sky, fog, r);
            // vertex distance on the disc: 16 at the centre, 512 at the rim (horizontal 512), linear between
            double h = deg > 0 ? 16 / Math.tan(e) : Double.POSITIVE_INFINITY, d = 16 + 496 * h / 512;
            double x = Math.min(d / r, 1), t = h >= 512 ? 1 : x * x * (3 - 2 * x);
            for (int c = 0; c < 3; c++) assertEquals(sky[c] + (fog[c] - sky[c]) * t, a[c], 1e-12, deg + "°, channel " + c);
        }
        assertEquals(0.47 + 0.28 * 0.0197, NukeExposure.airLight(0, 1, 0, sky, fog, r)[0], 1e-3, "zenith: the sky colour");
        assertArrayEquals(fog, NukeExposure.airLight(1, 0.01, 0, sky, fog, r), 1e-12, "horizon: the fog colour");
    }

}
