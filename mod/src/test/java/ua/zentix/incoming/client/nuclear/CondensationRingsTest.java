package ua.zentix.incoming.client.nuclear;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.scene.light.Sight;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The mist a nuclear wave leaves in moist air ({@link CondensationRings}, {@link MoistLayers}). */
class CondensationRingsTest {
    private static final float CLEAR = 20_000, RAIN = 5_000, THUNDER = 1_000;
    private static final long DAY = 100_000;

    static Detonation burst(double kt, double hob, double x, double z, long time, float visibility, float scale) {
        return new Detonation(1, new Vec3(x, 64 + hob * scale, z), 64, kt, hob < 1, time, 0, 5, visibility, 7, scale, false, .6f);
    }

    private static CondensationRings of(double kt, double hob, long time, float visibility) { return new CondensationRings(burst(kt, hob, 0, 0, time, visibility, 1), 63); }

    private static double most(CondensationRings.Mist m, double t) {
        double most = 0;
        for (int i = 0; i < CondensationRings.NODES; i++) most = Math.max(most, m.extinction(i, t));
        return most;
    }

    /** Water of all rings, by their depth over their area, over their life. */
    private static double strength(CondensationRings r) {
        double sum = 0;
        for (CondensationRings.Mist m : r.mists) if (m.layer != null) for (double t = 1; t < 40; t += 1) for (int i = 0; i < CondensationRings.NODES; i++) {
            double r1 = m.reach * i / (CondensationRings.NODES - 1);
            sum += m.extinction(i, t) * m.layer.half() * r1 * m.reach;
        }
        return sum;
    }

    @Test
    void dryAirHasNone() {
        for (double kt : new double[]{1, 15, 100, 1000}) for (long time = 0; time < 10 * DAY; time += DAY) {
            CondensationRings r = new CondensationRings(burst(kt, 0, 0, 0, time, CLEAR, 1), 63, .1);
            assertTrue(r.mists.isEmpty(), kt + " kt in a desert's air");
            for (double t = 0; t < 200; t += 5) assertTrue(!r.on(t));
        }
        assertTrue(MoistLayers.over(0, 0, 0, .3).isEmpty());
    }

    /** In clear weather, the usual case, every yield has one plain ring at least and three at most, three bursts of four several, and hardly two days alike. */
    @Test
    void clearWeatherHasRingsAndNotAlwaysTheSame() {
        for (double[] c : new double[][]{{15, 500}, {15, 0}, {100, 0}, {1000, 2000}}) {
            java.util.Set<String> seen = new java.util.HashSet<>();
            int with = 0, all = 0;
            for (long time = 0; time < 40 * DAY; time += DAY) {
                int plain = 0;
                StringBuilder heights = new StringBuilder();
                for (CondensationRings.Mist m : of(c[0], c[1], time, CLEAR).mists) {
                    double best = 0;
                    // while the cloud is young, at the burst's own pace
                    for (double t = 3; t < 25; t += .5) best = Math.max(best, most(m, t * Math.cbrt(c[0] / 15)) * (m.layer == null ? 0 : m.layer.half()));
                    if (best > .08) { plain++; heights.append(Math.round(m.height / 25)).append(' '); }
                }
                assertTrue(plain >= 1 && plain <= 3, c[0] + " kt: " + plain + " plain rings");
                all++; if (plain >= 2) with++;
                seen.add(heights.toString());
            }
            assertTrue(with >= .75 * all, c[0] + " kt: at least two plain rings in " + with + " of " + all);
            assertTrue(seen.size() > .8 * all, c[0] + " kt: " + seen.size() + " different sets of " + all);
        }
    }

    /** What two clients hold is made from the detonation alone; the one who joins late, in other weather, has the same; so has a burst minutes later nearby. */
    @Test
    void everybodySeesTheSame() {
        CondensationRings one = of(15, 500, 12_345, CLEAR), late = of(15, 500, 12_345, CLEAR);
        float[] a = new float[CondensationRings.ROWS * CondensationRings.TEXELS * 4], b = a.clone();
        Vec3 eye = new Vec3(4000, 70, 300);
        // the first has watched from the start, the other sees its first frame at 9 s
        for (double t = 0; t < 9; t += .05) one.write(t, eye, 0, a, 0);
        java.util.Arrays.fill(a, 0);
        assertEquals(one.write(9, eye, 0, a, 0), late.write(9, eye, 0, b, 0));
        org.junit.jupiter.api.Assertions.assertArrayEquals(b, a, 0);
        List<MoistLayers.Layer> now = MoistLayers.over(100, 200, 50_000, .7), soon = MoistLayers.over(180, 150, 50_000 + 5 * 60 * 20, .7);
        for (MoistLayers.Layer l : now) if (l.humidity() > .85) {
            MoistLayers.Layer same = soon.stream().filter(x -> x.number() == l.number()).findFirst().orElseThrow();
            assertEquals(l.height(), same.height(), .12 * l.height());
            assertEquals(l.humidity(), same.humidity(), .12);
        }
    }

    @Test
    void strongerInRain() {
        for (float wet : new float[]{RAIN, THUNDER}) for (long time = 0; time < 8 * DAY; time += DAY) {
            CondensationRings clear = of(15, 500, time, CLEAR), rain = of(15, 500, time, wet);
            assertTrue(strength(rain) > strength(clear), "rain " + strength(rain) + ", clear " + strength(clear));
            assertTrue(most(rain.mists.getFirst(), 4) > 0 && rain.mists.getFirst().until > 2 * clear.mists.getFirst().until, "the dome between the layers lasts in rain");
        }
    }

    /** No ring stands still for long: all of it is gone when it says so, and the middle opens before the edge. */
    @Test
    void theyOpenAndMelt() {
        int seen = 0;
        for (long time = 0; time < 12 * DAY; time += DAY) {
            CondensationRings r = of(15, 0, time, CLEAR);
            assertTrue(r.until() < 90, "gone after " + r.until());
            for (CondensationRings.Mist m : r.mists) {
                assertTrue(most(m, m.until + .01) < 2e-4, "left at its end: " + most(m, m.until));
                if (m.layer == null || m.height > 700 || m.layer.humidity() < .9) continue;
                double t = 9;
                if (most(m, t) < 1e-3) continue;
                seen++;
                assertTrue(m.extinction(0, t) < .5 * most(m, t), "hollow at " + m.height + " m: " + m.extinction(0, t) + " of " + most(m, t));
            }
        }
        assertTrue(seen >= 3, "moist sheets still there at 9 s: " + seen);
    }

    /** From one frame to the next at 50 a second the depth changes by little: mist closest to the burst, born behind the flash in strongly cooled air, takes several frames to stand whole, all else longer. */
    @Test
    void noStepInTime() {
        for (double[] c : new double[][]{{15, 500}, {1000, 0}}) for (float v : new float[]{CLEAR, RAIN}) {
            CondensationRings r = of(c[0], c[1], 3 * DAY, v);
            float[] before = new float[CondensationRings.ROWS * CondensationRings.TEXELS * 4], now = before.clone();
            Vec3 eye = new Vec3(5000, 70, 0);
            for (double t = .02; t < r.until() + 1; t += .02) {
                java.util.Arrays.fill(now, 0);
                int rows = r.write(t, eye, 0, now, 0);
                Map<Integer, Integer> was = new java.util.HashMap<>();
                for (int k = 0; k < CondensationRings.ROWS; k++) if (before[k * CondensationRings.TEXELS * 4 + 3] > 0) was.put(Math.round(before[k * CondensationRings.TEXELS * 4 + 1]), k);
                for (int k = 0; k < rows; k++) {
                    int at = k * CondensationRings.TEXELS * 4;
                    Integer old = was.get(Math.round(now[at + 1]));
                    double across = now[at + 3] > 1.5 ? 1 : Math.sqrt(Math.PI) * now[at + 4];
                    for (int i = 0; i < CondensationRings.NODES; i++) {
                        int n = at + 4 * (CondensationRings.HEAD + i);
                        double prior = old == null ? 0 : before[old * CondensationRings.TEXELS * 4 + 4 * (CondensationRings.HEAD + i)];
                        assertEquals(prior * across, now[n] * across, .08, c[0] + " kt, node " + i + " at " + t);
                        assertTrue(now[n] >= 0 && now[n] * across <= (now[at + 3] > 1.5 ? CondensationRings.DOME_IN_RAIN : CondensationRings.SHEET) + 1e-6 && now[n + 1] >= 0 && now[n + 1] <= 1);
                    }
                }
                float[] x = before; before = now; now = x;
            }
        }
    }

    /** Mist lies behind the front, never before it, and does not come and go as the wave passes from node to node, in rain too, where it reaches farthest. */
    @Test
    void behindTheFrontAndSteady() {
        for (double[] c : new double[][]{{15, 500}, {15, 0}, {1000, 2000}}) for (float v : new float[]{CLEAR, RAIN}) {
            CondensationRings r = of(c[0], c[1], 3 * DAY, v);
            double pace = Math.cbrt(c[0] / 15);
            for (CondensationRings.Mist m : r.mists) {
                double step = m.reach / (CondensationRings.NODES - 1), most = 0, before = 0;
                boolean falling = false;
                assertTrue(step < 90 * pace, "nodes " + step + " m apart");
                for (double t = .5 * pace; t < m.until; t += .1 * pace) {
                    assertTrue(m.extinction(CondensationRings.NODES - 1, t) < 1e-9, "no hard rim at its reach");
                    double front = r.d.metres(r.d.frontRadius(t * 20)), across = m.layer == null ? 0 : Math.abs(m.height - c[1]), sum = 0;
                    for (int i = 0; i < CondensationRings.NODES; i++) {
                        double e = m.extinction(i, t);
                        sum += e * step;
                        if (e > 0) assertTrue(Math.hypot(i * step, across) <= front + 1, "mist at " + i * step + ", front at " + front);
                    }
                    most = Math.max(most, sum);
                    if (sum < .5 * most) falling = true;
                    if (falling) assertTrue(sum <= Math.max(before, .6 * most), c[0] + " kt: mist comes again at " + t + ": " + before + " to " + sum + " of " + most);
                    before = sum;
                }
            }
        }
    }

    /** A smaller scale of effects has the same rings, smaller and sooner. */
    @Test
    void scaleOfEffects() {
        CondensationRings whole = new CondensationRings(burst(15, 500, 0, 0, 5000, CLEAR, 1), 64), half = new CondensationRings(burst(15, 500, 0, 0, 5000, CLEAR, .25f), 64);
        assertEquals(whole.mists.size(), half.mists.size());
        for (int i = 0; i < whole.mists.size(); i++) assertEquals(whole.mists.get(i).height, half.mists.get(i).height, 1);
        // seconds of the model are the same, blocks are fewer
        float[] a = new float[CondensationRings.ROWS * CondensationRings.TEXELS * 4], b = a.clone();
        whole.write(4, Vec3.ZERO, 0, a, 0); half.write(4, Vec3.ZERO, 0, b, 0);
        assertTrue(a[6] > 0); assertEquals(.25 * a[6], b[6], .05 * a[6], "reach in blocks");
    }

    /** Mist lit by a ball is held under what the picture shows of its fire at that second, at any light. */
    @Test
    void neverOutshinesTheBall() throws IOException {
        String s = Files.readString(Path.of("src/main/resources/assets/incoming/shaders/include/rings.glsl"));
        GlslFunction under = GlslFunction.parse(s, "ringUnder"), torn = GlslFunction.parse(s, "ringTorn");
        for (double cap = 1e-3; cap < 2; cap *= 1.7) for (double l = 1e-4; l < 1e4; l *= 2.3) {
            double shown = under.call(Map.of("l", l, "cap", cap));
            assertTrue(shown <= cap && shown <= l * (1 + 1e-9), l + " under " + cap + ": " + shown);
        }
        String core = Files.readString(Path.of("src/main/resources/assets/incoming/shaders/core/fx_rings.fsh"));
        assertTrue(core.contains("* ringUnder(nukeFilm(key), RINGS_UNDER * fire);") && s.contains("const float RINGS_UNDER = 0.85;"), "the light of the mist goes under the fire's by a share of it");
        // the fire on the picture: white at 2.5 s of 15 kt, dimmer every second after, never brighter again
        double before = 1;
        for (double t = 2; t < 30; t += .25) {
            double fire = NukeRings.shown(NukeBall.fire(ua.zentix.incoming.nuclear.model.MushroomModel.shape(t, 15, 500, false), 15, false));
            assertTrue(fire <= before + 1e-9 && fire >= 0, "dims with the fire: " + fire + " at " + t);
            if (t == 8) assertTrue(fire > .15 && fire < .32, "a dark red cap at 8 s: " + fire);
            before = fire;
        }
        GlslFunction bent = GlslFunction.parse(s, "ringBent");
        for (double n = 0; n <= 1; n += .1) assertTrue(bent.call(Map.of("n", n)) >= 1, "no mist before the front");
        GlslFunction across = GlslFunction.parse(s, "ringAcross");
        for (double tau = 0; tau < 50; tau += .1) assertTrue(across.call(Map.of("tau", tau)) <= Math.min(tau, 1.3) + 1e-9, "the ball and the stem are seen through a sheet from its edge");
        for (double n = 0; n <= 1; n += .1) {
            double last = Double.MAX_VALUE, most = torn.call(Map.of("n", n, "dried", 0.0));
            for (int i = 0; i <= 50; i++) {
                double dried = i / 50.0, k = torn.call(Map.of("n", n, "dried", dried));
                assertTrue(k >= 0 && k <= last + 1e-9 && (i == 0 || last - k < .2 * most), "tears smoothly");
                last = k;
            }
            assertEquals(0, last, 1e-6, "all of it is torn when it has dried");
        }
    }

    /** Whole while young; later two or three dense stretches and thin ones round every ring, no two rings alike, without a seam and in no hurry. */
    @Test
    void unevenRoundItsCircleOnlyLater() throws IOException {
        String s = Files.readString(Path.of("src/main/resources/assets/incoming/shaders/include/rings.glsl"));
        GlslFunction stretch = GlslFunction.parse(s, "ringStretch"), dense = GlslFunction.parse(s, "ringDense");
        CondensationRings r = of(15, 500, 0, CLEAR);
        assertEquals(0, r.uneven(2.5), 0); assertEquals(1, r.uneven(6), 0);
        for (double t = 0; t < 8; t += .02) assertTrue(Math.abs(r.uneven(t + .02) - r.uneven(t)) < .02);
        for (int k = 1; k <= 10; k++) {
            double seed = k * .754877 % 1, low = 9, high = 0, turn = 2 * Math.PI, last = 0;
            for (double a = 0; a < turn; a += .02) {
                double d = dense.call(Map.of("stretch", stretch.call(Map.of("a", a, "seed", seed)), "uneven", 1.0));
                assertEquals(1, dense.call(Map.of("stretch", .1, "uneven", 0.0)), 1e-9);
                assertTrue(a == 0 || Math.abs(d - last) < .09, "long stretches, no tears");
                low = Math.min(low, d); high = Math.max(high, d); last = d;
            }
            assertTrue(low < .5 && high > 1.1, "ring " + k + ": " + low + " to " + high);
            assertEquals(stretch.call(Map.of("a", 0.0, "seed", seed)), stretch.call(Map.of("a", turn, "seed", seed)), 1e-6);
        }
    }

    /** The mist takes the sun at its own height: at a low sun that is several times the ground's. */
    @Test
    void theSunAtItsHeight() throws IOException {
        double[] ground = new double[3], up = new double[3];
        double sun = Math.sin(Math.toRadians(3));
        Sight.sunThroughAir(sun, 0, ground); Sight.sunThroughAir(sun, 3000, up);
        assertTrue(up[1] > 3 * ground[1]);
        assertTrue(Files.readString(Path.of("src/main/java/ua/zentix/incoming/client/nuclear/NukeRings.java")).contains("SKY.sunAt(SKY.eyeUp + top, BEAM)"));
    }
}
