package ua.zentix.incoming.client.nuclear;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.layer.RingPass;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.scene.light.Sight;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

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
                        if (!(Math.abs(prior - now[n]) * across <= .08)) fail(c[0] + " kt, node " + i + " at " + t + ": " + prior * across + " to " + now[n] * across);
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
                        if (e > 0 && !(Math.hypot(i * step, across) <= front + 1)) fail("mist at " + i * step + ", front at " + front);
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
        GlslFunction under = GlslFunction.parse(s, "ringUnder");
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
        for (double n = 0; n <= 1; n += .5) for (double m = 0; m <= 1; m += .5) {
            double was = 0;
            for (double share = .01; share < 1.205; share += .01) {
                double b = bent.call(Map.of("broad", n, "finer", m, "share", share));
                assertTrue(b >= 1 && share * b > was, "no mist before the front, and none folded over itself: " + b + " at " + share);
                was = share * b;
            }
            assertEquals(1.115, was / 1.2, 1e-6, "the outer rim is a circle, whatever the noise");
        }
        GlslFunction across = GlslFunction.parse(s, "ringAcross");
        for (double tau = 0; tau < 50; tau += .1) assertTrue(across.call(Map.of("tau", tau)) <= Math.min(tau, 1.3) + 1e-9, "the ball and the stem are seen through a sheet from its edge");
    }

    /**
     * At no second of its life is a ring one or two clouds: the emptiest half of its circle always holds a good share of its mist, and no twelfth of it is bare while the ring stands. Long
     * stretches of two or three to the circle left .02 of the mean over whole twelfths from 5 s on, and an old ring hung as a pair of ears beside the cap.
     */
    @Test
    void aRingToItsEnd() throws IOException {
        String s = Files.readString(Path.of("src/main/resources/assets/incoming/shaders/include/rings.glsl"));
        GlslFunction patch = GlslFunction.parse(s, "ringPatch"), dense = GlslFunction.parse(s, "ringDense"), melt = GlslFunction.parse(s, "ringMelt"), bent = GlslFunction.parse(s, "ringBent");
        float[] red = RingPass.patches(), green = RingPass.sway();
        int turns = 48, ways = 40, head = 4 * CondensationRings.HEAD, seen = 0;
        for (int day = 0; day < 6; day++) {
            CondensationRings r = of(15, 500, day * DAY, CLEAR);
            float[] table = new float[CondensationRings.ROWS * CondensationRings.TEXELS * 4];
            Map<Integer, Double> whole = new java.util.HashMap<>();
            for (double t = 3; t <= 14; t += .5) {
                int rows = r.write(t, new Vec3(0, 64, 0), 0, table, 0);
                for (int row = 0; row < rows; row++) {
                    int at = row * CondensationRings.TEXELS * 4;
                    if (table[at + 3] > 1.5) continue;
                    double[] round = new double[turns];
                    double all = 0;
                    for (int k = 0; k < turns; k++) {
                        for (int w = 1; w < ways; w++) {
                            double way = table[at + 6] * w / ways, u = (double) k / turns + table[at + 8], v = way * table[at + 10] + table[at + 9];
                            double n = read(red, u, v), finer = read(red, 2 * u + .37, .7 * v + table[at + 8]), broad = read(green, u, v), uneven = table[at + 12];
                            double x = Math.min(1, way * bent.call(Map.of("broad", broad, "finer", finer, "share", way / Math.max(1, table[at + 15]))) / table[at + 6]) * (CondensationRings.NODES - 1);
                            int i = Math.min((int) x, CondensationRings.NODES - 2), node = at + head + 4 * i;
                            double depth = table[node] + (table[node + 4] - table[node]) * (x - i), dried = table[node + 1] + (table[node + 5] - table[node + 1]) * (x - i);
                            if (depth <= 0) continue;
                            double p = patch.call(Map.of("n", n, "finer", finer));
                            round[k] += depth * table[at + 4] * way * melt.call(Map.of("patchy", p, "dried", dried, "uneven", uneven)) * dense.call(Map.of("patchy", p, "uneven", uneven)) * (.85 + .3 * broad);
                        }
                        all += round[k];
                    }
                    if (all <= 0) continue;
                    seen++;
                    // the ring stands while it holds a third of the most it had; after that it is remains, but still of a whole circle
                    boolean stands = all > whole.merge(Math.round(table[at + 1]), all, Math::max) / 3;
                    // the last fiftieth is not seen
                    if (all < .02 * whole.get(Math.round(table[at + 1]))) continue;
                    for (int k = 0; k < turns; k++) {
                        double half = 0, twelfth = 0;
                        for (int q = 0; q < turns / 2; q++) half += round[(k + q) % turns];
                        for (int q = 0; q < turns / 12; q++) twelfth += round[(k + q) % turns];
                        assertTrue(half > (stands ? .3 : .22) * all, "half a circle holds " + half / all + " of what is left, " + all / whole.get(Math.round(table[at + 1])) + ", at " + t + " s, day " + day + ", ring " + row);
                        assertTrue(!stands || twelfth > .3 * all / 12, "a twelfth holds " + 12 * twelfth / all + " of the mean at " + t + " s, day " + day + ", ring " + row);
                    }
                }
            }
        }
        assertTrue(seen > 40, "rings looked at: " + seen);
    }

    /** The picture is drawn only in a rectangle of the screen: from anywhere all the mist there is, by the table's own reach of it, lies inside. And two bursts never ask for more rows than the table has. */
    @Test
    void theRectangleHoldsTheMist() {
        java.util.Random random = new java.util.Random(5);
        RingPass.Frame f = new RingPass.Frame();
        int inside = 0, cut = 0;
        for (int n = 0; n < 60; n++) {
            Vec3 eye = new Vec3(random.nextDouble(-4000, 4000), random.nextDouble(64, 900), random.nextDouble(-4000, 4000));
            f.clear();
            for (int b = 0; b < 2; b++) f.rows += of(15, 500, n * DAY, b == 0 ? CLEAR : RAIN).write(random.nextDouble(1, 9), eye, b, f.table, 1 + f.rows);
            org.joml.Matrix4f forth = new org.joml.Matrix4f().perspective(1.2f, 16 / 9f, .05f, 1e5f)
                    .lookAlong((float) (-eye.x + random.nextDouble(-2000, 2000)), (float) (300 - eye.y), (float) (-eye.z + random.nextDouble(-2000, 2000)), 0, 1, 0);
            float[] area = RingPass.bounds(f, forth);
            if (area[2] - area[0] < 1.9 || area[3] - area[1] < 1.9) cut++;
            for (int row = 1; row <= f.rows; row++) for (int k = 0; k < 400; k++) {
                int at = row * CondensationRings.TEXELS * 4;
                boolean dome = f.table[at + 3] > 1.5;
                double turn = random.nextDouble(2 * Math.PI), up = dome ? random.nextDouble(-1, 1) : 0, r = f.table[at + 13] * (dome ? Math.sqrt(1 - up * up) : random.nextDouble());
                double y = dome ? up * f.table[at + 13] : random.nextDouble(-1, 1) * (2.4 * f.table[at + 4] + f.table[at + 5]);
                org.joml.Vector4f p = forth.transform(new org.joml.Vector4f((float) (f.table[at] + r * Math.cos(turn)), (float) (f.table[at + 1] + y), (float) (f.table[at + 2] + r * Math.sin(turn)), 1));
                if (p.w <= 0 || Math.abs(p.x) > p.w || Math.abs(p.y) > p.w) continue;
                inside++;
                assertTrue(p.x / p.w >= area[0] - 1e-3 && p.x / p.w <= area[2] + 1e-3 && p.y / p.w >= area[1] - 1e-3 && p.y / p.w <= area[3] + 1e-3, "mist outside the rectangle, view " + n + ", row " + row);
            }
        }
        assertTrue(inside > 1000 && cut > 5, "points seen " + inside + ", views with a smaller rectangle " + cut);
    }

    /** Whole at its thickest, nothing where there is nothing, never less than by the law and never folded: only the way between is shorter. */
    @Test
    void theOuterRimIsCrisp() {
        double was = -1;
        for (double tau = 0; tau <= .1; tau += .001) {
            double c = CondensationRings.crisp(tau, .1);
            assertTrue(c >= tau - 1e-12 && c <= .1 + 1e-12 && c > was, tau + ": " + c);
            was = c;
        }
        assertEquals(0, CondensationRings.crisp(0, .1)); assertEquals(0, CondensationRings.crisp(0, 0)); assertEquals(.1, CondensationRings.crisp(.1, .1), 1e-12);
    }

    /** The rim goes out with the wave and never jumps from node to node. */
    @Test
    void theRimGoesWithTheWave() {
        for (CondensationRings.Mist m : of(15, 500, 0, CLEAR).mists) {
            double was = 0;
            for (double t = 1.5; t < 9; t += .01) {
                double rim = m.rim(t);
                // where the wave first meets a sheet over the burst it runs out along it at any speed
                assertTrue(rim >= was && (was < Math.max(100, Math.abs(m.height - 500)) || rim - was < 20), "from " + was + " to " + rim + " m at " + t);
                was = rim;
            }
        }
    }

    /** Light on a bright sky never comes to white and never goes down as more is added; a night's and a thin veil's stay as they are. */
    @Test
    void noHoopOfWhite() throws IOException {
        GlslFunction held = GlslFunction.parse(Files.readString(Path.of("src/main/resources/assets/incoming/shaders/include/rings.glsl")).replace("RINGS_KNEE", "0.62").replace("RINGS_WHITEST", "0.88"), "ringHeld");
        for (double behind = 0; behind <= .8; behind += .05) {
            double was = 0;
            for (double added = .01; added < 5; added *= 1.15) {
                double more = held.call(Map.of("behind", behind, "added", added));
                assertTrue(more >= was && more <= added + 1e-9 && behind + more <= .88 + 1e-9, behind + " and " + added + ": " + more);
                if (behind + added < .62) assertEquals(added, more, 1e-9);
                was = more;
            }
        }
    }

    /** The ball is seen through the mist while it glows; a dark red cap has it before it as any smoke. */
    @Test
    void theBallShinesThrough() throws IOException {
        GlslFunction glows = GlslFunction.parse(Files.readString(Path.of("src/main/resources/assets/incoming/shaders/include/rings.glsl")), "ringGlows");
        for (double t = 2; t < 12; t += .25) for (int hob = 0; hob <= 500; hob += 500) {
            double fire = NukeRings.shown(NukeBall.fire(ua.zentix.incoming.nuclear.model.MushroomModel.shape(t, 15, hob, hob == 0), 15, hob == 0)), share = glows.call(Map.of("fire", fire));
            assertTrue(t > 4 || share == 1, "a gold ball at " + t + " s: " + share); assertTrue(t < 6 || share < .1, "a dark cap at " + t + " s: " + share);
        }
    }

    /** Its last tenth fades all round at once, and not a moment of its growth and its best seconds is dimmed. */
    @Test
    void noLoneSpotsAtTheEnd() {
        int rings = 0;
        for (int day = 0; day < 6; day++) for (CondensationRings.Mist m : of(15, 500, day * DAY, CLEAR).mists) {
            if (m.layer == null) continue;
            rings++;
            double most = 0, was = 1;
            for (double t = .1; t < m.until; t += .01) {
                double h = m.holds(t), left = m.leaves(t); most = Math.max(most, h);
                if (h > .15 * most || h >= most) assertTrue(left > .99, "whole with " + h / most + " of its mist, at " + t + ": " + left);
                if (most > 0 && h < .02 * most) assertTrue(left < .01, "gone with " + h / most + " at " + t + ": " + left);
                assertTrue(was - left < .2, "no step at " + t + " s: " + was + " to " + left); was = left;
            }
        }
        assertTrue(rings > 6);
    }

    private static double read(float[] noise, double u, double v) {
        double x = u * RingPass.NOISE - .5, y = v * RingPass.NOISE - .5;
        int i = (int) Math.floor(x), j = (int) Math.floor(y), n = RingPass.NOISE;
        double a = x - i, b = y - j;
        return (1 - b) * ((1 - a) * noise[Math.floorMod(j, n) * n + Math.floorMod(i, n)] + a * noise[Math.floorMod(j, n) * n + Math.floorMod(i + 1, n)])
                + b * ((1 - a) * noise[Math.floorMod(j + 1, n) * n + Math.floorMod(i, n)] + a * noise[Math.floorMod(j + 1, n) * n + Math.floorMod(i + 1, n)]);
    }

    /** It melts with its drying and never by a step: no cut edge inside, nothing left of what has dried. */
    @Test
    void noCutEdgeInside() throws IOException {
        GlslFunction melt = GlslFunction.parse(Files.readString(Path.of("src/main/resources/assets/incoming/shaders/include/rings.glsl")), "ringMelt");
        for (double patchy = 0; patchy <= 1; patchy += .25) {
            double last = 1;
            for (int i = 0; i <= 50; i++) {
                double left = melt.call(Map.of("patchy", patchy, "dried", i / 50.0, "uneven", 1.0));
                assertTrue(left <= last + 1e-9 && last - left < .12 || i == 50, "from " + last + " to " + left);
                last = left;
            }
            assertEquals(0, last, 1e-6);
        }
        CondensationRings r = of(15, 500, 3 * DAY, CLEAR);
        for (CondensationRings.Mist m : r.mists) for (int i = 0; i < CondensationRings.NODES; i++) for (double t = 0; t < 12; t += .02)
            assertTrue(Math.abs(m.dried(i, t + .02) - m.dried(i, t)) < .08, "no step in the drying: node " + i + " at " + t);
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
