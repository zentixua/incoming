package ua.zentix.incoming.client.nuclear;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.nuclear.model.BlackBody;
import ua.zentix.incoming.nuclear.model.FireballModel;
import ua.zentix.incoming.nuclear.model.MushroomModel;
import ua.zentix.incoming.nuclear.model.ThermalModel;
import ua.zentix.incoming.util.Visibility;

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
 * ({@code mushroom.glsl}: {@code mushBallGain}, {@code mushFilm}, {@code mushFilmWhite}) match those here.
 */
class NukeExposureTest {
    /** Eye adaptation to daytime and nighttime sky ({@code Sight.adapted}: ambient^−4; nighttime ambient 0.17). */
    private static final double DAY = 1, NIGHT = Math.pow(0.17, -4);

    private static NukeBallSurface.Data pattern() {
        try (InputStream in = NukeExposureTest.class.getResourceAsStream("/assets/incoming/textures/fx/nukeball.png"); InputStream shape = NukeExposureTest.class.getResourceAsStream("/assets/incoming/textures/fx/nukeball.json")) {
            assertNotNull(in, "nukeball.png");
            return NukeBallSurface.parse(in, shape);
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
     * surface temperature variation, the fireball pattern (10th and 90th sphere percentiles), as drawn by {@code mushAt}:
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
                    MushroomField.ballSurface(t, hob, y, surface, d.rises(), ball);
                    double contrast = MushroomFieldContrast.of(ball[0]);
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
     * The rolled cap uses the old path, including through haze and dust (review #441: per-channel curves at 7–10 s
     * whitened its orange interior at night and dimmed it through haze; checking exposure alone misses this because
     * the curve changes emission even at exposure 1). Airburst 15 kt at 7 and 10 s, day and night: hot interior between
     * billows (core) and cap edge; matter covers 30 % or the whole pixel; haze and dust ahead transmit 100, 30 or 5 %.
     * The pall pixel ({@link NukeExposure#pixel}, a copy of the end of {@code main} in {@code fx_pall}) matches the old
     * path (emission with light). Applying the curve to everything (share 1, as in the first PR version) differs.
     * Transition from the curve to the old path has no jumps.
     */
    @Test
    void rolledCapIsComposedAsBeforeThroughHaze() {
        double worst = 0;
        for (double t : new double[]{7, 10}) {
            double roll = MushroomModel.rollUp(t, 15, false), film = NukeExposure.filmShare(roll);
            assertEquals(0, film, 1e-12, t + " s: cap rolled up (ring share " + roll + ")");
            double edge = MushroomModel.edgeTemperature(t, 15, false), core = MushroomModel.coreTemperature(t, 15, false);
            for (double adapt : new double[]{DAY, NIGHT}) {
                for (double kelvin : new double[]{core, edge}) {
                    for (double haze : new double[]{1, 0.3, 0.05}) {
                        for (double matter : new double[]{1, 0.3}) {
                            double gain = NukeExposure.gain(BlackBody.luminance(edge) * adapt * haze, adapt), k = haze * matter;
                            double[] light = new double[3], heat = new double[3], emitted = new double[3], before = new double[3];
                            cap(kelvin, adapt, k, gain, light, heat, emitted, before);
                            double[] now = new double[3], curve = new double[3];
                            NukeExposure.pixel(light, heat, emitted, film, k, now);
                            NukeExposure.pixel(light, heat, emitted, 1, k, curve);
                            String at = String.format(Locale.ROOT, "%.0f s %s, %.0f K, haze %.2f, matter %.1f", t, adapt == DAY ? "day" : "night",
                                    kelvin, haze, matter);
                            for (int c = 0; c < 3; c++) {
                                assertEquals(before[c], now[c], 1e-12, at + ", channel " + c);
                                worst = Math.max(worst, Math.abs(curve[c] - before[c]));
                            }
                        }
                    }
                }
            }
        }
        assertTrue(worst > 0.1, "applying the curve to everything would visibly change the cap: " + worst);
        // transition from the curve to the old path (15 kt, 4–8 s, night, through haze 0.3): a 0.05 s frame changes each pixel channel by
        // no more than 0.03 of screen range
        double[] last = null;
        for (double t = 4; t <= 8; t += 0.05) {
            double film = NukeExposure.filmShare(MushroomModel.rollUp(t, 15, false));
            double edge = MushroomModel.edgeTemperature(t, 15, false), gain = NukeExposure.gain(BlackBody.luminance(edge) * NIGHT * 0.3, NIGHT);
            double[] light = new double[3], heat = new double[3], emitted = new double[3], before = new double[3], px = new double[3];
            cap(MushroomModel.coreTemperature(t, 15, false), NIGHT, 0.3, gain, light, heat, emitted, before);
            NukeExposure.pixel(light, heat, emitted, film, 0.3, px);
            if (last != null) for (int c = 0; c < 3; c++) assertTrue(Math.abs(px[c] - last[c]) < 0.03, "jump at " + t + " s, channel " + c);
            last = px;
        }
    }

    /**
     * Rolled-cap pixel: black-body emission at {@code kelvin} (eye adaptation {@code adapt}) and sky light on it,
     * transmitted by share {@code k} (haze × matter): split into paths {@code light}, {@code heat}, {@code emitted};
     * the complete old path (emission with light, as in main) is in {@code before}.
     */
    private static void cap(double kelvin, double adapt, double k, double gain, double[] light, double[] heat, double[] emitted, double[] before) {
        double[] l = new double[4], all = new double[3];
        BlackBody.light(kelvin, l);
        for (int c = 0; c < 3; c++) {
            double sky = adapt > 1 ? 0.02 : 0.2;
            light[c] = k * sky;
            heat[c] = k * l[c] * adapt;
            emitted[c] = heat[c] * gain;
            all[c] = light[c] + heat[c];
        }
        NukeExposure.shown(all, k, before);
    }

    /**
     * The {@code fx_pall} blocks modeled in Java: the old path ({@code pallShown} ↔ {@link NukeExposure#shown}),
     * pixel composition at the end of {@code main} ({@link NukeExposure#pixel}), mushroom emission in the step
     * ({@code mushAt}: unchanged, with fireball exposure, curve share from ring share), the sum of mushrooms in a step
     * ({@code mushStep}), and ray accumulation with the same attenuation as light ({@code heat}, {@code emitted},
     * {@code filmed}), as split by {@link #cap}. Each complete block is compared (without comments, whitespace collapsed):
     * editing it in the shader requires updating this test and the Java copy together (the former line-by-line check
     * missed accumulation, review #441). Extract between the block anchors.
     */
    private record Block(String name, String from, String to, String text) {}

    private static final List<Block> BLOCKS = List.of(
            new Block("pallAirLightOf", "vec3 pallAirLightOf(vec3 dir, vec3 sky, vec4 fog) {", "// Two world distances", """
                    vec3 pallAirLightOf(vec3 dir, vec3 sky, vec4 fog) { float across = length(dir.xz);
                    if (dir.y <= 0.0 || across * 16.0 >= 512.0 * dir.y) return fog.rgb;
                    float d = 16.0 + (512.0 - 16.0) * (16.0 * across / dir.y) / 512.0;
                    return mix(sky, fog.rgb, d < fog.w ? smoothstep(0.0, fog.w, d) : 1.0); }
                    """),
            new Block("pallAirLight", "vec3 pallAirLight(vec3 dir) {", "// Add matter of opacity", """
                    vec3 pallAirLight(vec3 dir) { return pallAirLightOf(dir, PallAirSky, PallAirFog); }
                    """),
            new Block("pallShown", "vec3 pallShown(vec3 light, float cover)", "// Inverse of shoulder", """
                    vec3 pallShown(vec3 light, float cover) { float shownCover = cover; vec3 medium = light / max(cover, 1e-4);
                    float lum = dot(medium, PALL_LUMA); if (lum > 1.0 && cover > 1e-4) { shownCover = min(cover * lum, 1.0);
                    medium *= cover / shownCover; } medium += vec3(PALL_CROSS * max(dot(medium, PALL_LUMA) - 1.0, 0.0));
                    return shoulder(vec3(pallDisplay(medium.r), pallDisplay(medium.g), pallDisplay(medium.b))) * shownCover; }
                    """),
            new Block("mushAt (glow)", "vec3 thermal = bb * (1.0 - w * 0.6 * exp(-kd * escape));", "// Mushroom step at ray t", """
                    vec3 thermal = bb * (1.0 - w * 0.6 * exp(-kd * escape)); vec3 source = w * light;
                    if (fromCarpet > 0.0) source = mix(source, carpetLight, fromCarpet); hot = st * thermal * (1.0 - fromCarpet);
                    float key = dot(mushBlackBody(Sampler7, m.tAmb + m.dT * m.edge), LUMA) * PallBodyExposure * pallAir(PallAir, length(p), gDir.y);
                    glow = hot * (PallBodyExposure / max(PallExposure, 1e-9)) * mushBallGain(key, PallBodyExposure); float roll = clamp(m.ringR / max(MUSH_RING * m.capR, 1.0), 0.0, 1.0);
                    film = dot(hot, LUMA) * mushFilmShareLit(roll, key / max(PallBodyExposure, 1e-9)); return vec4(st * source, st); }
                    """),
            new Block("mushStep", "vec4 mushStep(", "// Mushrooms on the eye ray dir", """
                    vec4 mushStep(float t, float cone, out float gap, out vec3 heat, out vec3 glow, out float film) { vec4 sum = vec4(0.0);
                    heat = vec3(0.0); glow = vec3(0.0); film = 0.0; gap = 1e9; vec3 p = gDir * t; float open = -1.0;
                    for (int k = 0; k < gMushes; k++) {
                    vec2 span = gMushSpan[k]; if (span.y <= span.x || t > span.y) continue; if (t < span.x) { gap = min(gap, span.x - t);
                    continue; } Mush m = mushLoad(Sampler7, k); vec3 q = mushLocal(m, p); float g = mushGap(m, q); if (g > 0.0) {
                    gap = min(gap, g); continue; } if (open < 0.0) open = pallOpenHere(p); if (open <= 0.0) { gap = 0.0; break; }
                    float near, partFilm; vec3 partHeat, partGlow;
                    vec4 r = mushAt(k, m, p, q, cone, near, partHeat, partGlow, partFilm); gap = min(gap, r.w > 1e-7 ? 0.0 : 0.5 * max(near, 0.0));
                    sum += r * open; heat += partHeat * open; glow += partGlow * open; film += partFilm * open; } return sum; }
                    """),
            new Block("main (initial sums)", "vec3 heat = vec3(0.0), emitted = vec3(0.0);", "float transmit = 1.0;", """
                    vec3 heat = vec3(0.0), emitted = vec3(0.0); float filmed = 0.0;
                    """),
            new Block("main (ray accumulation)", "vec4 r = mushStep(tm, cone, gap, hot, glowing, film);", "tm += ds;", """
                    vec4 r = mushStep(tm, cone, gap, hot, glowing, film); float ds = clamp(gap + jitter * dsMin, dsMin, dsMax);
                    if (r.w > 1e-7) { ds = clamp(0.5 / r.w, dsMin, dsMax); ds = min(ds, m1 - tm); passesBefore(tm, light, transmit, haze);
                    float tr = exp(-r.w * ds), air = pallAir(PallAir, tm, dir.y); light += transmit * air * r.rgb * (1.0 - tr) / r.w;
                    haze += transmit * (1.0 - air) * (1.0 - tr); float part = transmit * air * (1.0 - tr) / r.w; heat += part * hot; emitted += part * glowing; filmed += part * film;
                    transmit *= tr; tauEye += r.w * ds; }
                    """),
            new Block("main (pixel assembly)", "float cover = max(1.0 - transmit - haze, 0.0);", "vec4 res = vec4(shown, min(transmit, 1.0));", """
                    float cover = max(1.0 - transmit - haze, 0.0);
                    vec3 airlight = haze * pallAirLight(dir);
                    vec3 shown = pallShown(light + heat, cover) + airlight;
                    float film = clamp(filmed / max(dot(heat, LUMA), 1e-30), 0.0, 1.0); if (film > 0.0) {
                    vec3 lin = pallLinear3(pallShown(light, cover) + airlight) + mushFilm3(emitted);
                    shown = mix(shown, min(vec3(pallDisplay(lin.r), pallDisplay(lin.g), pallDisplay(lin.b)), vec3(1.0)), film); }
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

    /** {@code pall.glsl} (display: {@code pallShown}, shared with the near volume's composite) and {@code fx_pall.glsl}. */
    private static String fxPall() throws IOException {
        StringBuilder text = new StringBuilder();
        for (String name : List.of("pall.glsl", "fx_pall.glsl")) {
            try (InputStream in = NukeExposureTest.class.getResourceAsStream("/assets/incoming/shaders/include/" + name)) {
                assertNotNull(in, name);
                text.append(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).append('\n');
            }
        }
        return text.toString();
    }

    /** The complete {@code fx_pall} blocks modeled in Java ({@link #BLOCKS}) match. */
    @Test
    void shaderBlocksAreWhatTheJavaCopyModels() throws IOException {
        assertEquals(List.of(), mismatches(fxPall()), "fx_pall differs from the Java copy (NukeExposure.pixel, cap)");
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
                {"filmed += part * film;", "filmed += part * 0.0;", "main (ray accumulation)"},
                {"vec3 shown = pallShown(light + heat, cover) + airlight;", "vec3 shown = pallShown(light, cover) + airlight;", "main (pixel assembly)"},
                {"vec3 airlight = haze * pallAirLight(dir);", "vec3 airlight = vec3(0.0);", "main (pixel assembly)"},
                {"smoothstep(0.0, fog.w, d)", "smoothstep(0.0, fog.w, 2.0 * d)", "pallAirLightOf"},
                {"return pallAirLightOf(dir, PallAirSky, PallAirFog);", "return pallAirLightOf(dir, PallAirFog.rgb, PallAirFog);", "pallAirLight"},
                {"film = dot(hot, LUMA) * mushFilmShareLit(roll, key / max(PallBodyExposure, 1e-9));", "film = dot(hot, LUMA) * mushFilmShare(roll);", "mushAt (glow)"},
                {"vec3(1.0)), film);", "vec3(1.0)), 1.0 - film);", "main (pixel assembly)"},
                {"heat += partHeat * open;", "heat += partGlow * open;", "mushStep"},
                {"haze += transmit * (1.0 - air) * (1.0 - tr);\n                float part", "float part", "main (ray accumulation)"},
                {"medium += vec3(PALL_CROSS * max(dot(medium, PALL_LUMA) - 1.0, 0.0));", "", "pallShown"}};
        for (String[] m : mutations) {
            assertEquals(1, fx.split(java.util.regex.Pattern.quote(m[0]), -1).length - 1, "fx_pall contains this line once: " + m[0]);
            assertTrue(mismatches(fx.replace(m[0], m[1])).contains(m[2]), "mutation “" + m[0] + "» → «" + m[1] + "” passed the comparison");
        }
    }

    /**
     * Sun through the cap at 240 s (release 3.13.0 check: the sun quad shone through a 15 kt cap 10 km away, cap optical depth
     * 11–130): through air haze, an opaque cap passes at most its own transmittance of what lies behind, for every haze share,
     * and the haze share shows the airlight. The previous law let 1 − air through: 86 % at air 0.14 (10 km of clear-day haze).
     */
    @Test
    void hazeNeverShowsWhatLiesBehindTheCap() {
        double[] perDepth = {0.06, 0.06, 0.06}, airLight = {0.7, 0.8, 1.0};
        for (double air : new double[]{1, 0.6, 0.14, 0.01}) {
            double[] light = new double[3], ray = {1, 0};
            // cap optical depth 30 in 60 steps of 0.5
            for (int i = 0; i < 60; i++) NukeExposure.airStep(light, ray, perDepth, Math.exp(-0.5), air);
            assertTrue(ray[0] <= Math.exp(-30) * 1.0001, "air " + air + ": the frame behind passes " + ray[0]);
            assertEquals((1 - air) * (1 - ray[0]), ray[1], 1e-9, "air " + air + ": haze share");
            double[] px = new double[3], cap = new double[3];
            NukeExposure.pixel(light, new double[3], new double[3], 0, 1 - ray[0] - ray[1], ray[1], airLight, px);
            NukeExposure.shown(light, 1 - ray[0] - ray[1], cap);
            for (int c = 0; c < 3; c++) {
                assertEquals(cap[c] + ray[1] * airLight[c], px[c], 1e-9, "air " + air + ", channel " + c + ": cap and airlight");
            }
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

    /**
     * Review #671: an opaque cap never shows the sun, wherever the sun and cap stand on screen — at the centre, 40° off axis,
     * at the screen's corner and through ×4 binoculars — and nothing drawn beside the cap (a dark wall 6° away) enters it.
     * The airlight takes the pixel's own direction and the frame's sky and fog colours only; the shader reads no texture for it.
     */
    @Test
    void opaqueCapNeverShowsTheSunNorItsNeighbours() throws IOException {
        double[] sky = {0.47, 0.65, 1.0}, fog = {0.75, 0.85, 1.0};
        double r = 192, fovY = Math.toRadians(70), aspect = 16.0 / 9;
        for (double zoom : new double[]{1, 4}) {
            double ty = Math.tan(fovY / zoom / 2), tx = ty * aspect;
            // pixel directions across the screen, view pitched 20° up toward a cap with the sun behind it
            for (double sx : new double[]{0, 0.5, 0.95}) {
                for (double sy : new double[]{0, 0.5, 0.95}) {
                    double vx = sx * tx, vy = sy * ty, pitch = Math.toRadians(20);
                    double y = vy * Math.cos(pitch) + Math.sin(pitch), z = Math.cos(pitch) - vy * Math.sin(pitch);
                    double n = Math.sqrt(vx * vx + y * y + z * z);
                    double[] air = NukeExposure.airLight(vx / n, y / n, z / n, sky, fog, r);
                    // cap of optical depth 30 seen through haze share 0.86, white sun (1, 1, 1) behind it
                    double[] light = new double[3], ray = {1, 0};
                    for (int i = 0; i < 60; i++) NukeExposure.airStep(light, ray, new double[]{0.06, 0.06, 0.06}, Math.exp(-0.5), 0.14);
                    double[] px = new double[3];
                    NukeExposure.pixel(light, new double[3], new double[3], 0, 1 - ray[0] - ray[1], ray[1], air, px);
                    for (int c = 0; c < 3; c++) {
                        double withSun = px[c] + ray[0] * 1.0;
                        assertTrue(air[c] <= Math.max(sky[c], fog[c]) + 1e-12, "zoom " + zoom + " at " + sx + ", " + sy + ": airlight above the sky");
                        assertTrue(withSun - px[c] < 1e-12, "zoom " + zoom + " at " + sx + ", " + sy + ": the sun shows through the cap");
                    }
                }
            }
        }
        String body = fxPall();
        body = body.substring(body.indexOf("vec3 pallAirLight(vec3 dir) {"), body.indexOf("// Add matter of opacity"));
        assertTrue(!body.contains("texture(") && !body.contains("texelFetch("), "pallAirLight samples nothing drawn: " + body);
    }

    /** Without haze (air 1) the step is the old one: matter light only; a far cap (air → 0) is all airlight, no matter light. */
    @Test
    void airlightOnlyReplacesWhatHazeHides() {
        double[] perDepth = {0.3, 0.4, 0.5};
        double[] clear = new double[3], ray = {1, 0};
        NukeExposure.airStep(clear, ray, perDepth, 0.25, 1);
        assertEquals(0.25, ray[0], 1e-12);
        assertEquals(0, ray[1], 1e-12);
        for (int c = 0; c < 3; c++) assertEquals(perDepth[c] * 0.75, clear[c], 1e-12);
        double[] far = new double[3], farRay = {1, 0};
        NukeExposure.airStep(far, farRay, perDepth, 0.25, 0);
        assertEquals(0.25, farRay[0], 1e-12);
        assertEquals(0.75, farRay[1], 1e-12);
        for (int c = 0; c < 3; c++) assertEquals(0, far[c], 1e-12);
    }

    /** Helper: pattern visibility at the frame position ({@code mushBallContrast}); it emerges before front breakaway. */
    private static final class MushroomFieldContrast {
        static double of(double frame) {
            return Math.max(0, Math.min(1, frame + 1));
        }
    }

    /**
     * As the fireball cools, it darkens on screen and turns orange and red rather than keeping one brightness: for 15 kt,
     * the surface only darkens from 0.5 to 10 s, day and night; nearly white at 0.5 s (≥ 0.9 screen range), no brighter
     * than 0.6 at 7 s. The hot interior between billows of the rolled cap (core with surface-based exposure) is overexposed
     * again at 7–10 s, as before: the frame has returned to scene exposure.
     */
    @Test
    void coolingBallDarkensOnScreen() {
        for (double adapt : new double[]{DAY, NIGHT}) {
            double last = 2;
            for (double t : new double[]{0.5, 1, 2, 3, 5, 7, 10}) {
                double edge = MushroomModel.edgeTemperature(t, 15, false), core = MushroomModel.coreTemperature(t, 15, false);
                double gain = NukeExposure.gain(BlackBody.luminance(edge) * adapt, adapt);
                double s = shown(edge, adapt, gain);
                assertTrue(s < last, t + " s: " + s + " after " + last);
                if (t == 0.5) assertTrue(s >= 0.9, "0.5 s: " + s);
                if (t == 7) assertTrue(s <= 0.6, "7 s: " + s);
                if (t >= 7) assertTrue(shown(core, adapt, gain) > 0.95, t + " s: cap interior " + shown(core, adapt, gain));
                last = s;
            }
        }
    }

    /**
     * Dim emission stays as before: exposure barely changes (below 0.05 daytime white or 0.01 nighttime white on screen,
     * within 10 %), and the film curve is monotonic and no brighter than white.
     */
    @Test
    void dimGlowKeepsItsExposureAndTheCurveIsMonotonic() {
        assertTrue(NukeExposure.gain(0.05, DAY) > 0.9 && NukeExposure.gain(0.01, NIGHT) > 0.9, "almost no correction for dim emission");
        double last = -1;
        for (double x = 0; x < 40; x += 0.01) {
            double f = NukeExposure.film(x);
            assertTrue(f >= last && f <= 1, "x " + x);
            last = f;
        }
        // core-based fireball exposure only darkens, more strongly for a brighter core; curve input grows with brightness
        double lastKey = 0;
        for (double key = 0.01; key < 1e6; key *= 1.1) {
            double x = key * NukeExposure.gain(key, DAY);
            assertTrue(NukeExposure.gain(key, DAY) <= 1 && x > lastKey, "key " + key);
            lastKey = x;
        }
    }

    /**
     * Fireball-light cap on the Wilson shell and glare ({@link NukeExposure#cap}) is the on-screen fireball itself:
     * its surface as drawn by {@code mushAt} (surface-based exposure), no brighter than the hot interior;
     * nearly white at the second maximum.
     */
    @Test
    void capIsTheBallOnScreen() {
        double[] l = new double[4], cap = new double[3], edge = new double[3], core = new double[3];
        for (double t : new double[]{0.12, 0.5, 1, 3, 5, 7}) {
            double te = MushroomModel.edgeTemperature(t, 15, false), tc = MushroomModel.coreTemperature(t, 15, false);
            double gain = NukeExposure.gain(BlackBody.luminance(te), DAY);
            BlackBody.light(te, l);
            NukeExposure.cap(l[0], l[1], l[2], DAY, cap);
            NukeExposure.screen(l[0], l[1], l[2], gain, edge);
            BlackBody.light(tc, l);
            NukeExposure.screen(l[0], l[1], l[2], gain, core);
            for (int c = 0; c < 3; c++) {
                assertEquals(edge[c], cap[c], 2e-3, t + " s, channel " + c);
                assertTrue(cap[c] <= core[c] + 1e-4, t + " s, channel " + c + ": " + cap[c] + " brighter than the interior " + core[c]);
            }
        }
        BlackBody.light(FireballModel.PEAK_K, l);
        NukeExposure.cap(l[0], l[1], l[2], DAY, cap);
        for (double c : cap) assertTrue(c > 0.85, "nearly white at the second maximum: " + c);
    }

    /**
     * Flash frame: daytime 15 kt at 1.4 km is white until the second maximum; ~0.25 s later, dark areas are visible
     * (overexposure below 100: lens-scattered light no longer whitens the frame); overexposure is at most 4 at 0.5 s,
     * at most 1.15 after one second, and by 1.5 s the frame has caught up with the flash (previously the screen stayed
     * white for the 1.24 s pulse and faded for another 2–4 s). Camera light follows physics
     * ({@code NukeFlash.flashOnCamera}): ~2 000 noon white walls at 1.4 km and ~200 at 5 km.
     */
    @Test
    void frameCatchesUpWithTheFlashInASecond() {
        double near = flash(1400), far = flash(5000);
        assertTrue(near > 1000 && near < 4000, "1.4 km: " + near);
        assertTrue(far > 100 && far < 400, "5 km: " + far);
        double tm = FireballModel.secondMaximumSeconds(15);
        assertEquals(near, NukeExposure.overexposure(near, -0.05), 1e-9, "before the maximum: all flash light");
        assertTrue(NukeExposure.overexposure(near, 0.25) < 100, "0.25 s");
        assertTrue(NukeExposure.overexposure(near, 0.5 - tm) < 4, "0.5 s");
        assertTrue(NukeExposure.overexposure(near, 1 - tm) < 1.15, "1 s");
        assertTrue(NukeExposure.overexposure(near, 1.5 - tm) < 1.05, "1.5 s");
        assertTrue(NukeExposure.settled(near, 1.004) < 2, "the frame caught up with the flash");
        // sooner at a distance, later at night
        assertTrue(NukeExposure.overexposure(far, 0.5) < NukeExposure.overexposure(near, 0.5));
        assertTrue(NukeExposure.overexposure(near * NIGHT, 0.5) > NukeExposure.overexposure(near, 0.5));
        double last = Double.MAX_VALUE;
        for (double u = 0; u < 3; u += 0.01) {
            double x = NukeExposure.overexposure(near, u);
            assertTrue(x <= last && x >= 1, "no upward jumps: " + u);
            last = x;
        }
    }

    /**
     * The Wilson shell sees a fireball disc tens of degrees wide ({@code hgDisc} in {@code fx_pall}): toward the axis,
     * the Henyey–Greenstein phase is averaged over the disc cone (matching numerical phase integration over the cone),
     * rather than a point-source peak (for droplets at g 0.85: 82 versus ~11 for a 30° disc); a distant fireball and
     * directions farther from the axis use the phase itself.
     */
    @Test
    void wilsonShellSeesTheBallAsADisc() throws IOException {
        String fx;
        try (InputStream in = NukeExposureTest.class.getResourceAsStream("/assets/incoming/shaders/include/fx_pall.glsl")) {
            assertNotNull(in, "fx_pall.glsl");
            fx = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).replaceAll("//[^\n]*", "");
        }
        GlslFunction disc = GlslFunction.parse(fx, "hgDisc"), hg = GlslFunction.parse(fx, "hg");
        double g = 0.85;
        for (double alpha : new double[]{5, 15, 30, 60}) {
            double mu0 = Math.cos(Math.toRadians(alpha)), sum = 0;
            int n = 20000;
            for (int i = 0; i < n; i++) {
                double mu = mu0 + (1 - mu0) * (i + 0.5) / n;
                sum += hg.call(Map.of("g", g, "c", mu));
            }
            assertEquals(sum / n, disc.call(Map.of("g", g, "c", 1.0, "mu0", mu0)), 1e-3 * sum / n, "disc " + alpha + "°");
            assertEquals(hg.call(Map.of("g", g, "c", -0.5)), disc.call(Map.of("g", g, "c", -0.5, "mu0", mu0)), 1e-9, "backward: phase");
        }
        assertEquals(hg.call(Map.of("g", g, "c", 1.0)), disc.call(Map.of("g", g, "c", 1.0, "mu0", 1 - 1e-5)), 1e-6, "point source: phase peak");
        assertTrue(disc.call(Map.of("g", g, "c", 1.0, "mu0", Math.cos(Math.toRadians(30)))) < 0.2 * hg.call(Map.of("g", g, "c", 1.0)));
    }

    /** Daytime camera light at the second maximum in clear weather (as in {@code NukeFlash.flashOnCamera}). */
    private static double flash(double distM) {
        double r = FireballModel.maxRadius(15, false);
        return BlackBody.luminance(FireballModel.PEAK_K) * r * r / Math.max(distM * distM, r * r) * ThermalModel.transmittance(distM, Visibility.CLEAR);
    }

    /**
     * Highest frame exposure of the cap surface from 2 s to 2 min (seen × camera gain, the glare input in
     * {@code NukeRenderer.fireballs}): {@code ground} m from ground zero, airburst at 240·∛Y m or surface burst.
     */
    private static double handoffExposure(double yieldKt, boolean surface, double ground, double adapt) {
        double hob = surface ? 0 : 240 * Math.cbrt(yieldKt), max = 0;
        for (double t = 2; t < 120; t += 0.05) {
            double h = FireballModel.centreHeight(t, hob, yieldKt, surface);
            double lit = BlackBody.luminance(MushroomModel.edgeTemperature(t, yieldKt, surface))
                    * ThermalModel.transmittance(Math.hypot(ground, h), Visibility.CLEAR);
            double seen = lit * adapt, film = NukeExposure.filmShare(MushroomModel.rollUp(t, yieldKt, surface), lit);
            max = Math.max(max, seen * (film * NukeExposure.gain(seen, adapt) + 1 - film));
        }
        return max;
    }

    /**
     * The camera hands the cap to sky exposure only once its surface has dimmed ({@link NukeExposure#filmShare(double, double)}):
     * 0.1–15 kt keep the ring-share handoff exactly, and from 50 kt to 1 Mt the handoff never blows the frame more than twice
     * as much as 15 kt at 1 km does. Before, rollup came while a big cap was still bright: a 250 kt cap at 2.2 km was exposed
     * ×23 at 10 s (glare from 18° to 40° around the ball), 1 Mt ×80.
     */
    @Test
    void bigCapsDoNotBlowTheFrameAgainAtRollup() {
        for (double y : new double[]{0.1, 1, 5, 15}) {
            for (boolean surface : new boolean[]{false, true}) {
                for (double t = 0; t < 120; t += 0.01) {
                    double roll = MushroomModel.rollUp(t, y, surface);
                    double lit = BlackBody.luminance(MushroomModel.edgeTemperature(t, y, surface));
                    assertEquals(NukeExposure.filmShare(roll), NukeExposure.filmShare(roll, lit), 1e-12, y + " kt at " + t + " s");
                }
            }
        }
        for (double adapt : new double[]{DAY, NIGHT}) {
            double reference = handoffExposure(15, false, 1000, adapt);
            for (double y : new double[]{50, 100, 250, 500, 1000}) {
                for (boolean surface : new boolean[]{false, true}) {
                    for (double ground : new double[]{1000, 2200, 4000, 8000, 16000}) {
                        double x = handoffExposure(y, surface, ground, adapt);
                        assertTrue(x <= 2 * reference, String.format(Locale.ROOT, "%s kt %s at %.0f m, adapt %.0f: ×%.1f, 15 kt ×%.1f",
                                y, surface ? "surface" : "air", ground, adapt, x, reference));
                    }
                }
            }
        }
    }
}
