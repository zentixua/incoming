package ua.zentix.matter;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL43C;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.List;

/**
 * How the engine's matter is seen (docs/design/matter/picture.md): detail below the cell carried by the gas, light in a volume
 * two cells apart, one march at half resolution, its past, the shadow on the world. Never changes the solution.
 * Order: {@link #shine} after the frame's steps, then for each view {@link #draw}. State it binds is the caller's to restore.
 */
public final class MatterPicture {
    /** Nodes of a brick's side in the light volumes, with the apron. */
    static final int NODES = 10; private static final int NOISE = 128, SHADOW = 384, NEAR = 3, FRONT_SLICES = 37, FRONT_STEP = 8;
    /** How far from the dust of a great burst its haze lies on things, m ({@code composite.csh}). */
    private static final float HAZY = 100;
    /** Seconds in which broken matter in cells of a metre smooths once it is calm; in wider ones by the law of eddies longer (coords.csh). */
    public float calm = 14;
    /** Strength of the detail below the cell, 0..1. */
    public float detail = 1;
    /** Share of the world's daylight that comes from the sun and is lost in full shadow. */
    public float sunShare = SUN_SHARE;
    static final float SUN_SHARE = .62f;
    /** Frames a still picture is averaged over; 1 keeps no past. */
    public int keep = 24;
    /** Pixels of the half-resolution picture that share a ray a frame, the past fills the rest: 1, 2 or 4. */
    public int sparse = 4;
    /** Until matter that no longer moves counts as standing, s: longer than a late step takes. */
    private static final double STAND = .4;

    /** A light among the matter: a flash, a flame, a lamp. Brightness as the sun's in {@link View}; {@code kept}: the share of it that never leaves the smoke round it; {@code core}: how far it is
     * a core that a cap has rolled round, 0 to 1, and how far that has gone out to the eye, 1 to 2 ({@link Matter.Glow}). */
    public record Ball(float x, float y, float z, float radius, float r, float g, float b, float kept, float core) {
        public Ball(float x, float y, float z, float radius, float r, float g, float b) { this(x, y, z, radius, r, g, b, 0, 0); }

        /** What of its light comes so many radii away. */
        double leaves(double radii) { double u = Math.clamp((radii - NEAR_BALL) / (FAR_BALL - NEAR_BALL), 0, 1); return 1 - kept * u * u * (3 - 2 * u); }

        /** Radii round a light within which its own smoke lies, and from which on only the light is seen that leaves it: light.csh. */
        private static final double NEAR_BALL = 1.5, FAR_BALL = 3;
    }

    /**
     * One view's camera and light, places in engine space.
     *
     * @param rays   from the frame's -1..1 square to a direction from the eye
     * @param before from a place relative to this eye to last frame's -1..1 square; null where there was none
     * @param pixel  angle of a pixel of the half-resolution picture, rad
     * @param air    haze, clean air and weather, 1/m, and 1/height of the haze
     * @param round  what {@code airLight} is more or less by the {@link #way}, or null ({@link Surroundings.Sky})
     * @param outside share of the open sky's light at the eye, 0 in a shut room
     * @param seconds the matter moved on since the view's last frame: none in a frozen world, whatever the frame took
     * @param fog    the world's fog where it is thick (water, lava, Nether, blindness): start and end, m, 1 for an upright drum; end 0: none
     */
    public record View(float eyeX, float eyeY, float eyeZ, float[] rays, float[] before, float pixel, float[] sunLight, float[] skyLight, float[] dust, float[] air, float[] airLight, @org.jetbrains.annotations.Nullable float[] round, float outside, float[] fog,
                       float seconds, int frame) {}

    /** Textures and the past of one view: the frame, each camera feed. */
    public static final class Screen {
        public final int width, height;
        private final int halfW, halfH;
        /** Size of the picture now, of {@link #halfW} by {@link #halfH} at most ({@link #rays}), and that of each past. */
        int w, h; private final int[][] sized = new int[2][];
        private final int front, wide, folds;      // the last two: wide.csh
        /** This frame's rays, half its size: light and the share of the scene seen; how far off the matter is seen, m, and the scene. */
        final int now, aux;
        private final int[] past = new int[2], pastAux = new int[2];
        private int turn;
        private boolean fresh = true;
        private float veils;        // how far the eye is over thin dust ({@link Waves#over}), going over in some seconds: a front that takes another's place, or the last one gone, would tear its veil at once
        private float hard = 1;      // how it takes the light of a great cloud ({@link #hard}), going over from one cloud to the next in about a second
        private long went = System.nanoTime() - (long) (STAND * 1e9);      // when the matter last moved on
        /** What of the matter stands before the frame's flames ({@code OF} in march.csh). */
        private final int parted;
        /** The part of each past, and of the volume in front, that may hold matter: first pixel, one past the last. */
        private final int[][] held = new int[2][]; private int[] heldFront, laid;
        /** The part of the results that is not the untouched frame: first pixel, one past the last. */
        int[] area;
        /** Which tiles may show matter, now and in the frames before, and room to find that out: tile.glsl. */
        final int tiles; final int[] tiled = new int[2];
        /** Results, frame's size: light to add with the share of the frame kept (RGBA16F), share of its daylight kept (R8). */
        public final int picture, shadow;
        /** Light in display values to add to {@link #picture}'s (RGBA16F): panes and clouds among the matter. */
        public final int others;

        public Screen(int width, int height) {
            this.width = width; this.height = height; w = halfW = (width + 1) / 2; h = halfH = (height + 1) / 2;
            now = flat(GL30C.GL_RGBA16F, halfW, halfH); aux = flat(GL30C.GL_RGBA16F, halfW, halfH);
            for (int i = 0; i < 2; i++) { past[i] = flat(GL30C.GL_RGBA16F, halfW, halfH); pastAux[i] = flat(GL30C.GL_RGBA16F, halfW, halfH); }
            wide = flat(GL30C.GL_RGBA16F, (halfW + 1) / 2 * 2, (halfH + 1) / 2 * 2); folds = flat(GL30C.GL_RG16F, (halfW + 1) / 2, (halfH + 1) / 2);
            parted = flat(GL30C.GL_RGBA16F, 3 * halfW, halfH);
            picture = flat(GL30C.GL_RGBA16F, width, height); shadow = flat(GL11C.GL_RGBA8, width, height); others = flat(GL30C.GL_RGBA16F, width, height);
            front = MatterGl.volume(GL30C.GL_RGBA16F, frontW(), frontH(), FRONT_SLICES, true);
            tiling(); tiles = MatterGl.buffer(GL43C.GL_SHADER_STORAGE_BUFFER, 4L * (tiled[0] + tiled[1]), GL15C.GL_DYNAMIC_COPY); unknown();
            for (int i = 0; i < 2; i++) sized[i] = new int[]{w, h}; heldFront = new int[]{0, 0, frontW(), frontH()}; laid = area = new int[]{0, 0, width, height};
        }

        private void tiling() {
            int x = (w + 15) / 16, y = (h + 15) / 16, all = 0; for (int i = 0; i < 8; i++) all += (x + (1 << i) - 1 >> i) * (y + (1 << i) - 1 >> i);
            tiled[0] = x * y; tiled[1] = all;
        }

        /** Nothing is known of the tiles and of what the pasts' textures hold: matter everywhere. */
        private void unknown() {
            GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, tiles); GL43C.glClearBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, GL30C.GL_R32UI, 0, 4L * tiled[0], GL30C.GL_RED_INTEGER, GL11C.GL_UNSIGNED_INT, new int[]{63});
            for (int i = 0; i < 2; i++) held[i] = new int[]{0, 0, w, h};
        }

        /**
         * The picture has so many of its rays from now on, a share of all: as many fewer pixels in the same textures. The past goes on, read by places on the screen ({@code LAST} in resolve.csh), so nothing begins
         * anew; the detail finer than a pixel fades by its own law ({@code detail.glsl}). The volume in front of things keeps its size: others read it.
         */
        void rays(double share) {
            double side = Math.sqrt(share); int x = Math.clamp((int) Math.ceil(halfW * side), 1, halfW), y = Math.clamp((int) Math.ceil(halfH * side), 1, halfH);
            if (x == w && y == h) return;
            w = x; h = y; tiling(); GL42C.glMemoryBarrier(GL42C.GL_BUFFER_UPDATE_BARRIER_BIT); unknown(); GL42C.glMemoryBarrier(GL43C.GL_SHADER_STORAGE_BARRIER_BIT);
        }

        /** What the constructor takes, to be made ahead ({@link MatterGl#stock}): format, width, height, depth. */
        static int[][] textures(int width, int height) {
            int w = (width + 1) / 2, h = (height + 1) / 2, f = GL30C.GL_RGBA16F; int[] half = {f, w, h, 0}, full = {f, width, height, 0};
            return new int[][]{half, half, half, half, half, half, {f, 3 * w, h, 0}, {f, (w + 1) / 2 * 2, (h + 1) / 2 * 2, 0}, {GL30C.GL_RG16F, (w + 1) / 2, (h + 1) / 2, 0}, full, full, {GL11C.GL_RGBA8, width, height, 0}, {f, (w + FRONT_STEP - 1) / FRONT_STEP, (h + FRONT_STEP - 1) / FRONT_STEP, FRONT_SLICES}};
        }

        int frontW() { return (halfW + FRONT_STEP - 1) / FRONT_STEP; }
        int frontH() { return (halfH + FRONT_STEP - 1) / FRONT_STEP; }
        /** 3D texture of {@code front.glsl}: light and transmittance in front of a depth. */
        public int front() { return front; }
        /** The eye jumped: what was seen before says nothing. */
        public void forget() { fresh = true; }
        public void close() { MatterGl.free(now, aux, parted, front, wide, folds, past[0], past[1], pastAux[0], pastAux[1], picture, shadow, others); MatterGl.freeBuffers(tiles); }
    }

    /**
     * The frame the matter is laid on, 0 for a texture there is not.
     *
     * @param distance depth of the world behind each pixel along the view's axis, m (R32F, large in the sky)
     * @param glass    light (display values) and transmittance of the nearest see-through surface ({@code SeeThrough.glass})
     * @param near     texture with that surface's depth in green ({@code scene_depth})
     * @param open     light on the blocks near the eye, or null: every surface is in the open
     * @param world    the frame in display values: {@link Screen#picture} is then the finished frame, else light to add
     * @param among    clouds in the frame that are not the engine's: light in display values and transmittance
     * @param places   where they stand, eight numbers each: composite.csh
     * @param shine    flames in the frame, or null
     */
    public record Behind(int distance, int glass, int near, int world, Open open, int among, float[] places, Matter.Shine shine) {}

    /**
     * Light on the blocks near the eye, a texel a block, wrapped: sky, lamps, and 1 where nothing but leaves is above.
     *
     * @param x,y,z    low corner, the engine's coordinates; {@code wx,wy,wz}: where it lies in the texture
     * @param day      light of the open sky on a surface, lamps' brightest being 1
     */
    public record Open(int texture, float x, float y, float z, float wx, float wy, float wz, float day) {}

    private final MatterEngine e;
    private final MatterGl.Program coords, look, light, wide, resolve, composite, shade, halves, halfNodes, place, raise, tiles;
    /** The march over the frame and the one for what is drawn among the matter: by day, then the same with the colours of a night; the first of both again for a frame with flames in it. */
    private final MatterGl.Program[] marches = new MatterGl.Program[MARCHES + 8];
    /*
     * The picture holds two solutions and shows the time between them: a ray sees one of the two all its way, the later with a share that goes from 0 to 1, so when the next
     * takes over nothing leaps. One alone, carried on with its velocity, knew only that matter moves: that it thins, grows, mixes and is lit otherwise came all at once, 20 times
     * a second. Each volume here has two halves in z, one for each (node.glsl).
     */
    private final int lit, glow, flow, noise, seen, balls, shadowMap;
    /** The matter as light meets it ({@code look.csh}), in the solver's cells. */
    private final int looks;
    final Grains grains;
    /** Checks: the far roll as the cells alone have it. */
    private static final float[] NO_SPRAY = {0};
    private static final boolean ROLLS = !"false".equals(System.getProperty("matter.rolls"));
    /** The tile the detail is read from; the bank of a front has its heaps from it too ({@code bank.glsl}). */
    int noise() { return noise; }
    private static final float[] NO_CEILING = {1e8f, 2e8f};
    /** The phases of both pairs as the solutions left them. */
    private final int[] spots = new int[4];
    /** The same as they are at the time shown, one half ({@code place.csh}), and whether that is still so. */
    private final int[] places = new int[4]; private boolean placed;
    /** The half that has the later solution. */
    private int late;
    /** Engine time of the earlier and the later; NaN: there is none. */
    private double from = Double.NaN, to = Double.NaN;
    /** The time shown. */
    private double shown;
    /** The phases that began again on the way to the later one, a bit each, and since. */
    private int again, begun;
    /** How drawn out each of the four phases began, 32 numbers each ({@link MatterEngine#drawn}): now, and of the earlier solution and the later. */
    private final float[] drawn = new float[128], drawns = new float[256];
    /** Carried by the gas: two phases of the detail's coordinates, how far the gas has left its bulk of late, and the two phases of the pair that is renewed soon. */
    final int[] carried = new int[5];
    /** The same after the step. */
    private final int[] next = new int[5];
    private final float[] sun = {0, 1, 0}, su = new float[3], sv = new float[3], at = new float[4], across = new float[6], upward = new float[6];
    /** All the matter of both solutions, and of each. */
    private final float[] box0 = new float[3], box1 = new float[3]; private final float[][] low = {{1e9f, 1e9f, 1e9f}, {1e9f, 1e9f, 1e9f}}, high = {{-1e9f, -1e9f, -1e9f}, {-1e9f, -1e9f, -1e9f}};
    /** Fires and lamps that light each half. */
    private final int[] lights = new int[2];

    /** Extra {@code #define} lines, for the lab's counters. */
    static String[] defines = {};

    private static final int PROGRAMS = 28;
    /** Marches of matter in small cells; after them those of clouds kilometres high ({@code VAST}) behind the front half: by day, by night, among flames, both; and the same four for a picture no front runs in ({@code CALM}). */
    private static final int MARCHES = 6;
    /** The rehearsal's: marches of the small cells although there are the wide ones ({@link MatterWarm}). */
    boolean plain;
    /** The rehearsal's: no front, although one runs. */
    boolean frontless;

    private static MatterGl.Program program(int i) {
        return switch (i) {
            case 0 -> MatterGl.program("coords");
            case 1 -> MatterGl.program("light", defines);
            case 2 -> MatterGl.program("march", defines);
            case 3 -> MatterGl.program("march", "FRONT");
            case 4 -> MatterGl.program("resolve");
            case 5 -> MatterGl.program("composite");
            case 6 -> MatterGl.program("shade");
            case 7 -> MatterGl.program("look");
            case 8 -> MatterGl.program("sight");
            case 9 -> MatterGl.program("noise");
            case 10 -> MatterGl.program("march", with(defines, "NIGHT"));
            case 11 -> MatterGl.program("march", "NIGHT", "FRONT");
            case 12 -> MatterGl.program("halves");
            case 13 -> MatterGl.program("halves", "NODES");
            case 14 -> MatterGl.program("wide");
            case 15 -> MatterGl.program("place");
            case 16 -> MatterGl.program("march", with(defines, "FLAMES"));
            case 17 -> MatterGl.program("march", with(with(defines, "NIGHT"), "FLAMES"));
            case 18 -> MatterGl.program("raise");
            case 20 -> MatterGl.program("march", with(defines, "VAST"));
            case 21 -> MatterGl.program("march", with(with(defines, "VAST"), "NIGHT"));
            case 22 -> MatterGl.program("march", with(with(defines, "VAST"), "FLAMES"));
            case 23 -> MatterGl.program("march", with(with(with(defines, "VAST"), "NIGHT"), "FLAMES"));
            case 24 -> MatterGl.program("march", with(with(defines, "VAST"), "CALM"));
            case 25 -> MatterGl.program("march", with(with(with(defines, "VAST"), "CALM"), "NIGHT"));
            case 26 -> MatterGl.program("march", with(with(with(defines, "VAST"), "CALM"), "FLAMES"));
            case 27 -> MatterGl.program("march", with(with(with(with(defines, "VAST"), "CALM"), "NIGHT"), "FLAMES"));
            default -> MatterGl.program("tiles");
        };
    }

    /** Compiles program {@code i} of the picture; false: there is none. */
    static boolean prepare(int i) { if (i < PROGRAMS) program(i); return i < PROGRAMS; }

    private static String[] with(String[] switches, String one) { String[] all = java.util.Arrays.copyOf(switches, switches.length + 1); all[switches.length] = one; return all; }

    /** Light of the sun and the sky under which the eye begins to lose colours ({@code march.csh}). By day the march is one without them: they cost it registers in every step of a ray. */
    static final float DUSK = .25f;
    private static final float SOFTER = .35f;      // presentation: by eye

    static boolean night(float[] sun, float[] sky) { return light(sun, sky) < DUSK; }
    static float light(float[] sun, float[] sky) { return (sun[0] + sky[0]) * .2126f + (sun[1] + sky[1]) * .7152f + (sun[2] + sky[2]) * .0722f; }

    MatterPicture(MatterEngine engine) {
        e = engine;
        coords = program(0); light = program(1); marches[0] = program(2); marches[1] = program(3); marches[2] = program(10); marches[3] = program(11); marches[4] = program(16); marches[5] = program(17); for (int i = 0; i < 8; i++) marches[MARCHES + i] = program(20 + i);
        resolve = program(4); composite = program(5); shade = program(6); look = program(7); halves = program(12); halfNodes = program(13); wide = program(14); place = program(15); raise = program(18); tiles = program(19);
        constants();
        int x = e.ax * NODES, y = e.ay * NODES, z = e.az * NODES;
        for (int i = 0; i < carried.length; i++) { carried[i] = MatterGl.volume(MatterGl.RGBA16F, x, y, z, true); next[i] = MatterGl.volume(MatterGl.RGBA16F, x, y, z, true); }
        looks = MatterGl.volume(MatterGl.RGBA16F, e.ax * MatterEngine.PAD, e.ay * MatterEngine.PAD, 2 * e.az * MatterEngine.PAD, true);
        lit = MatterGl.volume(MatterGl.RGBA16F, x, y, 2 * z, true);
        glow = MatterGl.volume(MatterGl.RGBA16F, x, y, 2 * z, true); flow = MatterGl.volume(MatterGl.RGBA16F, x, y, 2 * z, true);
        for (int i = 0; i < spots.length; i++) { spots[i] = MatterGl.volume(MatterGl.RGBA16F, x, y, 2 * z, true); places[i] = MatterGl.volume(MatterGl.RGBA16F, x, y, z, true); }
        noise = MatterGl.volume(GL11C.GL_RGBA8, NOISE, NOISE, NOISE, true);
        for (int w : new int[]{GL11C.GL_TEXTURE_WRAP_S, GL11C.GL_TEXTURE_WRAP_T, GL12C.GL_TEXTURE_WRAP_R}) GL11C.glTexParameteri(GL12C.GL_TEXTURE_3D, w, GL11C.GL_REPEAT);
        MatterGl.Program make = program(9); make.use(); MatterGl.write(0, noise, GL11C.GL_RGBA8);
        MatterGl.run(NOISE / 8, NOISE / 8, NOISE / 8); MatterGl.barrier();
        seen = MatterGl.buffer(GL43C.GL_SHADER_STORAGE_BUFFER, 2 * half(), GL15C.GL_DYNAMIC_COPY);
        grains = new Grains(e);
        balls = MatterGl.buffer(GL43C.GL_SHADER_STORAGE_BUFFER, 16 + 64 * 32, GL15C.GL_DYNAMIC_DRAW);
        shadowMap = flat(GL30C.GL_RGBA16F, 2 * SHADOW, 2 * SHADOW * (NEAR + 1));
    }

    void constants() { if (grains != null) grains.constants(); for (MatterGl.Program q : marches) e.pictured(q); for (MatterGl.Program q : new MatterGl.Program[]{coords, look, light, shade, resolve, composite, halves, halfNodes, place, raise, tiles}) e.pictured(q); }

    /** Bytes of one solution's part of {@link #seen}. */
    private long half() { return e.ax * e.ay * e.az * 32L; }

    private int counts;

    /** The lab's counters since the last call: nodes, their reads, rays, their reads, rays in matter, their reads. */
    int[] counted() {
        int[] n = new int[12];
        if (counts == 0) counts = MatterGl.buffer(GL43C.GL_SHADER_STORAGE_BUFFER, 48, GL15C.GL_DYNAMIC_COPY);
        GL11C.glFinish(); GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, counts); GL15C.glGetBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, 0, n); GL15C.glBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, 0, new int[12]);
        GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 7, counts); return n;
    }

    /** Another march, to compare: the shader with these switches. */
    void march(String... switches) {
        for (int i = 0; i < 6; i++) {
            String[] s = switches; if (i == 2 || i == 3 || i == 5) s = with(s, "NIGHT"); if (i == 1 || i == 3) s = with(s, "FRONT"); if (i > 3) s = with(s, "FLAMES");
            e.pictured(marches[i] = MatterGl.program("march", s));
        }
        for (int i = 0; i < 8; i++) { String[] s = with(switches, "VAST"); if (i > 3) s = with(s, "CALM"); if (i % 2 == 1) s = with(s, "NIGHT"); if ((i & 2) != 0) s = with(s, "FLAMES"); e.pictured(marches[MARCHES + i] = MatterGl.program("march", s)); }
    }

    void close() {
        grains.close();
        MatterGl.free(carried); MatterGl.free(next); MatterGl.free(spots); MatterGl.free(places); MatterGl.free(lit, glow, flow, noise, shadowMap, looks); MatterGl.freeBuffers(seen, balls, counts);
    }

    static int flat(int format, int w, int h) {
        int t = MatterGl.flat(format, w, h);
        for (int f : new int[]{GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_TEXTURE_MAG_FILTER}) GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, f, GL11C.GL_LINEAR);
        for (int w1 : new int[]{GL11C.GL_TEXTURE_WRAP_S, GL11C.GL_TEXTURE_WRAP_T}) GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, w1, GL12C.GL_CLAMP_TO_EDGE);
        return t;
    }

    /** Whose nodes look at the sky again at the next light: 0 to 3; below 0 or above 3: all, none holds anything yet or the sun moved on. */
    private int turn = -1;

    /** There is no matter. */
    void clear() { for (Pair p : pairs) p.turns.clear(); }

    /** The matter is another one: no node keeps its light. */
    void anew() {
        turn = -1; clear(); from = to = Double.NaN; begun = 0; placed = false; java.util.Arrays.fill(drawn, 0); java.util.Arrays.fill(drawns, 0);
        // nor do the shadow, the fires and the bounds of what was there before show in the first pair
        java.util.Arrays.fill(squares, 0); java.util.Arrays.fill(lights, 0);
        for (int i = 0; i < 2; i++) { java.util.Arrays.fill(hots[i], 0); java.util.Arrays.fill(skins[i], 0); }
        for (int i = 0; i < 2; i++) { low[i] = new float[]{1e9f, 1e9f, 1e9f}; high[i] = new float[]{-1e9f, -1e9f, -1e9f}; }
    }

    /** Nothing is there at {@code time}: that is the solution the first one follows. */
    void rest(double time) { anew(); to = shown = time; }

    /** Two phases of the detail that take turns. */
    private static final class Pair {
        final Turns turns = new Turns();
        /** Of each half's solution: how fast the turn goes on from it, a second. */
        final double[] pace = new double[2];
        /** The same back from the later one. */
        double back;
    }

    /** The one that is seen wherever the flow has left its lumps whole, and the one that stands in where it has not ({@code coords.csh}). */
    private final Pair[] pairs = {new Pair(), new Pair()};
    /** Where both clocks are and how drawn out their phases began, to go on from there with {@link #turns(double[])}: a picture that begins them anew shows a phase as worn as it was with all its weight. */
    double[] turns() {
        double[] all = new double[6 + drawn.length]; for (int i = 0; i < 2; i++) { Turns t = pairs[i].turns; all[3 * i] = t.ended; all[3 * i + 1] = t.gone; all[3 * i + 2] = t.rate; }
        for (int i = 0; i < drawn.length; i++) all[6 + i] = drawn[i]; return all;
    }
    void turns(double[] was) { for (int i = 0; i < 2; i++) { Turns t = pairs[i].turns; t.ended = (int) was[3 * i]; t.gone = was[3 * i + 1]; t.rate = was[3 * i + 2]; } for (int i = 0; i < drawn.length; i++) drawn[i] = (float) was[6 + i]; }
    /** Seconds a phase of the first lives: as long as a cloud keeps its face (presentation). */
    static final double LONG = 3.2;
    /** {@code node.glsl}. */
    private static final double SPREAD = .85;

    /**
     * Seconds a phase of the second pair lives when the fastest matter goes at {@code speed} m/s ({@link MatterEngine#race}) in a cloud whose matter is {@code size} m high in the mean: what
     * pulls lumps into hair is how fast the flow deforms them, speed over size. A jet of 30 m/s in a street does it within .4 s, a near burst of 16 m/s and 9 m
     * too; a cloud that only rises keeps its face (presentation).
     */
    static double life(double speed, double size) {
        double violent = Math.max(speed / 25, size > 0 ? speed / Math.max(size, 5) / 1.4 : 0);       // mist alone has no such height
        return Math.clamp(.4 / (violent * violent), .4, LONG);
    }

    /** Cells seen from the eye under this angle, rad, have lumps small enough to turn by themselves: twice the MEDIUM setting's. */
    static final double SMALL = .022;

    /**
     * So many times longer both pairs live where cells are seen under {@code angle}. A lump turns within a seventh of a turn, and it is six cells wide: where bricks had run short and cells were tens of metres wide the whole
     * view was one lump, and a cloud lost a part of itself within .2 s, every second and a half. An eddy of twice the size turns 2^(2/3) times slower and lives as much longer (Kolmogorov, as in {@code coords.csh}), so the flow leaves the lumps of such cells whole for as long. The pair that stands in has as wide lumps, and would bring the beat back.
     */
    static double calmer(double angle) { return Math.max(Math.pow(angle / SMALL, 2 / 3.), 1); }

    /**
     * The angle, rad, under which the cells that hold matter are seen in the mean, each brick by its share of the view. No more than {@code asked}, for beside the eye the finest cells are wide too; often less where bricks are short: far matter has the widest cells there are, and
     * a great cloud keeps finer ones for its stem and cap ({@link MatterEngine#thin}), whose lumps would be drawn out by a longer life.
     */
    static double seen(Brick[] bricks, double asked, float eyeX, float eyeY, float eyeZ) {
        double sum = 0, all = 0; if (asked <= SMALL) return asked;
        for (Brick b : bricks) {
            if (b == null || b.empty || b.kids > 0) continue; double cell = MatterGrid.ACROSS[b.level], s = 16 * cell, t = 16 * MatterGrid.UP[b.level], x = (b.x + .5) * s - eyeX, y = (b.y + .5) * t - eyeY, z = (b.z + .5) * s - eyeZ;
            double far = Math.max(Math.sqrt(x * x + y * y + z * z), s / 2), part = s * t / (far * far), dx = Math.max(Math.abs(x) - s / 2, 0), dy = Math.max(Math.abs(y) - t / 2, 0), dz = Math.max(Math.abs(z) - s / 2, 0);
            sum += part * Math.min(cell / Math.max(Math.sqrt(dx * dx + dy * dy + dz * dz), 1e-3), asked); all += part;      // from its nearest place, as its level was asked for
        }
        return all > 0 ? sum / all : asked;
    }

    /** Moves what the gas carries for the picture; called by the engine at the end of a part {@code dt} of a step of {@code whole} seconds. */
    void carry(float dt, float whole, Waves waves) {
        e.air(coords, dt); coords.i("BIRTH", 0); coords.i("GREAT", e.great() ? 1 : 0); coords.i("BYBRICK", e.byBrick()); coords.f("CALM", calm); 
        int[] first = new int[2], piece = new int[2];
        // presentation: while a great round cloud rises, its face and its dust's keep the pace they were made for
        double calmer = e.rolls.length > 0 ? 1 : calmer(seen(e.grid.at, (double) e.law.angle * e.tight(), e.eyeX, e.eyeY, e.eyeZ)); coords.f("LEAD", (float) (.5 * LONG * calmer));
        for (int i = 0; i < 2; i++) {
            Turns t = pairs[i].turns; int was = t.ended, phase = (was + 1) % 2; piece[i] = (was + 1) / 2 + (was % 2 == 0 ? 7 : 0) + 3 * i;
            if (t.step(dt, whole, calmer * (i == 0 ? LONG : life(e.race, e.height)))) { first[i] = 1 + phase; begun |= 1 << 2 * i + phase; e.drawn(drawn, 32 * (2 * i + phase)); }
        }
        GL20C.glUniform4fv(coords.at("DRAWN"), drawn); GL20C.glUniform2i(coords.at("AGAIN"), first[0], first[1]); coords.f2("PIECE", piece[0], piece[1]); coords.f2("LIFEQ", pairs[1].turns.ended, (float) pairs[1].turns.second()); waves.use(coords, e.time, e.time + dt); MatterGl.read(0, e.u); MatterGl.read(1, e.a); MatterGl.read(3, e.m); MatterGl.read(4, e.n);
        bind(next); nodes(coords, e.total); grains.step(dt, waves);
        for (int k = 0; k < carried.length; k++) { int t = carried[k]; carried[k] = next[k]; next[k] = t; }
    }

    private void bind(int[] into) {
        MatterGl.read(2, carried[0]); MatterGl.read(8, carried[1]); MatterGl.read(9, carried[2]); MatterGl.read(10, carried[3]); MatterGl.read(11, carried[4]);
        for (int k = 0; k < into.length; k++) MatterGl.write(k, into[k], MatterGl.RGBA16F);
    }

    /** Every node of {@code n} bricks: those inside each, then the ring around, taken from the bricks beside ({@code rim.glsl}). */
    private static void nodes(MatterGl.Program q, int n) {
        inside(q, n); q.i("RIM", 1); over(n); MatterGl.mark(q.name);
    }

    private static void inside(MatterGl.Program q, int n) { q.i("OFS", 0); q.i("RIM", 0); over(n); MatterGl.mark(q.name); }

    private static void over(int bricks) { MatterGl.run(bricks, 1, 1); MatterGl.barrier(); GL42C.glMemoryBarrier(GL43C.GL_SHADER_STORAGE_BARRIER_BIT); }

    /** {@code n} bricks of the bound list are new: they take what their parents carry. */
    void born(int n) {
        coords.use(); coords.i("BIRTH", 1); bind(carried); nodes(coords, n);
    }

    private List<Ball> fires = List.of();

    /** Light of the fires at a place, share of white, by the law that lights the matter ({@code light.csh}) but through clear air. */
    static float fire(List<Ball> fires, double x, double y, double z) {
        double sum = 0;
        for (Ball b : fires) {
            double dx = b.x - x, dy = b.y - y, dz = b.z - z, u = Math.min(b.radius / Math.max(Math.sqrt(dx * dx + dy * dy + dz * dz), 1e-3), 1);
            sum += b.leaves(1 / u) * Math.max(b.r, Math.max(b.g, b.b)) * .5 * (1 - Math.sqrt(1 - u * u));
        }
        return (float) sum;
    }

    /**
     * Light for every view, after the frame's last step or when the sun or a light changed.
     *
     * @param sunX,sunY,sunZ direction to the sun or the moon, length 1
     */
    public void shine(float sunX, float sunY, float sunZ, List<Ball> lights) { shine(sunX, sunY, sunZ, lights, null, 0, 0, 0); }

    /** @param lamps light on the blocks near the eye where lamps shine there: they light the matter too; {@code eyeX, eyeY, eyeZ}: the eye */
    void shine(float sunX, float sunY, float sunZ, List<Ball> lights, @Nullable Open lamps, float eyeX, float eyeY, float eyeZ) {
        placed = false; this.lamps = lamps; lampsEye[0] = eyeX; lampsEye[1] = eyeY; lampsEye[2] = eyeZ;
        // the later solution becomes the earlier; the light of the one there is comes into its own half again
        boolean another = e.time != to;
        if (Double.isNaN(to)) { turn = -1; to = e.time; shown = to; } else if (e.time != to) { late ^= 1; from = to; to = e.time; again = begun; begun = 0; System.arraycopy(drawns, 128, drawns, 0, 128); System.arraycopy(hots[1], 0, hots[0], 0, e.hot.length); System.arraycopy(skins[1], 0, skins[0], 0, e.skin.length); }
        System.arraycopy(drawn, 0, drawns, 128, 128); if (Double.isNaN(from)) System.arraycopy(drawn, 0, drawns, 0, 128);
        System.arraycopy(e.hot, 0, hots[1], 0, e.hot.length); System.arraycopy(e.skin, 0, skins[1], 0, e.skin.length); if (Double.isNaN(from)) { hots[0] = hots[1].clone(); skins[0] = skins[1].clone(); }
        if (another) grains.show(late);
        turn = sun[0] * sunX + sun[1] * sunY + sun[2] * sunZ < .99999f || turn < 0 ? 4 : turn + 1 & 3;
        sun[0] = sunX; sun[1] = sunY; sun[2] = sunZ;
        for (int i = 0; i < 2; i++) { Pair p = pairs[i]; p.pace[late] = p.turns.since(1); p.back = (again >> 2 * i & 3) == 0 && !Double.isNaN(from) ? p.pace[late ^ 1] : p.pace[late]; }
        if (e.total == 0) { turn = -1; this.lights[late] = 0; made.clear(); for (int i = 0; i <= NEAR; i++) squares[4 * (late * (NEAR + 1) + i) + 3] = 0; low[late] = new float[]{1e9f, 1e9f, 1e9f}; high[late] = new float[]{-1e9f, -1e9f, -1e9f}; return; }
        MatterGl.mark(null); e.costs.begin(Costs.LIGHT);
        fires = List.copyOf(lights); int n = Math.min(lights.size(), 64); this.lights[late] = n + (lamps == null ? 0 : 1); ByteBuffer b = e.stream.room(16 + n * 32); b.putInt(n).putInt(0).putInt(0).putInt(0);
        for (Ball l : lights.subList(0, n)) for (float f : new float[]{l.x, l.y, l.z, l.radius, l.r, l.g, l.b, l.kept + 2 * (float) Math.floor(64 * l.core)}) b.putFloat(f);
        e.stream.to(balls, 0, 0, 16 + n * 32);
        GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, seen);
        GL43C.glClearBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, GL30C.GL_R32UI, late * half(), half(), GL30C.GL_RED_INTEGER, GL11C.GL_UNSIGNED_INT, (ByteBuffer) null);
        GL42C.glMemoryBarrier(GL42C.GL_BUFFER_UPDATE_BARRIER_BIT | GL43C.GL_SHADER_STORAGE_BARRIER_BIT);
        buffers(); prepareLight(e.total);
        light.i("TURN", turn > 3 ? -1 : turn); inside(light, e.total); all(); light.i("RIM", 2);
        for (int l = 1; l < e.grid.deep; l++) if (e.count[l] > 0) { light.i("OFS", e.offset[l]); over(e.count[l]); }     // where finer bricks are the light is theirs
        MatterGl.mark("light"); light.i("RIM", 1);
        for (int l = e.grid.deep - 1; l >= 0; l--) if (e.count[l] > 0) { light.i("OFS", e.offset[l]); over(e.count[l]); }     // where a level ends its light is the coarser one's
        MatterGl.mark("rim");
        raise(late); MatterGl.mark("raise");
        int x = e.ax * NODES, y = e.ay * NODES, z = e.az * NODES;
        GL42C.glMemoryBarrier(GL42C.GL_TEXTURE_UPDATE_BARRIER_BIT);       // both were written as images
        for (int i = 0; i < 4; i++) GL43C.glCopyImageSubData(carried[i < 2 ? i : i + 1], GL12C.GL_TEXTURE_3D, 0, 0, 0, 0, spots[i], GL12C.GL_TEXTURE_3D, 0, 0, 0, late * z, x, y, z);
        shadow(); e.costs.end();
    }

    /** Bricks made since the last light. */
    private final List<Brick> made = new java.util.ArrayList<>();

    /** Every node of the bricks made since the last light looks at the sky: what it has is the parent's. */
    private void all() {
        made.removeIf(b -> e.grid.at[b.slot] != b); int n = made.size(); if (n == 0 || turn > 3) { made.clear(); return; }
        ByteBuffer b = e.stream.room(4 * n); for (Brick k : made) b.putInt(k.slot); made.clear();
        MatterStream.after(); e.stream.to(e.spare, 0, 0, 4 * n); GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 1, e.spare);
        light.i("TURN", -1); inside(light, n); GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 1, e.lists);
    }

    private @Nullable Open lamps;
    /** How much it was day at the last picture, 0 to 1: the light is worked out before the next is asked for. */
    private float day = 1;
    private final float[] lampsEye = new float[3];

    /** The shining bodies and the young skins of the earlier solution and of the later ({@link MatterEngine#hot}, {@link MatterEngine#skin}). */
    private final float[][] hots = {new float[28], new float[28]}, skins = {new float[3 * MatterEngine.SKIN], new float[3 * MatterEngine.SKIN]};

    /**
     * A solution's bodies at the time shown, {@code of} numbers each from its middle and radius on: between itself and the same body in the other solution, {@code share} of the way.
     * Taken from the later one at once their edge leapt ten metres with every step, ten times a second, and with it the edge of the fire. One the other has not stays as it is.
     */
    static float[] at(float[] its, float[] other, float share, int of) {
        float[] to = its.clone();
        for (int i = 0; i < its.length && its[i + 3] > 0; i += of) {
            int same = -1; float best = .5f * its[i + 3];
            for (int k = 0; k < other.length && other[k + 3] > 0; k += of) {
                float dx = its[i] - other[k], dy = its[i + 1] - other[k + 1], dz = its[i + 2] - other[k + 2], off = (float) Math.sqrt(dx * dx + dy * dy + dz * dz) + Math.abs(its[i + 3] - other[k + 3]);
                if (off < best) { best = off; same = k; }
            }
            if (same >= 0) for (int j = 0; j < of; j++) to[i + j] += share * (other[same + j] - its[i + j]);
        }
        return to;
    }

    /** A hot body's light stands behind smoke up to so many of its radii from its middle (est.). */
    private static final double SMOKE = 1.2;

    /**
     * Where rays may meet fire, seen from the eye: a direction, how far its nearest is, m, and the least cosine to that direction of a ray towards it; {@code hot}: middle and radius of each hot
     * body, seven numbers each, none after one without a radius. No fire: no ray. The march looks closer there ({@code PIECE}, march.csh).
     */
    static float[] heated(float eyeX, float eyeY, float eyeZ, float[]... hot) {
        double x = 0, y = 0, z = 0, near = 1e9, wide = 0;
        for (float[] b : hot) for (int k = 0; k < b.length && b[k + 3] > 0; k += 7) {
            double dx = b[k] - eyeX, dy = b[k + 1] - eyeY, dz = b[k + 2] - eyeZ, far = Math.max(Math.sqrt(dx * dx + dy * dy + dz * dz), 1e-3); near = Math.min(near, Math.max(far - SMOKE * b[k + 3], 0)); x += dx / far; y += dy / far; z += dz / far;
        }
        double all = Math.sqrt(x * x + y * y + z * z); if (near >= 1e9) return new float[]{0, 0, 0, 1e9f, 2}; if (near <= 0 || all < 1e-3) return new float[]{0, 0, 0, (float) near, -1};
        x /= all; y /= all; z /= all;
        for (float[] b : hot) for (int k = 0; k < b.length && b[k + 3] > 0; k += 7) {
            double dx = b[k] - eyeX, dy = b[k + 1] - eyeY, dz = b[k + 2] - eyeZ, far = Math.sqrt(dx * dx + dy * dy + dz * dz);
            wide = Math.max(wide, Math.acos(Math.clamp((x * dx + y * dy + z * dz) / far, -1, 1)) + Math.asin(Math.min(SMOKE * b[k + 3] / far, 1)));
        }
        return new float[]{(float) x, (float) y, (float) z, (float) near, wide >= Math.PI ? -1 : (float) Math.cos(wide)};
    }

    /** Which way the light comes from that shapes the lumps of a wave: the fire's, a little raised, else the sun ({@code march.csh}, {@code key_}). */
    float[] key = {0, 1, 0};
    private void key(float[] heated, float[] sun) {
        if (heated[3] >= 1e8f) { key = sun.clone(); return; }
        float x = heated[0], z = heated[2], all = (float) Math.sqrt(x * x + .25 + z * z); key = new float[]{x / all, .5f / all, z / all};
    }

    /**
     * Radius, m, from which on a round cloud's fire has the cracks of a great one: its knobs, 64 m wide ({@code detail.glsl}, KNOBS0), are a fifth of that. In a smaller one they stay a fifth of its own radius, down to half of 64 m (CRACKS).
     * Still smaller ones have finer cells, whose lumps are finer anyway.
     */
    private static final float GREAT_BALL = 320;
    /** Gas colder than this shows no light, K. */
    private static final float DARK = 610;

    /**
     * Shares of the knobs and of those half as wide in the cracks of the fire, for {@code FINER} in {@code march.csh}: by the clouds {@code whole} that hold a hot body, each as much as it shines and is wide, so that nothing leaps as one of them goes out. Together as strong as
     * the knobs alone: two sorts of lumps that lie independently add up to less.
     */
    static float[] cracks(float[] whole, float[] hot) {
        double sum = 0, all = 0;
        for (int i = 0; i < whole.length; i += 5) for (int k = 0; k < hot.length && hot[k + 3] > 0; k += 7) {
            float dx = whole[i] - hot[k], dy = whole[i + 1] - hot[k + 1], dz = whole[i + 2] - hot[k + 2], r = whole[i + 3]; if (dx * dx + dy * dy + dz * dz >= r * r) continue;
            double shines = Math.max(hot[k + 4] - DARK, 1e-3) * r * r; all += shines; sum += shines * Math.clamp(Math.log(GREAT_BALL / r) / Math.log(2), 0, 1);
        }
        float finer = all > 0 ? (float) (sum / all) : 0, strong = 1 + .38f * finer * (1 - finer); return new float[]{(1 - finer) * strong, finer * strong};
    }

    private void bodies(MatterGl.Program q, float share, View v) {
        float[][] both = {at(hots[0], hots[1], share, 7), at(hots[1], hots[0], 1 - share, 7)}; float[] to = heated(v.eyeX, v.eyeY, v.eyeZ, both); q.f4("HEATED", to[0], to[1], to[2], to[3]); q.f("HEATS", to[4]); float[] c = cracks(e.whole, e.hot); q.f2("FINER", c[0], c[1]); key(to, sun);
        for (int h = 0; h < 2; h++) {
            float[] b = both[h];
            for (int i = 0; i < 4; i++) { int k = 7 * i, n = 4 * h + i; q.f4("HOT[" + n + "]", b[k], b[k + 1], b[k + 2], b[k + 3]); q.f4("CORE[" + n + "]", b[k + 4], b[k + 5], b[k + 6], 0); }
        }
        float[] s = at(skins[1], skins[0], 1 - share, MatterEngine.SKIN);
        for (int i = 0; i < 3; i++) { int k = MatterEngine.SKIN * i; q.f4("SKIN[" + i + "]", s[k], s[k + 1], s[k + 2], s[k + 3]); q.f4("HUE[" + i + "]", s[k + 4], s[k + 5], s[k + 6], s[k + 7]); }
    }

    private void hot(MatterGl.Program q) {
        for (int i = 0; i < e.hot.length / 7; i++) { int k = 7 * i; q.f4("HOT[" + i + "]", e.hot[k], e.hot[k + 1], e.hot[k + 2], e.hot[k + 3]); q.f4("CORE[" + i + "]", e.hot[k + 4], e.hot[k + 5], e.hot[k + 6], 0); }
    }

    private void prepareLight(int n) {
        GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 4, e.live);
        look.use(); look.i("OFS", 0); look.i("HIGH", late); look.i("GREAT", e.great() ? 1 : 0); grownCaps(look, skins[1]); MatterGl.read(1, e.a); MatterGl.read(2, e.m); MatterGl.read(3, e.n); MatterGl.write(0, looks, MatterGl.RGBA16F); over(n * 27); MatterGl.mark("look");
        e.air(light, 0); pages(light); GL20C.glUniform3fv(light.at("SUN"), sun);
        light.i("HIGH", late); light.i("DARK", e.great() ? 1 : 0); light.i("WAS", Double.isNaN(from) ? late : late ^ 1);
        GL20C.glUniform2f(light.at("LIFE"), pairs[0].turns.ended, (float) pairs[0].turns.second());
        MatterGl.read(0, e.u); MatterGl.read(1, e.a); MatterGl.read(2, looks); MatterGl.read(5, carried[0]); MatterGl.read(6, carried[1]); MatterGl.read(7, carried[4]);
        MatterGl.write(0, lit, MatterGl.RGBA16F); MatterGl.write(1, glow, MatterGl.RGBA16F); MatterGl.write(2, flow, MatterGl.RGBA16F);
        MatterGl.read(8, lit); MatterGl.read(9, glow); MatterGl.read(10, flow); MatterGl.read(11, e.m); hot(light); e.lobes(light); grownCaps(light, skins[1]); GL20C.glUniform4fv(light.at("DRAWN"), drawn);
        light.f("DAYLIT", day); light.i("LAMPS", lamps == null ? 0 : 1); if (lamps != null) { light.f("DAY", lamps.day); light.f3("EYE", lampsEye[0], lampsEye[1], lampsEye[2]); light.f4("OPENAT", lamps.x, lamps.y, lamps.z, 1); light.f3("OPENWRAP", lamps.wx, lamps.wy, lamps.wz); MatterGl.read(3, lamps.texture); }
    }

    /** The first {@code n} bricks of the bound list are new: in both halves they show what their parents show, until the next light. */
    void halves(int n) {
        placed = false;
        GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 5, seen);
        halves.use(); halves.i("OFS", 0); MatterGl.read(1, e.a); MatterGl.read(2, looks); MatterGl.write(0, looks, MatterGl.RGBA16F); over(27 * n);
        halfNodes.use(); halfNodes.i("OFS", 0); int[] all = {lit, glow, flow, spots[0], spots[1], spots[2], spots[3]}; for (int i = 0; i < all.length; i++) { MatterGl.read(2 + i, all[i]); MatterGl.write(i, all[i], MatterGl.RGBA16F); } over(8 * n);
    }

    /** Bricks are new: a coarser one may have come over finer ones that hold matter in either half. */
    void raised() { GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 5, seen); raise(0); raise(1); }

    /** What the bricks hold counts in all above them, in one half. */
    private void raise(int half) { raise.use(); raise.i("OFS", 0); raise.i("HIGH", half); over(e.total); }

    /** Bricks whose light is still their parents'. */
    void made(List<Brick> fresh) { made.addAll(fresh); }

    private void buffers() {
        GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 0, e.bricks); GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 1, e.lists);
        GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 5, seen); GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 6, balls);
    }

    private void pages(MatterGl.Program q) { GL30C.glUniform3iv(q.at("PLO"), e.low); MatterGl.read(4, e.page); }

    /** Engine time at which the square was last as large as the matter asks, give or take a step. */
    private float filled;

    /** Half the width of the square: it grows a step a frame, and shrinks a step once it was too large for a second, so that the shadow's edge does not jump. */
    private float held(float was, float asked) {
        if (was <= 0 || asked > was * .8f || filled > e.time) filled = e.time;
        if (was <= 0) return asked;
        float step = (float) Math.pow(2, .25);
        if (asked > was * 1.01f) return Math.min(was * step, asked);
        if (e.time - filled < 1) return was;
        filled = e.time - .8f; return was / step;
    }

    /** The shadow's squares, centre and half width each (0: not drawn): the near ones, then the one round all the matter. */
    private final float[] squares = new float[8 * (NEAR + 1)];
    /** Strength of each square over the next, and where the matter begins before its centre on the sun's way, m. */
    private final float[] on = new float[2 * (NEAR + 1)], ahead = new float[2 * (NEAR + 1)];

    /**
     * The matter as squares across the sun see it: one round the bricks that hold it, and once that is much wider than a near one (events far
     * apart), those around the eye before it, 96, 384 and 1536 m to a side of the eye. One square alone would show the shadow at the eye by cells
     * of 16 m because of a cloud two kilometres away.
     */
    private void shadow() {
        float was = at[3];
        double[] lo = {1e9, 1e9, 1e9}, hi = {-1e9, -1e9, -1e9};
        float[] box0 = low[late], box1 = high[late]; for (int i = 0; i < 3; i++) { box0[i] = 1e9f; box1[i] = -1e9f; }
        for (Brick b : e.grid.at) {
            if (b == null || b.kids > 0 || b.idle > 3) continue;
            double s = MatterGrid.ACROSS[b.level] * 16, t = MatterGrid.UP[b.level] * 16;
            double[] x = {b.x * s, b.y * t, b.z * s, s, t, s};
            for (int i = 0; i < 3; i++) { box0[i] = (float) Math.min(box0[i], x[i]); box1[i] = (float) Math.max(box1[i], x[i] + x[i + 3]); }
            if (!b.shades && b.smooth > -20 || b.level > e.grid.deep - 3) continue;       // not the empty bricks beside matter: they come and go, and one wide one would make the whole square coarse
            for (int i = 0; i < 3; i++) { lo[i] = Math.min(lo[i], x[i]); hi[i] = Math.max(hi[i], x[i] + x[i + 3]); }
        }
        for (int i = 0; i < 3; i++) { this.box0[i] = Double.isNaN(from) ? box0[i] : Math.min(low[0][i], low[1][i]); this.box1[i] = Double.isNaN(from) ? box1[i] : Math.max(high[0][i], high[1][i]); }
        at[3] = 0; int first = late * (NEAR + 1); for (int n = 0; n <= NEAR; n++) squares[4 * (first + n) + 3] = 0;
        if (hi[0] < lo[0]) return;
        double r = 0; for (int i = 0; i < 3; i++) { at[i] = (float) ((lo[i] + hi[i]) / 2); r += (hi[i] - lo[i]) * (hi[i] - lo[i]) / 4; }
        // a texel keeps its place in the world while the square grows by steps
        at[3] = held(was, (float) Math.pow(2, Math.ceil(Math.log(Math.sqrt(r)) / Math.log(2) * 4) / 4));
        float k = (float) Math.sqrt(1 - sun[1] * sun[1]); if (k < 1e-3f) { su[0] = 1; su[1] = su[2] = 0; } else { su[0] = sun[2] / k; su[1] = 0; su[2] = -sun[0] / k; }
        sv[0] = sun[1] * su[2] - sun[2] * su[1]; sv[1] = sun[2] * su[0] - sun[0] * su[2]; sv[2] = sun[0] * su[1] - sun[1] * su[0];
        System.arraycopy(su, 0, across, 3 * late, 3); System.arraycopy(sv, 0, upward, 3 * late, 3);
        double front = 0, deep = 0;     // from the first of the matter on the sun's way to the last
        for (int i = 0; i < 3; i++) { front += Math.max(sun[i] * (double) box0[i], sun[i] * (double) box1[i]); deep += Math.abs(sun[i]) * ((double) box1[i] - box0[i]); }
        float[] whole = at.clone(), roll = ROLLS ? e.roll(to) : null;
        for (int n = 0; n <= NEAR; n++) {
            int s = first + n; float half = n < NEAR ? 96 << 2 * n : whole[3], x = whole[3] / half; on[s] = n == NEAR ? 1 : Math.clamp((x - 1.5f) / 1.5f, 0, 1);
            if (on[s] <= 0) continue;
            e.eyeAt(at); if (n == NEAR) System.arraycopy(whole, 0, at, 0, 3);
            at[3] = half; float step = 2 * half / SHADOW;
            for (float[] a : new float[][]{su, sv}) { float c = a[0] * at[0] + a[1] * at[1] + a[2] * at[2], d = Math.round(c / step) * step - c; for (int i = 0; i < 3; i++) at[i] += a[i] * d; }
            ahead[s] = (float) (front - sun[0] * (double) at[0] - sun[1] * (double) at[1] - sun[2] * (double) at[2]); System.arraycopy(at, 0, squares, 4 * s, 4);
            shade.use(); pages(shade); GL20C.glUniform4fv(shade.at("AT"), at); GL20C.glUniform3fv(shade.at("SUN"), sun); GL20C.glUniform3fv(shade.at("SU"), su); GL20C.glUniform3fv(shade.at("SV"), sv);
            shade.f("SIZE", SHADOW); shade.i("HIGH", late); shade.f("AHEAD", ahead[s]); if (roll == null || roll[6] > 0) shade.f3("EDGE", 0, 0, 0); else { shade.f3("EDGE", roll[0], roll[1], roll[2]); shade.f("TALL", roll[4]); float[] land = e.landAt(to); shade.f4("LANDS", land[0], land[1], land[2], land[3]); shade.f("BARE", land[4]); MatterGl.reads(14, e.landOf()); } shade.f("DEEP", (float) deep); shade.i("ROW", SHADOW * s); shade.i("WHOLE", e.great() && n >= NEAR - 1 ? 1 : 0);      // those two say where the matter ends (roofed, composite.csh)
            MatterGl.read(2, looks); image(0, shadowMap, GL30C.GL_RGBA16F); MatterGl.run(SHADOW / 8, SHADOW / 8, 1);
        }
        MatterGl.barrier(); MatterGl.mark("shade");
    }

    private static void image(int unit, int texture, int format) { GL42C.glBindImageTexture(unit, texture, 0, false, 0, GL15C.GL_WRITE_ONLY, format); }
    private static void seen(int unit, int texture, int format) { GL42C.glBindImageTexture(unit, texture, 0, false, 0, GL15C.GL_READ_ONLY, format); }
    private static void tex(int unit, int texture) { GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + unit); GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, texture); }

    /** Shows the matter {@code seconds} after the later solution, below 0: before it, on the way from the one before. */
    public void since(float seconds) { shown = to + seconds; placed = false; }

    /** Shows the matter of a moment of the engine's clock: later than the later solution, that one goes on with its velocity. */
    void at(double time) { double t = Double.isNaN(to) ? time : Math.max(time, Double.isNaN(from) ? to : from); placed &= t == shown; shown = t; }

    /** Whether a solution was shown since {@link #rest}. */
    boolean lit() { return !Double.isNaN(from); }

    /** The moment shown, engine time. */
    double at() { return shown; }

    /** Engine time of the later solution, NaN before the first. */
    double to() { return to; }

    /** Halton points of the ray in its pixel. */
    private static float halton(int i, int base) { float f = 1, r = 0; for (int k = i; k > 0; k /= base) { f /= base; r += f * (k % base); } return r - .5f; }

    /**
     * The pixels of a picture of {@code w} by {@code h} that see the box of all the matter, in whole tiles of {@code tile}, a few pixels more at each
     * side: first, one past the last. All of them while the box is around the eye or reaches behind it.
     */
    static int[] area(float[] rays, float eyeX, float eyeY, float eyeZ, float[] lo, float[] hi, int w, int h, int tile) { return area(rays, eyeX, eyeY, eyeZ, lo, hi, 0, 0, 0, w, h, tile); }

    /** The same of all the box passes over on a way of {@code wayX, wayY, wayZ}: its shadow. */
    static int[] area(float[] rays, float eyeX, float eyeY, float eyeZ, float[] lo, float[] hi, float wayX, float wayY, float wayZ, int w, int h, int tile) {
        int[] all = {0, 0, w, h}; if (hi[0] <= lo[0]) return new int[]{0, 0, 0, 0};
        Matrix4f m = new Matrix4f().set(rays).invert(); Vector4f p = new Vector4f(); float x0 = 1e9f, y0 = 1e9f, x1 = -1e9f, y1 = -1e9f;
        for (int k = 0; k < 16; k++) {
            float on = k >> 3; m.transform(p.set(((k & 1) == 0 ? lo : hi)[0] - eyeX + on * wayX, ((k & 2) == 0 ? lo : hi)[1] - eyeY + on * wayY, ((k & 4) == 0 ? lo : hi)[2] - eyeZ + on * wayZ, 1));
            if (!(p.w > 1e-3f)) return all;
            float x = (p.x / p.w * .5f + .5f) * w, y = (p.y / p.w * .5f + .5f) * h; x0 = Math.min(x0, x); y0 = Math.min(y0, y); x1 = Math.max(x1, x); y1 = Math.max(y1, y);
        }
        int ax = Math.clamp((long) Math.floor((x0 - 4) / tile) * tile, 0, w), ay = Math.clamp((long) Math.floor((y0 - 4) / tile) * tile, 0, h);
        return new int[]{ax, ay, Math.clamp((long) Math.ceil(x1 + 4), ax, w), Math.clamp((long) Math.ceil(y1 + 4), ay, h)};
    }

    private static int[] both(int[] a, int[] b) {
        if (a[2] <= a[0] || a[3] <= a[1]) return b; if (b[2] <= b[0] || b[3] <= b[1]) return a;
        return new int[]{Math.min(a[0], b[0]), Math.min(a[1], b[1]), Math.max(a[2], b[2]), Math.max(a[3], b[3])};
    }

    /** The world's lowest ground lies less than this under height 0 (engine height is the game's), m. */
    private static final float SOLE = 64;

    /** Gives {@code q} ({@code sight.csh}) the solver's matter and what was drawn of it last, as the view saw it. */
    void sight(MatterGl.Program q, View v, int distance, Screen s) {
        q.use(); pages(q); q.f3("EYE", v.eyeX, v.eyeY, v.eyeZ); GL20C.glUniformMatrix4fv(q.at("RAYS"), false, v.rays);
        q.f2("PART", s.sized[s.turn][0] / (float) s.halfW, s.sized[s.turn][1] / (float) s.halfH); tex(0, distance); tex(1, s.past[s.turn]); MatterGl.read(2, e.m); MatterGl.read(3, e.n);
    }

    /**
     * Light of the air before the matter, and how much it is night, 0 to 1 (a full moon's sky: .09, the sun just down: .3). All the way to the horizon that light is the horizon's; over some
     * hundred metres it is daylight scattered once, as much of each colour as the air takes (haze by the power 1.3 of the wavelength, clean air by 4.08, at 610, 550 and 465 nm), as bright.
     * With the game's saturated horizon for it the dark side of a cloud 100 m off was blue-black.
     */
    private static float[] near(View v) {
        float[] haze = {.874f, 1, 1.244f}, clean = {.655f, 1, 1.98f}, y = {.2126f, .7152f, .0722f}, c = new float[4]; float sum = 0, air = 0, light = 0;
        for (int i = 0; i < 3; i++) {
            c[i] = (v.sunLight[i] / 1.6f + v.skyLight[i]) * (v.air[0] * haze[i] + v.air[1] * clean[i] + v.air[2]);
            sum += c[i] * y[i]; air += v.airLight[i] * y[i]; light += (v.sunLight[i] + v.skyLight[i]) * y[i];
        }
        float n = Math.clamp((light - .1f) / (DUSK - .1f), 0, 1); c[3] = 1 - n * n * (3 - 2 * n);
        for (int i = 0; i < 3; i++) { c[i] *= air / Math.max(sum, 1e-9f); if (light < DUSK) c[i] += (v.airLight[i] - c[i]) * c[3]; }
        return c;
    }

    /** Ways round the eye that the light of the far air is given for ({@link Surroundings.Sky#round}). */
    public static final int WAYS = 16;

    /** Which way a direction goes, 0 to {@link #WAYS}: along the edge of a square, from east by south, which takes no arc tangent ({@code march.csh}). */
    public static float way(float x, float z) {
        float s = Math.abs(x) + Math.abs(z); if (s == 0) return 0;
        float e = x / s, w = z < 0 ? 12 + 4 * e : 4 - 4 * e; return w < WAYS ? w : 0;
    }

    private static final float[] EVEN = new float[3 * (WAYS + 2)];
    private static float[] round(@org.jetbrains.annotations.Nullable float[] by) {
        if (by == null) return EVEN;
        float[] all = java.util.Arrays.copyOf(by, 3 * (WAYS + 2)); System.arraycopy(by, 0, all, 3 * WAYS, 6); return all;
    }

    /** Tells {@code q} what lies between the two solutions at the time shown ({@code march.csh}). */
    private void between(MatterGl.Program q, double from, float share) {
        q.f2("AGES", (float) (shown - from), (float) (shown - to)); float[] go = new float[4];
        for (int i = 0; i < 2; i++) { Pair p = pairs[i]; go[2 * i] = (float) (p.pace[late ^ 1] * (shown - from) / (1 - SPREAD)); go[2 * i + 1] = (float) ((shown < to ? p.back : p.pace[late]) * (shown - to) / (1 - SPREAD)); }
        GL20C.glUniform4fv(q.at("GOS"), go); q.f2("MIX", share, again); GL20C.glUniform2i(q.at("HALVES"), late ^ 1, late);
    }

    /** The places in the noise at the time shown, for every view of it. */
    private void place(double from, float share) {
        if (placed || e.total == 0) return; placed = true;
        GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 4, e.live); place.use(); place.i("OFS", 0); between(place, from, share); GL20C.glUniform4fv(place.at("DRAWN"), drawns);
        MatterGl.read(5, spots[0]); MatterGl.read(6, spots[1]); MatterGl.read(9, flow); MatterGl.read(10, spots[2]); MatterGl.read(11, spots[3]); MatterGl.read(8, glow);
        for (int i = 0; i < 4; i++) MatterGl.write(i, places[i], MatterGl.RGBA16F);
        over(8 * e.total); MatterGl.mark("place");
    }

    /** Finds the tiles of the view that may show matter: {@code tiles.csh}. */
    private void tiles(View v, Screen s, float share) {
        GL42C.glMemoryBarrier(GL42C.GL_BUFFER_UPDATE_BARRIER_BIT);
        GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, s.tiles);
        GL43C.glClearBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, GL30C.GL_R32UI, 4L * s.tiled[0], 4L * s.tiled[1], GL30C.GL_RED_INTEGER, GL11C.GL_UNSIGNED_INT, (ByteBuffer) null);
        GL42C.glMemoryBarrier(GL42C.GL_BUFFER_UPDATE_BARRIER_BIT | GL43C.GL_SHADER_STORAGE_BARRIER_BIT);
        GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 3, s.tiles); tiles.use(); half(tiles, s); tiles.f3("EYE", v.eyeX, v.eyeY, v.eyeZ); tiles.f("PIXEL", pixel(v, s)); tiles.f2("MIX", share, 0);
        GL20C.glUniform2i(tiles.at("HALVES"), late ^ 1, late); GL20C.glUniformMatrix4fv(tiles.at("VIEW"), false, new Matrix4f().set(v.rays).invert().get(new float[16]));
        tiles.i("JOIN", 0); over(e.grid.slots); tiles.i("JOIN", 1); over((s.tiled[0] + 7) / 8); MatterGl.mark("tiles");
    }

    /** presentation: how strongly the slopes of a great cloud's knobs take the light ({@code march.csh}, SLOPE). */
    private static final float KNOB = 5;

    /**
     * Of the youngest cloud and of the next, for the great lobes of their caps ({@code march.csh}, EASE): how far its fire is out, the height at which they begin and one over the height in which they do. They are whole at the
     * cap's underside, and the stem below keeps its knobs. The older one's begin no lower than the younger cap's top, whose fire may still show: so a second burst takes nothing from the first cap at once.
     */
    static float[] ease(float[] skin) {
        float[] to = new float[6]; float top = Float.NEGATIVE_INFINITY;
        for (int i = 0; i < 2 && skin[MatterEngine.SKIN * i + 3] > 0; i++) {
            int k = MatterEngine.SKIN * i; float cap = Math.max(skin[k + 8] - skin[k + 1], 1), deep = .28f * cap;
            to[3 * i] = Math.clamp(2 - skin[k + 7], 0, 1); to[3 * i + 1] = Math.max(skin[k + 8] - deep, top); to[3 * i + 2] = 1 / deep; top = skin[k + 1] + 3.1f * cap;
        }
        return to;
    }

    /** Gives a program {@link #ease}: the march, which takes the knobs' light away there, the nodes, which light the gas's own lobes in its place, and what the cells show there. */
    private static void grownCaps(MatterGl.Program q, float[] skin) { float[] ease = ease(skin); for (int i = 0; i < 2; i++) q.f3("EASE[" + i + "]", ease[3 * i], ease[3 * i + 1], ease[3 * i + 2]); q.f4("YOUNGEST", skin[0], skin[1], skin[2], skin[3]); }

    /** What goes over to {@code to}: whole in a picture without a past, else by {@code times} its own time. */
    static float eased(float was, float to, boolean fresh, float times) { return fresh ? to : was + (to - was) * (float) (1 - Math.exp(-times)); }

    /**
     * How sharply the slopes of a great cloud take the light, 1 or less with the eye near the nearest of them ({@code march.csh}). By night there is no such law, and at dusk it is gone before
     * the other program comes.
     */
    static float hard(float[] skin, float eyeX, float eyeZ, float light) {
        double near = 1e9; for (int i = 0; i < skin.length; i += MatterEngine.SKIN) if (skin[i + 3] > 0) near = Math.min(near, Math.hypot(eyeX - skin[i], eyeZ - skin[i + 2]));
        float far = (float) Math.clamp((near - 700) / 900, 0, 1), dusk = Math.clamp(2 - light / DUSK, 0, 1); far = far * far * (3 - 2 * far); far += (1 - far) * dusk; return SOFTER + (1 - SOFTER) * far;
    }

    /** Angle of a pixel of the picture as many rays as it has now. */
    private static float pixel(View v, Screen s) { return s.h == s.halfH ? v.pixel : v.pixel * s.halfH / s.h; }

    private static void half(MatterGl.Program q, Screen s) { GL20C.glUniform2i(q.at("HALVED"), s.w, s.h); }

    /** Draws the matter in front of the world. */
    public void draw(View v, Behind behind, Screen s) {
        int distance = behind.distance; int[] part = null; MatterGl.mark(null);
        buffers();
        int night = night(v.sunLight, v.skyLight) ? 2 : 0; day = 1 - near(v)[3];
        double from = Double.isNaN(this.from) ? to : this.from; float share = (float) Pairs.share(this.from, to, shown); place(from, share); tiles(v, s, share);
        boolean asked = behind.shine != null || behind.among != 0;
        float hard = hard(skins[1], v.eyeX, v.eyeZ, light(v.sunLight, v.skyLight));
        s.hard = eased(s.hard, hard, s.fresh, 2 * v.seconds);
        float[] roll = ROLLS && !frontless ? e.roll(shown) : null;
        for (int side = 0; side < 2; side++) {
            MatterGl.Program q = marches[side == 0 && e.great() && !plain ? MARCHES + night / 2 + (asked ? 2 : 0) + (roll == null ? 4 : 0) : side == 0 && asked ? 4 + night / 2 : night + side]; boolean f = side == 1; int w = f ? s.frontW() : s.w, h = f ? s.frontH() : s.h;
            q.use(); half(q, s); pages(q); q.f3("EYE", v.eyeX, v.eyeY, v.eyeZ); GL20C.glUniformMatrix4fv(q.at("RAYS"), false, v.rays);
            if (v.before != null) GL20C.glUniformMatrix4fv(q.at("PREV"), false, v.before);
            q.f4("PIX", w, h, f ? v.pixel * 2 : pixel(v, s), v.frame); int n = v.frame / sparse % 16 + 1;
            boolean still = f || keep <= 1; q.f4("JIT", still ? 0 : halton(n, 2), still ? 0 : halton(n, 3), v.seconds, 0);
            between(q, from, share); q.i("LIGHTS", this.lights[0] + this.lights[1]); q.f("FIRE", fire(fires, v.eyeX, v.eyeY, v.eyeZ)); GL20C.glUniform3fv(q.at("BOX0"), box0); GL20C.glUniform3fv(q.at("BOX1"), box1); GL20C.glUniform3fv(q.at("SUN"), sun); GL20C.glUniform3fv(q.at("SUNC"), v.sunLight); GL20C.glUniform3fv(q.at("SKYC"), v.skyLight);
            GL20C.glUniform4fv(q.at("AIR"), v.air); GL20C.glUniform4fv(q.at("NEARC"), near(v)); q.f3("NODES", 1.8f / (e.ax * MatterEngine.PAD), 1.8f / (e.ay * MatterEngine.PAD), .9f / (e.az * MatterEngine.PAD)); GL20C.glUniform3fv(q.at("AIRS"), round(v.round)); q.f4("AIRC", v.airLight[0], v.airLight[1], v.airLight[2], v.outside); q.f3("FOG", v.fog[0], v.fog[1], v.fog[2]);
            tex(0, distance); MatterGl.read(1, e.a); MatterGl.read(2, looks); MatterGl.read(3, lit); MatterGl.read(5, places[0]); MatterGl.read(6, places[1]); MatterGl.read(7, noise); MatterGl.read(8, glow); MatterGl.read(9, flow); MatterGl.read(10, places[2]); MatterGl.read(11, places[3]);
            bodies(q, share, v); q.f("HARD", s.hard);
            grownCaps(q, at(skins[1], skins[0], 1 - share, MatterEngine.SKIN));
            q.f("SLOPE", KNOB * (night > 0 ? 1 : s.hard));
            if (!f) { float[] land = e.landAt(shown); q.f4("LANDS", land[0], land[1], land[2], land[3]); q.f("BARE", land[4]); float over = e.over(); s.veils = eased(s.veils, over, s.fresh || v.before == null, v.seconds); q.f("VEILS", s.veils); MatterGl.reads(14, e.landOf()); grains.tell(q); float tops = ROLLS ? e.tops(shown) : 0; float[] ceiling = tops <= 0 ? NO_CEILING : MatterEngine.ceiling(tops); q.f2("CEILING", ceiling[0], ceiling[1]); float[] sprays = roll == null ? NO_SPRAY : e.sprays(roll[2]); q.f("SPRAY", sprays[sprays.length - 1]); if (sprays[sprays.length - 1] > 0) GL20C.glUniform4fv(q.at("SPRAYS"), java.util.Arrays.copyOf(sprays, sprays.length - 1)); if (roll == null) q.f2("CREST", 0, 0); else { q.f4("ROLL", roll[0], roll[1], roll[2], roll[3]); q.f2("CREST", roll[4], roll[5]); q.f2("FIELD", roll[7], roll[8]); q.f("TROD", roll[6]); q.f("DRAWS", roll[9]); q.f("FARTHER", Waves.FARTHER * over); float[] c = Waves.scales(roll, v.eyeX, v.eyeZ); q.f2("SCALE", c[0], c[1]); q.f4("GREATER_", c[2], c[3], c[4], c[5]); q.f4("FROM_", c[6], c[7], c[8], c[9]); } }
            q.f("DETAIL", detail); if (!f && asked) {
                GL20C.glUniform2i(q.at("GIVEN"), behind.shine == null ? 0 : 1, behind.among == 0 ? 0 : 1); if (behind.among != 0) GL20C.glUniform4fv(q.at("PLACES"), behind.places);
                if (behind.shine != null) seen(3, behind.shine.at(), GL30C.GL_RGBA16F);
                image(2, s.parted, GL30C.GL_RGBA16F);
            }
            int[] a = area(v.rays, v.eyeX, v.eyeY, v.eyeZ, box0, box1, w, h, 16);
            if (f) { int[] o = both(a, s.heldFront); s.heldFront = a; a = o; } else part = a;
            GL20C.glUniform4iv(q.at("AREA"), a); int across = a[2] - a[0], up = a[3] - a[1]; if (across <= 0 || up <= 0) { MatterGl.mark(f ? "front" : "march"); continue; }
            if (f) { GL42C.glBindImageTexture(0, s.front, 0, true, 0, GL15C.GL_WRITE_ONLY, GL30C.GL_RGBA16F); MatterGl.run((across + 3) / 4, (up + 3) / 4, 1); }
            else { image(0, s.now, GL30C.GL_RGBA16F); image(1, s.aux, GL30C.GL_RGBA16F); int few = keep > 1 ? sparse / 2 : 0; GL20C.glUniform2i(q.at("HALF"), few, v.frame & 3); MatterGl.run((across / (few > 0 ? 2 : 1) + 8) / 8, (up / (few == 2 ? 2 : 1) + 8) / 8, 1); }
            MatterGl.barrier(); MatterGl.mark(f ? "front" : "march");
        }
        GL42C.glMemoryBarrier(GL43C.GL_SHADER_STORAGE_BARRIER_BIT);       // the rays marked their tiles
        tiles.use(); tiles.i("JOIN", 2); over((s.tiled[0] + 7) / 8); MatterGl.mark("tiles");
        // a step that is late stops the matter for a few frames: only a world that stands gets the still picture's join, and not at once
        int was = s.turn, is = s.turn ^= 1; long now = System.nanoTime(); if (v.seconds > 0) s.went = now; float goes = (float) Math.clamp(2 - 2 * (now - s.went) / 1e9 / STAND, 0, 1);
        boolean few = keep > 1 && sparse == 4;
        if (few && part[2] > part[0] && part[3] > part[1]) {
            wide.use(); half(wide, s); wide.f4("PIX", s.w, s.h, pixel(v, s), 0); wide.f2("MIX", share, v.frame); GL20C.glUniform2i(wide.at("HALF"), 2, v.frame & 3); GL20C.glUniform4iv(wide.at("AREA"), part);
            tex(0, s.now); tex(1, s.aux); image(0, s.wide, GL30C.GL_RGBA16F); image(1, s.folds, GL30C.GL_RG16F);
            MatterGl.run((((part[2] - 1) >> 1) - (part[0] >> 1) + 8) / 8, (((part[3] - 1) >> 1) - (part[1] >> 1) + 8) / 8, 1); MatterGl.barrier();
        }
        MatterGl.mark("wide");
        resolve.use(); half(resolve, s); GL20C.glUniformMatrix4fv(resolve.at("RAYS"), false, v.rays); resolve.f4("PIX", s.w, s.h, pixel(v, s), goes); resolve.f2("LAST", s.sized[was][0], s.sized[was][1]); s.sized[is] = new int[]{s.w, s.h}; resolve.f2("MIX", share, v.frame); resolve.f("KEEP", s.fresh || v.before == null ? 1 : keep); s.fresh = false;
        tex(0, s.now); tex(1, s.aux); tex(2, s.past[was]); tex(3, s.pastAux[was]); image(0, s.past[is], GL30C.GL_RGBA16F); image(1, s.pastAux[is], GL30C.GL_RGBA16F);
        tex(4, distance); tex(5, s.wide); tex(6, s.folds); GL20C.glUniform2i(resolve.at("HALF"), keep > 1 ? sparse / 2 : 0, v.frame & 3);
        int[] o = both(part, s.held[is]); s.held[is] = part; GL20C.glUniform4iv(resolve.at("AREA"), part); GL20C.glUniform2i(resolve.at("FROM"), o[0], o[1]);
        if (o[2] > o[0] && o[3] > o[1]) MatterGl.run((o[2] - o[0] + 7) / 8, (o[3] - o[1] + 7) / 8, 1);
        MatterGl.barrier(); MatterGl.mark("resolve");
        composite.use(); half(composite, s); composite.f4("PIX", s.width, s.height, 0, 0); composite.f3("EYE", v.eyeX, v.eyeY, v.eyeZ); composite.f("LOWER", e.great() ? 20 : 0); GL20C.glUniformMatrix4fv(composite.at("RAYS"), false, v.rays);
        GL20C.glUniform4fv(composite.at("AT"), squares); GL20C.glUniform1fv(composite.at("ON"), on); GL20C.glUniform1fv(composite.at("AHEAD"), ahead); GL20C.glUniform3fv(composite.at("SUN"), sun); GL20C.glUniform3fv(composite.at("SU"), across); GL20C.glUniform3fv(composite.at("SV"), upward); GL20C.glUniform2f(composite.at("SHARE"), late == 1 ? 1 - share : share, late == 1 ? share : 1 - share); composite.f("SUNSHARE", sunShare); GL20C.glUniform3fv(composite.at("SUNC"), v.sunLight); GL20C.glUniform3fv(composite.at("SKYC"), v.skyLight); composite.f3("FOG", v.fog[0], v.fog[1], v.fog[2]);
        tex(0, distance); tex(1, s.past[is]); tex(2, s.pastAux[is]); tex(3, shadowMap); tex(4, behind.glass); tex(5, behind.near); tex(6, behind.world); MatterGl.read(7, s.front);
        Open open = behind.open; composite.f4("OPENAT", open == null ? 0 : open.x, open == null ? 0 : open.y, open == null ? 0 : open.z, open == null ? 0 : 1);
        if (open != null) { composite.f3("OPENWRAP", open.wx, open.wy, open.wz); composite.f("DAY", open.day); MatterGl.read(8, open.texture); }
        composite.i("MatterFront", 7); GL20C.glUniform3i(composite.at("MODE"), behind.glass != 0 && behind.near != 0 ? 1 : 0, behind.world != 0 ? 1 : 0, behind.among != 0 ? 1 : 0); tex(9, behind.among); tex(10, behind.shine == null ? 0 : behind.shine.light()); tex(11, behind.shine == null ? 0 : behind.shine.at()); composite.i("SHINES", behind.shine == null ? 0 : 1); seen(3, s.parted, GL30C.GL_RGBA16F); if (behind.shine != null) seen(4, behind.shine.further(), GL11C.GL_RGBA8); GL20C.glUniform4iv(composite.at("PARTS"), part); GL20C.glUniform2i(composite.at("HALF"), keep > 1 ? sparse / 2 : 0, v.frame & 3); if (behind.among != 0) GL20C.glUniform4fv(composite.at("PLACES"), behind.places); image(2, s.others, GL30C.GL_RGBA16F); image(0, s.picture, GL30C.GL_RGBA16F); image(1, s.shadow, GL11C.GL_RGBA8);
        // only where matter or its shadow can be, and where the last frame left some
        double wide_ = s.w == s.halfW ? 2 : s.width / (double) s.w, high_ = s.h == s.halfH ? 2 : s.height / (double) s.h; int more = (int) Math.ceil(2 * Math.max(wide_, high_));
        int[] seen_ = {Math.max((int) (wide_ * part[0]) - more, 0), Math.max((int) (high_ * part[1]) - more, 0), Math.min((int) Math.ceil(wide_ * part[2]) + more, s.width), Math.min((int) Math.ceil(high_ * part[3]) + more, s.height)}; if (part[2] <= part[0] || part[3] <= part[1]) seen_ = new int[4];
        float way = squares[4 * NEAR + 3] <= 0 && squares[4 * (2 * NEAR + 1) + 3] <= 0 || sunShare <= 0 ? 0 : Math.min((box1[1] + SOLE) / Math.max(sun[1], .02f), e.reach());
        float[] box0 = this.box0, box1 = this.box1; if (e.great()) { box0 = box0.clone(); box1 = box1.clone(); for (int i = 0; i < 3; i++) { box0[i] -= HAZY; box1[i] += HAZY; } }
        s.area = way > 0 ? both(seen_, area(v.rays, v.eyeX, v.eyeY, v.eyeZ, box0, box1, -sun[0] * way, -sun[1] * way, -sun[2] * way, s.width, s.height, 8)) : seen_;
        if (behind.world != 0) s.area = new int[]{0, 0, s.width, s.height};      // the finished frame is wanted whole
        int[] c = both(s.area, s.laid); s.laid = s.area;
        GL20C.glUniform4iv(composite.at("AREA"), seen_); GL20C.glUniform2i(composite.at("FROM"), c[0], c[1]);
        if (c[2] > c[0] && c[3] > c[1]) MatterGl.run((c[2] - c[0] + 7) / 8, (c[3] - c[1] + 7) / 8, 1);
        MatterGl.barrier(); MatterGl.mark("composite");
    }
}
