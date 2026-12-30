package ua.zentix.incoming.client.fx.layer;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import ua.zentix.base.Base;
import ua.zentix.incoming.Incoming;
import ua.zentix.scene.view.NoZeros;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * All effects layer textures on one 1024×4736 sheet with smaller copies (mip levels): spark, flash, ring, fireball frames (256×256) and their motion vectors (128×128), flame frames (128×128, {@link #flame}) and
 * theirs (64×64), distant disc and halo. One sheet — one texture for the entire sorted layer pass
 * (particles mixed with distant visuals); smaller copies prevent a distant ten-pixel sprite from shimmering. Sheet colour
 * is premultiplied by opacity, matching layer blending.
 * <p>
 * Each image retains its own size: nearby particles use nearest texels, like the Minecraft atlas
 * ({@link FxQuads#nearestTexels}), and a sheet pixel must be an image pixel. Copies average four pixels
 * with premultiplied alpha: edges fade without dark rims. Neither the Minecraft atlas nor its {@code MipmapGenerator}: that clears
 * alpha below 96 out of 255 in mip levels (for foliage), which covers most of a soft sprite (the dust ring, a flame's edge):
 * one a hundred blocks away would vanish entirely. Sheet slots are fixed and multiples of 16 — neighbouring slot mips do not mix;
 * the sheet resizes differently sized images (resource packs) to the slot.
 */
public final class FxAtlas extends SimplePreparableReloadListener<NativeImage[]> {
    public static final FxAtlas INSTANCE = new FxAtlas();

    /** Atlas cell, pixels ({@code fx.fsh}: {@code SOFT_CELL}). */
    static final int CELL = 64;
    private static final int COLS = 16, ROWS = 74;
    /** Sheet size, pixels. */
    static final int WIDTH = COLS * CELL, HEIGHT = ROWS * CELL;
    /**
     * Fireball frames (the blast library's, {@code textures/fireball/fireball_00…47}, 256×256): {@value #FIREBALL_BURN} burning, the remainder —
     * cooling into soot. Frames blend along motion vectors ({@code fireballv_00…47}): fire flows instead of
     * appearing doubled; 10 frames over 2–3 s of burning left the silhouette static (review #426).
     */
    public static final int FIREBALL_FRAMES = 48, FIREBALL_BURN = 32;
    public static final int FIREBALL_SIZE = 4 * CELL;
    private static final int FIREBALL_ROW = 4, FIREBALL_FLOW_ROW = FIREBALL_ROW + 12 * 4;
    public static final int FIREBALL_COLUMNS = 4;
    public static final float FIREBALL_U = (float) FIREBALL_SIZE / WIDTH, FIREBALL_V = (float) FIREBALL_SIZE / HEIGHT,
            FIREBALL_TOP = (float) (FIREBALL_ROW * CELL) / HEIGHT;
    /**
     * Motion vectors from each fireball frame to the next: 128×128 map ({@value #FIREBALL_FLOW_COLUMNS} per row from
     * {@link #FIREBALL_FLOW_TOP}), r and g — displacement ±{@link #FIREBALL_FLOW} pixels of a 256 frame (written by
     * {@code tools/bake_fx/pack.py}).
     */
    public static final int FIREBALL_FLOW_COLUMNS = 8, FIREBALL_FLOW_SIZE = 2 * CELL;
    public static final float FIREBALL_FLOW = 16, FIREBALL_FLOW_U = (float) FIREBALL_FLOW_SIZE / WIDTH,
            FIREBALL_FLOW_V = (float) FIREBALL_FLOW_SIZE / HEIGHT, FIREBALL_FLOW_TOP = (float) (FIREBALL_FLOW_ROW * CELL) / HEIGHT;
    /**
     * Mip levels: billow 64 → 4 pixels (all slots are multiples of 16 — neighbouring slots do not mix). Sampling near a slot edge
     * insets by half a texel of the sampled mip (`frameInset` in {@code fx.fsh}, with {@code FRAME_LEVELS} there too).
     */
    public static final int MIPS = 4;

    /** Texture slot on the sheet (sheet fractions). */
    public record Sprite(float u0, float v0, float u1, float v1) {
        /** Vertical midpoint (a jet's strip: the halo's middle row). */
        public float vMid() {
            return (v0 + v1) * 0.5f;
        }
    }

    private record Slot(ResourceLocation texture, int x, int y, int w, int h) {}

    private static final List<Slot> SLOTS = new ArrayList<>();
    private static final Sprite[] FIREBALL = new Sprite[FIREBALL_FRAMES],
            FIREBALL_MIRRORED = new Sprite[FIREBALL_FRAMES];
    private static final Sprite VEIL, RING, FLASH, GLOW, DISC, SPARK, FLAKE, PAPER;
    /**
     * Flame frames ({@code fx/particle/flame_00…31}, {@value #FLAME_SIZE}² — {@code tools/bake_fx} flame-vdb: consecutive frames of a
     * steady fire, JangaFX "Small Campfire", CC0), a loop played at the simulation's own rate ({@code flame.json} "fps"), with their
     * motion vectors ({@code flamev_00…31}, {@value #FLAME_FLOW_SIZE}²): fire particles ({@code Fx.Kind.FIRE}) blend neighbouring frames
     * along them, as the fireball does. Frame i at row i / {@value #FLAME_COLUMNS}, column i % {@value #FLAME_COLUMNS} from {@link #FLAME_TOP}.
     */
    public static final int FLAME_FRAMES = 32, FLAME_SIZE = 2 * CELL, FLAME_COLUMNS = 8, FLAME_FLOW_SIZE = CELL, FLAME_FLOW_COLUMNS = 16;
    private static final int FLAME_ROW = FIREBALL_FLOW_ROW + 12, FLAME_FLOW_ROW = FLAME_ROW + FLAME_FRAMES / FLAME_COLUMNS * 2;
    public static final float FLAME_U = (float) FLAME_SIZE / WIDTH, FLAME_V = (float) FLAME_SIZE / HEIGHT,
            FLAME_TOP = (float) (FLAME_ROW * CELL) / HEIGHT, FLAME_FLOW_U = (float) FLAME_FLOW_SIZE / WIDTH,
            FLAME_FLOW_V = (float) FLAME_FLOW_SIZE / HEIGHT, FLAME_FLOW_TOP = (float) (FLAME_FLOW_ROW * CELL) / HEIGHT;
    /** Maximum flame motion-vector displacement, pixels of a {@value #FLAME_SIZE} frame (as written by {@code tools/bake_fx/pack.py}). */
    public static final float FLAME_FLOW = 16;
    private static final Sprite[] FLAME = new Sprite[FLAME_FRAMES];
    private static final ResourceLocation FLAME_DATA = Incoming.id("textures/fx/particle/flame.json");
    /** Flame frames ({@code flame.json}); fallback until loaded. */
    private static volatile Flame flame = Flame.FALLBACK;

    /**
     * Flame flipbook data ({@code tools/bake_fx/pack.py} → {@code flame.json}): simulation frames per second, frame half-size in flame
     * heights, the flame base below the frame centre in frame half-sizes.
     */
    record Flame(float fps, float half, float base) {
        static final Flame FALLBACK = new Flame(30, 0.55f, 0.9f);
    }
    private static final ResourceLocation FIREBALL_LIGHT = Incoming.id("textures/fx/particle/fireball.json");
    /** Fireball frames: screen fire ({@link #fireLightAt}), time in burn fractions and temperature; fallbacks until loaded. */
    private static volatile Fireball fireball = Fireball.FALLBACK;
    /**
     * Fireball frames ({@code tools/bake_fx/pack.py} → {@code fireball.json}): screen frame fire (white fraction),
     * frame time in simulation burn fractions, flame colour temperature, K (0 when extinguished), frame half-size in
     * fireball radii (frame holds all matter: cooling soot is not clipped to a circle).
     */
    record Fireball(float[] fire, float[] burn, float[] kelvin, float[] half) {
        static final Fireball FALLBACK = new Fireball(linear(1, 1, FIREBALL_FRAMES), linear(0, 2, FIREBALL_FRAMES),
                linear(1500, 600, FIREBALL_FRAMES), linear(1.3f, 1.3f, FIREBALL_FRAMES));
    }

    static {
        // row 0 but its first cell, and the first eight cells of row 1, are free
        int x = 8 * CELL;
        VEIL = slot("fx/particle/veil", 0, 0, CELL, CELL);
        FLASH = slot("fx/particle/flash", x, CELL, CELL, CELL);
        GLOW = slot("far/glow", x + CELL, CELL, CELL, CELL);
        DISC = slot("far/disc", x + 2 * CELL, CELL, 32, 32);
        SPARK = slot("fx/particle/spark", x + 2 * CELL + 32, CELL, 16, 16);
        // ash and paper scrap (nuclear pall)
        FLAKE = slot("fx/particle/flake", x + 3 * CELL, CELL, 16, 16);
        PAPER = slot("fx/particle/paper", x + 3 * CELL + 16, CELL, 16, 16);
        RING = slot("fx/particle/ring", 4 * CELL, 2 * CELL, 2 * CELL, 2 * CELL);
        // fireball: 12 rows of four 256² frames (4 cells high each) below the other maps, followed by their 128² motion
        // vectors, 8 per row; then the flame frames and theirs
        for (int i = 0; i < FIREBALL_FRAMES; i++) {
            FIREBALL[i] = slot(fireball("fireball", i), i % FIREBALL_COLUMNS * FIREBALL_SIZE,
                    FIREBALL_ROW * CELL + i / FIREBALL_COLUMNS * FIREBALL_SIZE, FIREBALL_SIZE, FIREBALL_SIZE);
            slot(fireball("fireballv", i), i % FIREBALL_FLOW_COLUMNS * FIREBALL_FLOW_SIZE,
                    FIREBALL_FLOW_ROW * CELL + i / FIREBALL_FLOW_COLUMNS * FIREBALL_FLOW_SIZE, FIREBALL_FLOW_SIZE, FIREBALL_FLOW_SIZE);
            Sprite s = FIREBALL[i];
            FIREBALL_MIRRORED[i] = new Sprite(s.u1, s.v0, s.u0, s.v1);
        }
        for (int i = 0; i < FLAME_FRAMES; i++) {
            FLAME[i] = slot(String.format(Locale.ROOT, "fx/particle/flame_%02d", i), i % FLAME_COLUMNS * FLAME_SIZE,
                    FLAME_ROW * CELL + i / FLAME_COLUMNS * FLAME_SIZE, FLAME_SIZE, FLAME_SIZE);
            slot(String.format(Locale.ROOT, "fx/particle/flamev_%02d", i), i % FLAME_FLOW_COLUMNS * FLAME_FLOW_SIZE,
                    FLAME_FLOW_ROW * CELL + i / FLAME_FLOW_COLUMNS * FLAME_FLOW_SIZE, FLAME_FLOW_SIZE, FLAME_FLOW_SIZE);
        }
    }

    /** Flame frame at fractional loop position {@code frame} (wraps): the lower of the two frames the shader blends. */
    public static Sprite flame(double frame) {
        return FLAME[Math.floorMod((int) Math.floor(frame), FLAME_FRAMES)];
    }

    /** Next-frame weight at fractional loop position {@code frame}: the loop's last frame blends into its first. */
    public static float flameMix(double frame) {
        return (float) (frame - Math.floor(frame));
    }

    /** Flame frames per second of the simulation (loop playback rate). */
    public static float flameFps() {
        return flame.fps;
    }

    /** Frame half-size per visible flame height. */
    public static float flameHalf() {
        return flame.half;
    }

    /** Flame base below the frame centre, in frame half-sizes. */
    public static float flameBase() {
        return flame.base;
    }

    /** Flame data from {@code flame.json}: {@code "fps"}, {@code "half"}, {@code "base"}; motion bound {@code "flow"} as the shader expects. */
    static Flame parseFlame(Reader in) {
        var o = JsonParser.parseReader(in).getAsJsonObject();
        if (!o.has("flow") || o.get("flow").getAsFloat() != FLAME_FLOW) throw new IllegalArgumentException("flame flow " + o.get("flow"));
        return new Flame(o.get("fps").getAsFloat(), o.get("half").getAsFloat(), o.get("base").getAsFloat());
    }

    private int id = -1;

    private FxAtlas() {}

    private static ResourceLocation fireball(String name, int i) {
        return Base.id(String.format(Locale.ROOT, "textures/fireball/%s_%02d.png", name, i));
    }

    private static Sprite slot(String path, int x, int y, int w, int h) {
        return slot(Incoming.id("textures/" + path + ".png"), x, y, w, h);
    }

    private static Sprite slot(ResourceLocation texture, int x, int y, int w, int h) {
        SLOTS.add(new Slot(texture, x, y, w, h));
        return new Sprite((float) x / WIDTH, (float) y / HEIGHT, (float) (x + w) / WIDTH, (float) (y + h) / HEIGHT);
    }

    
    public static Sprite spark() {
        return SPARK;
    }

    /** Ash flakes. */
    public static Sprite flake() {
        return FLAKE;
    }

    /** Charred paper scrap. */
    public static Sprite paper() {
        return PAPER;
    }

    /** Wisp of fine dust. */
    public static Sprite veil() {
        return VEIL;
    }

    public static Sprite flash() {
        return FLASH;
    }

    public static Sprite ring() {
        return RING;
    }

    /**
     * Fractional fireball frame by model fireball state: while burning (burn — burn time fraction below 1), frame at the
     * same simulation burn time; while cooling — frame at the same cooling fraction: model ball temperature from its burn
     * end ({@code endKelvin}) to the Draper point matches frame flame cooling from simulation burn end to that point. Direct
     * temperature matching would freeze the frame at burn end until the model ball (1484–1500 K) cooled to simulation flame at burn end
     * (~1360 K): ~0.35 s freeze for missile and bomb.
     */
    public static double fireballFrame(double burn, double kelvin, double endKelvin) {
        return fireballFrameOf(fireball, burn, kelvin, endKelvin);
    }

    /** Same with custom frames (unit test). */
    static double fireballFrameOf(Fireball f, double burn, double kelvin, double endKelvin) {
        int n = FIREBALL_FRAMES;
        // burn end — fractional frame at the simulation burn end, and its flame temperature: cooling moves from
        // that frame toward cooling frames at the same cooling fraction, without a jump
        double end = at(f.burn, 1, 0, n - 1);
        if (burn < 1) return Math.min(at(f.burn, burn, 0, n - 1), end);
        int from = (int) Math.floor(end);
        double k0 = at(f.kelvin, end), draper = ua.zentix.incoming.client.fx.smoke.CloudModel.DRAPER_K;
        if (endKelvin > draper && k0 > draper) kelvin = draper + (kelvin - draper) * (k0 - draper) / (endKelvin - draper);
        if (kelvin >= k0) return end;
        int next = from + 1;
        if (next > n - 1) return n - 1;
        while (next < n - 1 && f.kelvin[next] > kelvin) next++;
        if (next == from + 1) return end + (next - end) * (k0 - kelvin) / Math.max(k0 - f.kelvin[next], 1e-6);
        return Math.min(n - 1, next - 1 + (f.kelvin[next - 1] - kelvin) / Math.max(f.kelvin[next - 1] - f.kelvin[next], 1e-6));
    }

    /** Lower blended frame: top always up; variation only by horizontal reflection. */
    public static Sprite fireballAt(double frame, boolean mirror) {
        return (mirror ? FIREBALL_MIRRORED : FIREBALL)[Math.clamp((int) frame, 0, FIREBALL_FRAMES - 1)];
    }

    /** Next-frame weight; last frame never blends with the start or a neighbouring sheet slot. */
    public static float fireballMix(double frame) {
        double f = Math.clamp(frame, 0, FIREBALL_FRAMES - 1);
        return (float) (f - Math.floor(f));
    }

    /** Screen fireball fire at {@code frame} ({@link #fireLightAt}), smooth between frames. */
    public static float fireLightAt(double frame) {
        return (float) at(fireball.fire, frame);
    }

    /** Fractional {@code frame} half-size in fireball radii: holds all matter without an edge circle. */
    public static double fireballHalf(double frame) {
        return at(fireball.half, frame);
    }

    /** Table a value at fractional index x (edge value outside bounds). */
    private static double at(float[] a, double x) {
        double c = Math.max(0, Math.min(a.length - 1, x));
        int i = Math.min(a.length - 2, (int) c);
        return a[i] + (a[i + 1] - a[i]) * (c - i);
    }

    /** Fractional index in increasing table a where it equals v (lo or hi outside bounds). */
    private static double at(float[] a, double v, int lo, int hi) {
        if (v <= a[0]) return lo;
        for (int i = 0; i < a.length - 1; i++) {
            if (v <= a[i + 1]) return i + (v - a[i]) / Math.max(a[i + 1] - a[i], 1e-9);
        }
        return hi;
    }

    /**
     * Fireball frames from {@code fireball.json}: {@code "fire"}, {@code "burn"}, {@code "kelvin"}, {@code "half"}, each with
     * {@value #FIREBALL_FRAMES} numbers; motion-vector bound {@code "flow"} matches the shader expectation.
     */
    static Fireball parseFire(Reader in) {
        var o = JsonParser.parseReader(in).getAsJsonObject();
        if (!o.has("flow") || o.get("flow").getAsFloat() != FIREBALL_FLOW) throw new IllegalArgumentException("fireball flow " + o.get("flow"));
        return new Fireball(numbers(o.getAsJsonArray("fire"), FIREBALL_FRAMES), numbers(o.getAsJsonArray("burn"), FIREBALL_FRAMES),
                numbers(o.getAsJsonArray("kelvin"), FIREBALL_FRAMES), numbers(o.getAsJsonArray("half"), FIREBALL_FRAMES));
    }

    private static float[] numbers(JsonArray a, int n) {
        if (a == null || a.size() != n) throw new IllegalArgumentException("frames " + (a == null ? 0 : a.size()) + ", expected " + n);
        float[] out = new float[n];
        for (int i = 0; i < n; i++) out[i] = a.get(i).getAsFloat();
        return out;
    }

    private static float[] linear(float a, float b, int n) {
        float[] out = new float[n];
        for (int i = 0; i < out.length; i++) out[i] = a + (b - a) * i / (out.length - 1);
        return out;
    }

    /** Solid disc with a soft edge (body, fireball, distant flash core). */
    public static Sprite disc() {
        return DISC;
    }

    /** Flat white centre of {@code far/disc} (cloud veil around the eye): two pixels around its centre. */
    public static Sprite white() {
        return WHITE;
    }

    private static final Sprite WHITE = new Sprite((DISC.u0 + DISC.u1) / 2 - 1f / WIDTH, (DISC.v0 + DISC.v1) / 2 - 1f / HEIGHT,
            (DISC.u0 + DISC.u1) / 2 + 1f / WIDTH, (DISC.v0 + DISC.v1) / 2 + 1f / HEIGHT);

    /** Gaussian halo without a core (glare, veil, glow; its middle row: a jet's strip). */
    public static Sprite glow() {
        return GLOW;
    }

    /** OpenGL sheet texture; −1 — not loaded yet. */
    public int id() {
        return id;
    }

    /** The sheet and its copies, as the images are. */
    static int[][] sheets(ResourceManager resources) {
        int[][] sheets = new int[MIPS + 1][];
        for (int l = 0; l <= MIPS; l++) sheets[l] = new int[(WIDTH >> l) * (HEIGHT >> l)];
        for (Slot s : SLOTS) place(resources, s, sheets);
        return sheets;
    }

    /** What the card gets has no block of zeros, in any copy ({@link NoZeros}: NVIDIA 595.84). */
    static void noZeros(int[][] sheets) {
        for (int l = 0; l <= MIPS; l++) {
            int[] sheet = sheets[l];
            int w = WIDTH >> l;
            NoZeros.speck(w, HEIGHT >> l, (x, y) -> sheet[y * w + x], (x, y, c) -> sheet[y * w + x] = c);
        }
    }

    /** Background thread: images into slots with their own mip levels, premultiplied alpha. */
    @Override
    protected NativeImage[] prepare(ResourceManager resources, ProfilerFiller profiler) {
        int[][] sheets = sheets(resources);
        fireball = read(resources, FIREBALL_LIGHT, FxAtlas::parseFire, Fireball.FALLBACK);
        flame = read(resources, FLAME_DATA, FxAtlas::parseFlame, Flame.FALLBACK);
        emission = emissionTable(sheets[0]);
        noZeros(sheets);
        NativeImage[] levels = new NativeImage[MIPS + 1];
        for (int l = 0; l <= MIPS; l++) levels[l] = image(sheets[l], WIDTH >> l, HEIGHT >> l);
        return levels;
    }

    /**
     * Sheet slot means for small-emitter bloom ({@code FxQuads}: a spot replacing a quad smaller than a bloom pass pixel
     * carries its energy): sums over {@value #CELL4}×{@value #CELL4}-pixel cells accumulated along rows; {@value #MEANS}
     * numbers per cell — particles and fire frames (premultiplied colour) a·lin(rgb/a), others lin(rgb), and a;
     * lin — power 2.2, as in {@code fx.fsh}.
     */
    private static volatile float[] emission;
    static final int CELL4 = 4, MEANS = 7;
    private static final int TW = WIDTH / CELL4, TH = HEIGHT / CELL4;

    private static float[] emissionTable(int[] base) {
        float[] lin = new float[256];
        for (int i = 0; i < 256; i++) lin[i] = (float) Math.pow(i / 255.0, 2.2);
        float[] cells = new float[TW * TH * MEANS];
        for (int y = 0; y < HEIGHT; y++) {
            for (int x = 0; x < WIDTH; x++) {
                int p = base[y * WIDTH + x], a = p >>> 24 & 255;
                if (a == 0) continue;
                int r = p & 255, g = p >> 8 & 255, b = p >> 16 & 255, c = ((y / CELL4) * TW + x / CELL4) * MEANS;
                float af = a / 255f;
                cells[c] += af * lin[Math.min(255, Math.round(255f * r / a))];
                cells[c + 1] += af * lin[Math.min(255, Math.round(255f * g / a))];
                cells[c + 2] += af * lin[Math.min(255, Math.round(255f * b / a))];
                cells[c + 3] += lin[r];
                cells[c + 4] += lin[g];
                cells[c + 5] += lin[b];
                cells[c + 6] += af;
            }
        }
        // cumulative cell rows: row[(y·(TW + 1) + x)·MEANS + k] is the sum of cells in row y left of x (across the entire sheet,
        // float would lose precision: sums reach millions versus single-digit cell values)
        float[] row = new float[TH * (TW + 1) * MEANS];
        for (int y = 0; y < TH; y++) {
            for (int x = 0; x < TW; x++) {
                int at = (y * (TW + 1) + x + 1) * MEANS;
                for (int k = 0; k < MEANS; k++) row[at + k] = row[at - MEANS + k] + cells[(y * TW + x) * MEANS + k];
            }
        }
        return row;
    }

    /** Bloom means from the prepared sheet base ({@link #emissionTable}) — no resource loading (checks). */
    static void emissionFrom(int[] base) {
        emission = emissionTable(base);
    }

    /**
     * Means over sheet slot (u0, v0)–(u1, v1) ({@link #emissionTable}): 4-pixel cells, at least one (a strip's row —
     * cell around it); out receives {@value #MEANS} numbers per slot pixel. Sheet not loaded yet — false.
     */
    public static boolean means(float u0, float v0, float u1, float v1, float[] out) {
        float[] sat = emission;
        if (sat == null) return false;
        int x0 = Math.clamp((int) Math.floor(Math.min(u0, u1) * TW + 1e-3), 0, TW - 1), y0 = Math.clamp((int) Math.floor(Math.min(v0, v1) * TH + 1e-3), 0, TH - 1);
        int x1 = Math.clamp((int) Math.ceil(Math.max(u0, u1) * TW - 1e-3), x0 + 1, TW), y1 = Math.clamp((int) Math.ceil(Math.max(v0, v1) * TH - 1e-3), y0 + 1, TH);
        float area = (x1 - x0) * (y1 - y0) * (float) (CELL4 * CELL4);
        for (int k = 0; k < MEANS; k++) out[k] = 0;
        for (int y = y0; y < y1; y++) {
            for (int k = 0; k < MEANS; k++) out[k] += sat[(y * (TW + 1) + x1) * MEANS + k] - sat[(y * (TW + 1) + x0) * MEANS + k];
        }
        for (int k = 0; k < MEANS; k++) out[k] /= area;
        return true;
    }

    /** Render thread: upload to VRAM (same texture on resource reload). */
    @Override
    protected void apply(NativeImage[] levels, ResourceManager resources, ProfilerFiller profiler) {
        if (id < 0) id = TextureUtil.generateTextureId();
        TextureUtil.prepareImage(id, MIPS, WIDTH, HEIGHT);
        for (int l = 0; l < levels.length; l++) {
            NativeImage img = levels[l];
            img.upload(l, 0, 0, 0, 0, img.getWidth(), img.getHeight(), true, true, true, true);
        }
    }

    private static <T> T read(ResourceManager resources, ResourceLocation at, java.util.function.Function<Reader, T> parse, T fallback) {
        Optional<Resource> res = resources.getResource(at);
        if (res.isPresent()) {
            try (Reader in = new InputStreamReader(res.get().open(), StandardCharsets.UTF_8)) {
                return parse.apply(in);
            } catch (IOException | RuntimeException e) {
                Incoming.LOG.warn("{} could not be read: flipbook timing falls back to defaults", at, e);
                return fallback;
            }
        }
        Incoming.LOG.warn("{} not found: flipbook timing falls back to defaults", at);
        return fallback;
    }

    /** Image and its mip levels into their sheet slots (opacity-premultiplied colour); resize if dimensions differ. */
    private static void place(ResourceManager resources, Slot s, int[][] sheets) {
        Optional<Resource> res = resources.getResource(s.texture);
        if (res.isEmpty()) {
            Incoming.LOG.warn("Effect texture {} not found: its slot stays empty", s.texture);
            return;
        }
        int[] px;
        try (InputStream in = res.get().open(); NativeImage img = NativeImage.read(in)) {
            px = fit(img, s.w, s.h);
        } catch (IOException | RuntimeException e) {
            Incoming.LOG.warn("Effect texture {} could not be read: its slot stays empty", s.texture, e);
            return;
        }
        int w = s.w, h = s.h;
        for (int l = 0; ; l++) {
            put(sheets[l], WIDTH >> l, s, l, px);
            if (l == MIPS) break;
            px = half(px, w, h);
            w >>= 1;
            h >>= 1;
        }
    }

    /** Image pixels (ABGR, opacity-premultiplied colour) at slot size: bilinear if resized. */
    private static int[] fit(NativeImage img, int w, int h) {
        int sw = img.getWidth(), sh = img.getHeight();
        int[] src = new int[sw * sh];
        for (int y = 0; y < sh; y++) {
            for (int x = 0; x < sw; x++) src[y * sw + x] = premultiply(img.getPixelRGBA(x, y));
        }
        if (sw == w && sh == h) return src;
        int[] out = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) out[y * w + x] = sample(src, sw, sh, (x + 0.5f) * sw / w - 0.5f, (y + 0.5f) * sh / h - 0.5f);
        }
        return out;
    }

    /** Level l copy of slot s into that level's sheet (sheet width — sheetW). */
    private static void put(int[] sheet, int sheetW, Slot s, int l, int[] px) {
        int w = Math.max(1, s.w >> l), h = Math.max(1, s.h >> l), x0 = s.x >> l, y0 = s.y >> l;
        for (int y = 0; y < h; y++) System.arraycopy(px, y * w, sheet, (y0 + y) * sheetW + x0, w);
    }

    /** ABGR → ABGR with opacity-premultiplied colour. */
    private static int premultiply(int abgr) {
        int a = abgr >>> 24;
        int r = (abgr & 0xFF) * a / 255, g = (abgr >> 8 & 0xFF) * a / 255, b = (abgr >> 16 & 0xFF) * a / 255;
        return a << 24 | b << 16 | g << 8 | r;
    }

    /** Interpolate pixels (bilinear, premultiplied-alpha channels), clamp to edge outside bounds. */
    private static int sample(int[] src, int w, int h, float fx, float fy) {
        int x0 = (int) Math.floor(fx), y0 = (int) Math.floor(fy);
        float tx = fx - x0, ty = fy - y0;
        int c00 = at(src, w, h, x0, y0), c10 = at(src, w, h, x0 + 1, y0), c01 = at(src, w, h, x0, y0 + 1), c11 = at(src, w, h, x0 + 1, y0 + 1);
        int out = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            float v0 = (c00 >>> shift & 0xFF) * (1 - tx) + (c10 >>> shift & 0xFF) * tx;
            float v1 = (c01 >>> shift & 0xFF) * (1 - tx) + (c11 >>> shift & 0xFF) * tx;
            out |= Math.round(v0 * (1 - ty) + v1 * ty) << shift;
        }
        return out;
    }

    private static int at(int[] src, int w, int h, int x, int y) {
        return src[Math.clamp(y, 0, h - 1) * w + Math.clamp(x, 0, w - 1)];
    }

    /** Half-size copy: four-pixel average per channel. */
    private static int[] half(int[] src, int w, int h) {
        int hw = w >> 1, hh = h >> 1;
        int[] out = new int[hw * hh];
        for (int y = 0; y < hh; y++) {
            for (int x = 0; x < hw; x++) {
                int i = 2 * y * w + 2 * x;
                int a = src[i], b = src[i + 1], c = src[i + w], d = src[i + w + 1], v = 0;
                for (int shift = 0; shift < 32; shift += 8) {
                    int sum = (a >>> shift & 0xFF) + (b >>> shift & 0xFF) + (c >>> shift & 0xFF) + (d >>> shift & 0xFF);
                    v |= (sum + 2) / 4 << shift;
                }
                out[y * hw + x] = v;
            }
        }
        return out;
    }

    private static NativeImage image(int[] px, int w, int h) {
        NativeImage img = new NativeImage(w, h, false);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) img.setPixelRGBA(x, y, px[y * w + x]);
        }
        return img;
    }
}
