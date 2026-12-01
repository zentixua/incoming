package ua.zentix.incoming.client.far;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.layer.FxAtlas;
import ua.zentix.incoming.client.fx.layer.FxQuads;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;
import ua.zentix.incoming.client.fx.smoke.WaterBlast;
import ua.zentix.incoming.client.nuclear.GlslFunction;
import ua.zentix.incoming.util.Stability;

/**
 * Geometry rules of the flipbook's strips and cards (strike-smoke review of the flipbook technique): strips of a tube meet at one
 * joint (no tick marks, no comb), a strip seen along its axis fades before it turns edge-on, a soft card's opacity is zero at
 * its edge and its lying card fades before it is seen grazing, and nothing a card or strip shows steps on one frame (the baked
 * frames' sizes blend with the frames; a water strike's column and mist move without a spike, the rig's close-water pops).
 * The baked frames' measured boxes and bands are loaded from the mod's own data, as the game loads them.
 */
class FlipbookGeometryTest {
    private static Object stripWidth, stripSolid, plumeBox, plumeSolid;

    @BeforeAll
    static void bakedFrameData() throws Exception {
        JsonObject strip = json("strip6.json"), plume = json("plume6.json");
        stripWidth = swap("stripWidth", floats(strip.getAsJsonArray("width")));
        stripSolid = swap("stripSolid", floats(strip.getAsJsonArray("solid")));
        float[][] box = new float[FxAtlas.PUFF6_FRAMES][];
        for (int i = 0; i < box.length; i++) box[i] = floats(plume.getAsJsonArray("box").get(i).getAsJsonArray());
        plumeBox = swap("plumeBox", box);
        plumeSolid = swap("plumeSolid", floats(plume.getAsJsonArray("solid")));
    }

    @AfterAll
    static void restore() throws Exception {
        swap("stripWidth", stripWidth);
        swap("stripSolid", stripSolid);
        swap("plumeBox", plumeBox);
        swap("plumeSolid", plumeSolid);
    }

    private static JsonObject json(String name) throws IOException {
        try (var in = FlipbookGeometryTest.class.getResourceAsStream("/assets/incoming/textures/fx/particle/" + name)) {
            assertNotNull(in, name);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static float[] floats(JsonArray a) {
        float[] f = new float[a.size()];
        for (int i = 0; i < f.length; i++) f[i] = a.get(i).getAsFloat();
        return f;
    }

    private static Object swap(String name, Object value) throws Exception {
        Field f = FxAtlas.class.getDeclaredField(name);
        f.setAccessible(true);
        Object was = f.get(null);
        f.set(null, value);
        return was;
    }

    /** Strips and cards drawn by {@link FlipbookTubes#flush}. */
    static class Drawn implements SmokePuffs.Out {
        final List<double[]> strips = new ArrayList<>();
        final List<double[]> cards = new ArrayList<>();

        @Override
        public void puff6(double dx, double dy, double dz, double halfA, double halfB, FxAtlas.Sprite sprite, float mix, float shade, float r, float g,
                          float b, float a) {}

        @Override
        public void puff6Flat(double dx, double dy, double dz, double halfA, double halfB, double soft, double angle, FxAtlas.Sprite sprite, float mix,
                              float shade, float r, float g, float b, float a) {}

        @Override
        public void veil(SmokePuffs.Veil veil, int light) {}

        @Override
        public boolean ribbon(double ax, double ay, double az, double halfA, float alphaA, int lightA, double bx, double by, double bz, double halfB,
                              float alphaB, int lightB, float r, float g, float b, float[] joint) {
            return false;
        }

        @Override
        public void strip(double ax, double ay, double az, double halfA, double bx, double by, double bz, double halfB, float va, float vb,
                          FxAtlas.Sprite sprite, float mix, float shade, float r, float g, float b, float alphaA, float alphaB, float sun, float blur,
                          double soft, int kind, float band, double[] across) {
            strips.add(new double[]{ax, ay, az, halfA, bx, by, bz, halfB, va, vb, alphaA, alphaB, mix, sprite.v0(), kind, band, across[0], across[1],
                    across[2], across[3], across[4], across[5], across.length > 7 ? across[6] : Double.NaN, across.length > 7 ? across[7] : Double.NaN});
        }

        @Override
        public void card(double dx, double dy, double dz, double halfA, double halfB, double soft, FxAtlas.Sprite sprite, float mix, float shade,
                         float r, float g, float b, float a, float sun, float blur) {
            cards.add(new double[]{dx, dy, dz, halfA, halfB, a, 0, 0, 1, FxQuads.ENV_NONE});
        }

        @Override
        public void softCard(double dx, double dy, double dz, double halfA, double halfB, double soft, boolean lying, double angle,
                             FxAtlas.Sprite sprite, float v0, float v1, int kind, float mix, float shade, float r, float g, float b, float a, float sun,
                             float blur) {
            cards.add(new double[]{dx, dy, dz, halfA, halfB, a, lying ? 1 : 0, v0, v1, kind});
        }
    }

    private static FarView view() {
        return SmokeFillTest.view(new Vec3(0, 100, 0), new Vector3f(0, 0, 1));
    }

    /** Corner {@code side} (−1 or 1) of strip q at its end a ({@code atB} false) or b. */
    private static double[] corner(double[] q, boolean atB, int side) {
        int p = atB ? 4 : 0, n = atB ? 19 : 16;
        double half = q[atB ? 7 : 3];
        return new double[]{q[p] + side * q[n] * half, q[p + 1] + side * q[n + 1] * half, q[p + 2] + side * q[n + 2] * half};
    }

    @Test
    void stripsOfATubeMeetAtOneJoint() {
        FarView view = view();
        for (boolean flowing : new boolean[]{false, true}) {
            Drawn out = new Drawn();
            FlipbookTubes.begin(view, 12.34);
            FlipbookTubes.flowing = flowing;
            // a debris trail bending sharply near the eye, its pieces shorter than wide (the crater-foot comb), then a plume
            FarFlightView.Tube[] t = {
                    new FarFlightView.Tube().set(0, -20, 30, 2, 3, 3, 1.5, 0.6f, 0),
                    new FarFlightView.Tube().set(1.5, -18.5, 30.5, 2, 3, 3, 1.5, 0.6f, 0),
                    new FarFlightView.Tube().set(2, -16, 32.5, 2.2, 3, 3.2, 1.6, 0.55f, 0),
                    new FarFlightView.Tube().set(4, -15.5, 35, 2.4, 3, 3.4, 1.7, 0.5f, 0),
                    new FarFlightView.Tube().set(9, 12, 85, 4.5, 2.5, 5, 2.5, 0.35f, 0)};
            for (int i = 0; i + 1 < t.length; i++) assertTrue(FlipbookTubes.piece(view, out, t[i], t[i + 1], 0.3f, 0.3f, 0.3f, 1, 7));
            FlipbookTubes.flowing = false;
            FlipbookTubes.flush();
            int joints = 0;
            for (double[] end : out.strips) {
                for (double[] start : out.strips) {
                    if (end == start || Math.abs(end[4] - start[0]) + Math.abs(end[5] - start[1]) + Math.abs(end[6] - start[2]) > 1e-9) continue;
                    joints++;
                    for (int side : new int[]{-1, 1}) {
                        double[] e = corner(end, true, side), s = corner(start, false, side);
                        for (int k = 0; k < 3; k++) assertEquals(e[k], s[k], 1e-9, "joint corner " + side + " (flowing " + flowing + ")");
                    }
                    assertEquals(end[11], start[10], 1e-6, "opacity at the joint");
                    double ve = end[9] % 1, vs = start[8] % 1;
                    assertTrue(Math.abs(ve - vs) < 1e-6 || Math.abs(Math.abs(ve - vs) - 1) < 1e-6, "v " + end[9] + " / " + start[8]);
                }
            }
            assertTrue(joints >= t.length - 2, "joints " + joints);
        }
    }

    @Test
    void stripAcrossIsPerpendicularToItsAxisAndRay() {
        FarView view = view();
        Drawn out = new Drawn();
        FlipbookTubes.begin(view, 3);
        assertTrue(FlipbookTubes.piece(view, out, new FarFlightView.Tube().set(-10, -5, 40, 2, 3, 3, 1.5, 0.6f, 0),
                new FarFlightView.Tube().set(10, 5, 45, 2, 3, 3, 1.5, 0.6f, 0), 0.3f, 0.3f, 0.3f, 1, 8));
        FlipbookTubes.flush();
        for (double[] q : out.strips) {
            double tx = q[4] - q[0], ty = q[5] - q[1], tz = q[6] - q[2];
            for (int end = 0; end < 2; end++) {
                int p = 4 * end, n = 16 + 3 * end;
                assertEquals(0, q[n] * tx + q[n + 1] * ty + q[n + 2] * tz, 1e-9 * Math.sqrt(tx * tx + ty * ty + tz * tz), "across ⟂ axis");
                assertEquals(0, q[n] * q[p] + q[n + 1] * q[p + 1] + q[n + 2] * q[p + 2], 1e-9 * 50, "across ⟂ ray: the strip faces the eye");
                assertEquals(1, Math.sqrt(q[n] * q[n] + q[n + 1] * q[n + 1] + q[n + 2] * q[n + 2]), 1e-9);
            }
        }
    }

    @Test
    void stripFadesBeforeItTurnsEdgeOn() {
        assertEquals(0, FlipbookTubes.sideOn(0), 0);
        assertEquals(0, FlipbookTubes.sideOn(FlipbookTubes.EDGE_FROM), 0);
        assertEquals(1, FlipbookTubes.sideOn(FlipbookTubes.EDGE_FULL), 0);
        double last = 0;
        for (double s = 0; s <= 1; s += 0.001) {
            double w = FlipbookTubes.sideOn(s);
            assertTrue(w >= last && w - last < 0.02, "sine " + s);
            last = w;
        }
        // a trail seen along its axis: nothing of it shows; from aside, all of it
        FarView view = view();
        for (double aside : new double[]{0, 0.5, 20}) {
            Drawn out = new Drawn();
            FlipbookTubes.begin(view, 5);
            FlipbookTubes.piece(view, out, new FarFlightView.Tube().set(aside, 0, 40, 2, 3, 3, 1.5, 0.6f, 0),
                    new FarFlightView.Tube().set(aside, 0, 60, 2, 3, 3, 1.5, 0.6f, 0), 0.3f, 0.3f, 0.3f, 1, 9);
            FlipbookTubes.flush();
            double shown = 0;
            for (double[] q : out.strips) shown = Math.max(shown, Math.max(q[10], q[11]));
            if (aside == 0) assertEquals(0, shown, 1e-6, "end-on");
            if (aside == 20) assertTrue(shown > 0.5, "from the side: " + shown);
        }
    }

    @Test
    void cloudTubeKeepsItsFrameWhateverItsPlaceAmongTheFramesSources() {
        FarView view = view();
        double[] seen = new double[4];
        for (int run = 0; run < 2; run++) {
            Drawn out = new Drawn();
            FlipbookTubes.begin(view, 77.7);
            FlipbookTubes.sourced = true;
            FlipbookTubes.source = 4242;
            // the caller's tube number is the source's place among this frame's sources: another cloud coming or going shifts it
            FlipbookTubes.piece(view, out, new FarFlightView.Tube().set(0, -5, 40, 2, 3, 3, 1.5, 0.6f, 0),
                    new FarFlightView.Tube().set(3, 5, 41, 2, 3, 3, 1.5, 0.6f, 0), 0.3f, 0.3f, 0.3f, 1, 100 + run);
            FlipbookTubes.sourced = false;
            FlipbookTubes.flush();
            seen[2 * run] = out.strips.get(0)[13];
            seen[2 * run + 1] = out.strips.get(0)[12];
        }
        assertEquals(seen[0], seen[2], 0, "frame");
        assertEquals(seen[1], seen[3], 0, "mix");
    }

    @Test
    void bakedFrameSizesBlendWithTheFrames() {
        // a tube's band and a plume card's matter box follow the frame shown: f0 at mix 1 is f0 + 1 at mix 0, no step
        for (int f = 0; f + 2 < FxAtlas.PUFF6_FRAMES; f++) {
            assertEquals(FlipbookTubes.stripWidth(f, 1), FlipbookTubes.stripWidth(f + 1, 0), 1e-6);
            assertEquals(FlipbookTubes.stripSolid(f, 1), FlipbookTubes.stripSolid(f + 1, 0), 1e-6);
            float[] a = FlipbookClouds.box(f, 1).clone(), b = FlipbookClouds.box(f + 1, 0).clone();
            for (int k = 0; k < 4; k++) assertEquals(a[k], b[k], 1e-6f);
            assertEquals(FlipbookClouds.solid(f, 1), FlipbookClouds.solid(f + 1, 0), 1e-6);
        }
        // the data differ by frame (else this test holds nothing)
        assertTrue(Math.abs(FxAtlas.plumeBox(3)[2] - FxAtlas.plumeBox(4)[2]) > 0.05);
        // a fire plume over a whole sequence at 60 frames/s: its strip's half-width never steps
        FarView view = view();
        double last = Double.NaN, worst = 0;
        for (double t = 0; t < 2 * FxAtlas.PUFF6_FRAMES * FlipbookTubes.FRAME_SECONDS; t += 1 / 60.0) {
            Drawn out = new Drawn();
            FlipbookTubes.begin(view, t);
            FlipbookTubes.piece(view, out, new FarFlightView.Tube().set(0, -5, 40, 2, 3, 3, 1.5, 0.6f, 0),
                    new FarFlightView.Tube().set(3, 5, 41, 2, 3, 3, 1.5, 0.6f, 0), 0.3f, 0.3f, 0.3f, 1, 12);
            FlipbookTubes.flush();
            double half = out.strips.get(0)[3];
            if (!Double.isNaN(last)) worst = Math.max(worst, Math.abs(half / last - 1));
            last = half;
        }
        assertTrue(worst < 0.002, "strip half-width step " + worst);
    }

    /**
     * A tube's free ends round off (rig 6ca5e7a56, street 176 s: debris trails ended in the square end of a plank): the envelope's
     * t is 0 at every free end and {@link FlipbookTubes#END_FAR} or the distance in visible half-widths elsewhere, the joint
     * itself never faded; a one-piece tube is two halves, each rounding off at its own end.
     */
    @Test
    void freeTubeEndsRoundOff() {
        FarView view = view();
        Drawn out = new Drawn();
        FlipbookTubes.begin(view, 5);
        FarFlightView.Tube a = new FarFlightView.Tube().set(0, -5, 40, 2, 3, 3, 1.5, 0.6f, 0), b = new FarFlightView.Tube().set(3, 5, 41, 2, 3, 3, 1.5, 0.6f, 0),
                c = new FarFlightView.Tube().set(6, 15, 42, 2, 3, 3, 1.5, 0.6f, 0);
        FlipbookTubes.piece(view, out, a, b, 0.3f, 0.3f, 0.3f, 1, 12);
        FlipbookTubes.piece(view, out, b, c, 0.3f, 0.3f, 0.3f, 1, 12);
        FlipbookTubes.piece(view, out, new FarFlightView.Tube().set(-20, 0, 50, 1, 1, 1, 1, 0.5f, 0),
                new FarFlightView.Tube().set(-20, 4, 50, 1, 1, 1, 1, 0.5f, 0), 0.3f, 0.3f, 0.3f, 1, 13);
        FlipbookTubes.flush();
        assertEquals(4, out.strips.size());
        double[] first = out.strips.get(0), second = out.strips.get(1);
        assertEquals(0, first[22], 1e-9, "a tube's start");
        assertEquals(0, second[23], 1e-9, "a tube's end");
        assertTrue(first[23] >= 1 && second[22] >= 1, "the joint is whole: " + first[23] + ", " + second[22]);
        double[] h0 = out.strips.get(2), h1 = out.strips.get(3);
        assertEquals(0, h0[22], 1e-9);
        assertEquals(0, h1[23], 1e-9);
        assertEquals(h0[23], h1[22], 1e-9, "the halves meet at one t");
        assertTrue(h0[23] > 0.5, "a one-piece tube keeps its middle: " + h0[23]);
        for (int k = 0; k < 3; k++) assertEquals(h0[4 + k], h1[k], 1e-12, "the halves meet at one point");
    }

    @Test
    void softCardsHaveNoEdge() throws IOException {
        GlslFunction env;
        try (var in = getClass().getResourceAsStream("/assets/incoming/shaders/core/fx.fsh")) {
            assertNotNull(in);
            env = GlslFunction.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8).replaceAll("//[^\n]*", ""), "cardEnvelope");
        }
        // every kind: nothing at the quad's edge, its opacity falling smoothly to it
        for (int kind = FxQuads.ENV_STRIP; kind <= FxQuads.ENV_PLUME; kind++) {
            for (double along = -1; along <= 1.0001; along += 0.05) {
                // across: s at the edge (a strip's band edge, a card's side)
                assertEquals(0, call(env, 1, along, kind, 1), 1e-9, "kind " + kind + " side edge at " + along);
                assertEquals(0, call(env, -1, along, kind, 1), 1e-9, "kind " + kind + " side edge at " + along);
                if (kind == FxQuads.ENV_STRIP) {
                    // along: a strip's free end (t 0) at any opacity
                    assertEquals(0, call(env, along, 0, kind, 1, 0.95), 1e-9, "strip end at " + along);
                } else if (kind == FxQuads.ENV_PLUME) {
                    // a plume card: its foot
                    assertEquals(0, call(env, along, -1, kind, 1), 1e-9, "plume foot at " + along);
                } else {
                    // along: the top (a column's, a layer's) and, for a disc, its whole rim
                    assertEquals(0, call(env, along, 1, kind, 1), 1e-9, "kind " + kind + " top edge at " + along);
                }
                double last = Double.NaN;
                for (double s = 0; s <= 1.0001; s += 0.01) {
                    double v = call(env, s, kind == FxQuads.ENV_LAYER ? -1 : kind == FxQuads.ENV_STRIP ? 2.5 : 0, kind, 1);
                    if (!Double.isNaN(last)) assertTrue(v <= last + 1e-12 && last - v < 0.1, "kind " + kind + " step at s " + s + ": " + last + " → " + v);
                    last = v;
                }
            }
        }
        // a strip is its tube's path length across (rig 6ca5e7a56, street 176 s: thin debris trails drew as translucent planks
        // with straight sides, the baked section's opaque core times one opacity): full at its axis, a dense tube nearly
        // flat-topped, a thin one soft from its axis out, every one falling smoothly to nothing well inside its visible edge
        for (double a : new double[] {0.05, 0.2, 0.5, 0.9, 0.999}) {
            assertEquals(1, call(env, 0, 2.5, FxQuads.ENV_STRIP, 1, a), 1e-9, "axis at " + a);
            assertTrue(call(env, 0.9, 2.5, FxQuads.ENV_STRIP, 1, a) < (a < 0.1 ? 0.3 : 0.12), "near the edge at " + a);
            double last = 1;
            for (double s = 0; s <= 1.0001; s += 0.01) {
                double v = call(env, s, 2.5, FxQuads.ENV_STRIP, 1, a);
                assertTrue(v <= last + 1e-12 && last - v < 0.06, "strip at opacity " + a + " steps at s " + s);
                last = v;
            }
        }
        assertTrue(call(env, 0.5, 2.5, FxQuads.ENV_STRIP, 1, 0.2) < 0.75, "a thin trail is soft, not a flat band");
        assertTrue(call(env, 0.5, 2.5, FxQuads.ENV_STRIP, 1, 0.999) > 0.6, "a dense tube keeps its body");
        // its free end rounds off over one visible half-width, smoothly
        double end = 0;
        for (double t = 0; t <= 2.5001; t += 0.02) {
            double v = call(env, 0, t, FxQuads.ENV_STRIP, 1, 0.6);
            assertTrue(v >= end - 1e-12 && v - end < 0.06, "strip end at t " + t);
            end = v;
        }
        assertEquals(1, end, 1e-9);
        // a plume card keeps its middle; a layer is densest at the ground in its middle
        assertEquals(1, call(env, 0, 0, FxQuads.ENV_PLUME, 1), 1e-9);
        assertEquals(1, call(env, 0, -1, FxQuads.ENV_LAYER, 1), 1e-9);
        assertEquals(1, call(env, 0, 0, FxQuads.ENV_DISC, 1), 1e-9);
        // a lying card fades before the eye sees it grazing, smoothly
        assertEquals(0, call(env, 0, 0, FxQuads.ENV_DISC, 0.02), 1e-9);
        double last = 0;
        for (double g = 0; g <= 0.2; g += 0.002) {
            double v = call(env, 0, 0, FxQuads.ENV_DISC, g);
            assertTrue(v >= last && v - last < 0.06, "graze " + g);
            last = v;
        }
        assertEquals(1, last, 1e-9);
        assertEquals(0, call(env, 0, 0, FxQuads.ENV_NONE, 0) - 1, 1e-12, "a plain card is untouched");
    }

    private static double call(GlslFunction f, double s, double t, int kind, double graze) {
        return call(f, s, t, kind, graze, 0.6);
    }

    private static double call(GlslFunction f, double s, double t, int kind, double graze, double a) {
        return f.call(Map.of("s", s, "t", t, "kind", (double) kind, "graze", graze, "a", a));
    }

    /** A water strike's spray and mist alone, as {@code FarBlasts} emits them. */
    record Water(WaterBlast water, long seed) implements SmokeGrid.Source {
        @Override
        public boolean emit(double seconds, SmokeGrid.Sink out) {
            out.slot(FarBlasts.SLOT_WATER);
            return water.blobs(seconds, out, 0, 0, 0);
        }
    }

    /**
     * The rig's close-water take: a water strike seen from a boat's distance over its whole life at 60 frames/s. Each number the
     * column strip and the mist card show (place, size, opacity) moves without a spike: no frame's step is many times both its
     * neighbours' (a card swap, a frame-select jump, an extreme clump crossing its threshold).
     */
    @Test
    void waterColumnAndMistMoveWithoutPops() {
        CloudModel.Air air = new CloudModel.Air(Stability.STANDARD_N, 4, 1, 0.15, 3, 0.5);
        WaterBlast blast = new WaterBlast(50, 0, 30, air);
        Water source = new Water(blast, 31337);
        FarView view = SmokeFillTest.view(new Vec3(-60, 8, -20), new Vector3f(60, 10, 20));
        FlipbookClouds.Sink sink = new FlipbookClouds.Sink();
        double life = Math.min(blast.mistLife(), 60), dt = 1 / 60.0;
        int frames = (int) (life / dt);
        // per frame: column bottom, top, half-width, opacity; mist side card centre height, half-sizes, opacity
        double[][] seen = new double[frames][8];
        boolean[] lying = new boolean[frames];
        int columns = 0, mists = 0;
        for (int i = 0; i < frames; i++) {
            double t = 0.05 + i * dt;
            java.util.Arrays.fill(seen[i], Double.NaN);
            Drawn out = new Drawn();
            FlipbookTubes.begin(view, 1000 + t);
            sink.begin(view, out, source, 1000 + t, 0, 0, t);
            source.emit(t, sink);
            sink.finish();
            FlipbookTubes.flush();
            for (double[] q : out.strips) {
                seen[i][0] = q[1];
                seen[i][1] = q[5];
                seen[i][2] = q[3];
                seen[i][3] = q[10];
                columns++;
            }
            // the mist's side card and, seen from above, its lying card crossfade (FlipbookClouds.layer): the side card's place and
            // size are followed, the opacity is the pair's together
            double clear = 1;
            for (double[] c : out.cards) {
                clear *= 1 - c[5];
                if (c[6] != 0) {
                    lying[i] = true;
                    continue;
                }
                seen[i][4] = c[1];
                seen[i][5] = c[3];
                seen[i][6] = c[4];
                mists++;
            }
            if (!out.cards.isEmpty()) seen[i][7] = 1 - clear;
        }
        assertTrue(columns > 30 && mists > 30, "columns " + columns + ", mists " + mists);
        String[] names = {"column foot", "column top", "column half-width", "column opacity", "mist height", "mist half-width", "mist half-height",
                "mist opacity"};
        for (int k = 0; k < 8; k++) {
            double scale = 0;
            for (double[] f : seen) if (!Double.isNaN(f[k])) scale = Math.max(scale, Math.abs(f[k]));
            for (int i = 1; i < frames; i++) {
                // a quad comes and goes only while faint
                int opacity = k < 4 ? 3 : 7;
                // the side card may hand the mist to its lying card while that holds it (the pair's opacity is checked whole)
                boolean handed = k >= 4 && k < 7 && lying[i] && lying[i - 1];
                if (!handed && Double.isNaN(seen[i][k]) != Double.isNaN(seen[i - 1][k])) {
                    double shown = Double.isNaN(seen[i][k]) ? seen[i - 1][opacity] : seen[i][opacity];
                    assertTrue(shown < 0.03, String.format(Locale.ROOT, "%s %s at %.2f s at opacity %.3f", names[k],
                            Double.isNaN(seen[i][k]) ? "vanishes" : "appears", 0.05 + i * dt, shown));
                }
            }
            for (int i = 2; i + 2 < frames; i++) {
                boolean all = true;
                for (int j = i - 2; j <= i + 2; j++) all &= !Double.isNaN(seen[j][k]);
                if (!all) continue;
                double step = Math.abs(seen[i][k] - seen[i - 1][k]);
                double around = Math.max(Math.max(Math.abs(seen[i - 1][k] - seen[i - 2][k]), Math.abs(seen[i + 1][k] - seen[i][k])),
                        Math.abs(seen[i + 2][k] - seen[i + 1][k]));
                // a pop: a step well over a hundredth of the number's range and four times its neighbours'
                assertTrue(step < 0.01 * scale || step < 4 * around, String.format(Locale.ROOT, "%s pops at %.2f s: %.4f after %.4f (range %.2f)",
                        names[k], 0.05 + i * dt, step, around, scale));
            }
        }
    }
}
