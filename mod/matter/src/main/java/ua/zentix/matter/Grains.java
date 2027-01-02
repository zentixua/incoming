package ua.zentix.matter;

import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL43C;

import java.nio.ByteBuffer;

/**
 * Grains near the eye that carry the shape of the dust a throwing front tears up ({@code grains.csh}). The cells hold all the dust and mix it at every step; the grains go with the same air and are never mixed, and say how the dust
 * of a cell lies inside it (Zhu and Bridson 2005: grains carry, cells solve). Four windows round the eye, each twice as wide and as coarse as the one in it.
 */
final class Grains {
    static final int LEVELS = 4, ACROSS = 192, UP = 96;
    /** Levels of the grains' density: itself and its means over 2 to 32 cells. */
    private static final int MEANS = 6;
    /** The widest mean gather.csh asks for, m: a coarse window needs fewer levels. */
    private static final float ASKED = 6;
    /** Of each level: grains across and up its lattice; the cell of its window, m; metres between grains, by that cell. */
    private static final int[] WIDE = {208, 176, 176, 176}, TALL = {56, 32, 18, 10}; private static final float CELL = .3f, APART = 1.3f;
    /** Seconds after the last throw for which some live yet ({@code LIVES}). */
    private static final double LAST = 8;
    /** The windows are kept for the two solutions the picture lies between and the one in the making. */
    private static final int SLOTS = 3;
    private final MatterEngine e; private final MatterGl.Program grains = MatterGl.program("grains"), gather = MatterGl.program("gather"), told = MatterGl.program("gather", "TOLD_1"), mean = MatterGl.program("gather", "MEAN_1"), shade = MatterGl.program("gather", "SHADE_1"); private int shaded;
    private final int[] first = new int[LEVELS + 1]; private int of, lists, sums, density, window;       // of: 0: not made yet
    /** The card has no room for them: the wave is the cells' alone. */
    private boolean none;
    /** Low corner and cell of the windows by slot, and the share of their height that is worked out: the dust does not reach higher. */
    private final float[] windows = new float[4 * LEVELS * SLOTS], tops = new float[LEVELS * SLOTS];
    /** The slot of the picture's halves, and the one that is made; -1: none. */
    private final int[] shown = {-1, -1}; private int made = -1;
    /** Checks: the picture without them. */
    private static final boolean OFF = "false".equals(System.getProperty("matter.grains"));
    private double until = -1e9; private float crest = 25; private boolean fresh = true;
    /** The list of those awake that holds now ({@code grains.csh}), and whether it is to be made anew: a kept state has none. */
    private int half; private boolean unlisted;

    Grains(MatterEngine engine) {
        e = engine; for (int l = 0; l < LEVELS; l++) first[l + 1] = first[l] + (WIDE[l] * WIDE[l] * TALL[l] + 63) / 64 * 64;
        constants(); if (OFF) without();
    }
    private void without() { MatterGl.without(grains, gather, told, mean, shade); }

    /** Its memory, 210 MB: made when a front that throws is told, seconds before its dust comes, and not for the smoke of a drone; given back {@link #KEPT} after the last ({@link #comes}). */
    private void make() {
        if (of != 0 || none) return; MatterGl.forgetErrors();
        of = MatterGl.buffer(GL43C.GL_SHADER_STORAGE_BUFFER, 16L * first[LEVELS], GL15C.GL_DYNAMIC_COPY); lists = MatterGl.buffer(GL43C.GL_SHADER_STORAGE_BUFFER, 16L * 2 * LEVELS + 8L * first[LEVELS], GL15C.GL_DYNAMIC_COPY); sums = MatterGl.buffer(GL43C.GL_SHADER_STORAGE_BUFFER, 4L * ACROSS * UP * ACROSS, GL15C.GL_DYNAMIC_COPY);
        window = MatterGl.volume(GL30C.GL_RG8, ACROSS * SLOTS, UP, ACROSS * LEVELS, true); shaded = MatterGl.volume(GL30C.GL_R8, ACROSS / 2 * SLOTS, UP / 2, ACROSS / 2 * LEVELS, true);
        density = MatterGl.texture(GL11C.glGenTextures(), GL30C.GL_R16F, ACROSS * UP * ACROSS * 8L / 7); GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, density); GL42C.glTexStorage3D(GL12C.GL_TEXTURE_3D, MEANS, GL30C.GL_R16F, ACROSS, UP, ACROSS);
        GL11C.glTexParameteri(GL12C.GL_TEXTURE_3D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_LINEAR_MIPMAP_LINEAR); GL11C.glTexParameteri(GL12C.GL_TEXTURE_3D, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_LINEAR);
        for (int a : new int[]{GL11C.GL_TEXTURE_WRAP_S, GL11C.GL_TEXTURE_WRAP_T, GL12C.GL_TEXTURE_WRAP_R}) GL11C.glTexParameteri(GL12C.GL_TEXTURE_3D, a, GL12C.GL_CLAMP_TO_EDGE);
        if (GL11C.glGetError() != 0) { close(); none = true; without(); }
    }

    /** Bytes that {@link #make} takes: {@link MatterMemory} keeps them free where a front that throws is to be met. */
    static long memory() {
        if (OFF) return 0; long n = 0; for (int l = 0; l < LEVELS; l++) n += (WIDE[l] * WIDE[l] * TALL[l] + 63) / 64 * 64; long cells = (long) ACROSS * UP * ACROSS, windows = cells * SLOTS * LEVELS;
        return 16 * n + 32 * LEVELS + 8 * n + 4 * cells + 2 * windows + windows / 8 + 2 * (cells * 8 / 7);
    }

    void constants() { e.pictured(grains); e.pictured(gather); e.pictured(told); e.pictured(mean); e.pictured(shade); }
    void close() { if (of != 0) { MatterGl.free(density, window, shaded); MatterGl.freeBuffers(of, lists, sums); of = window = shaded = 0; } shown[0] = shown[1] = made = -1; fresh = true; }

    private static float cell(int l) { return CELL * (1 << l); }
    private static float reach(int l) { return .5f * ACROSS * cell(l) + 12; }

    /** A step begins: whether a throwing front comes near enough to the eye to wake them. */
    void comes(Waves waves) {
        if (!OFF && waves.throwing()) { make(); asked = e.time; } else if (of != 0 && e.time > Math.max(asked, until) + KEPT) close();
        float c = of == 0 ? 0 : waves.crest(e.time, e.eyeX, e.eyeZ, 1.5f * reach(LEVELS - 1)); if (c > 0 && sees(e.eyeY, land(LEVELS - 1)[1], c)) { until = e.time + LAST; crest = c; }
    }
    /** Whether an eye so high has any dust of a crest over that ground in its windows: the widest ends {@link #UNDER} of its height under the eye. The rest is for an eye that comes down meanwhile. */
    static boolean sees(float eye, float ground, float crest) { return eye - UNDER * UP * cell(LEVELS - 1) < ground + HIGHEST * crest + 60; }
    private static final float UNDER = .75f;
    /** Seconds the memory is kept after the last front, for the next burst of the same raid. */
    private static final double KEPT = 30;
    private double asked = -1e9;
    boolean on() { return of != 0 && e.time < until; }

    /** A part of a step: they wake where the front comes and go with its air. */
    void step(float dt, Waves waves) {
        if (!on()) { fresh = true; return; }
        if (fresh) { fresh = false; for (int b : new int[]{of, lists}) { GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, b); GL43C.glClearBufferData(GL43C.GL_SHADER_STORAGE_BUFFER, GL30C.GL_R32UI, GL30C.GL_RED_INTEGER, GL11C.GL_UNSIGNED_INT, (ByteBuffer) null); } }
        e.air(grains, dt); pages(grains); grains.f3("EYE", e.eyeX, e.eyeY, e.eyeZ); waves.use(grains, e.time, e.time + dt); MatterGl.read(0, e.u); MatterGl.read(1, e.a); bind();
        if (unlisted) { unlisted = false; list(3); for (int l = 0; l < LEVELS; l++) { lattice(l); all(l, 5); } listed(); }
        list(3); for (int l = 0; l < LEVELS; l++) {
            lattice(l); grains.f("FAR", reach(l)); grains.f4("WINDOW", 0, 0, 0, cell(l)); awake(l, 0);
            if (waves.over(e.time, e.time + dt, e.eyeX, e.eyeZ, .71 * WIDE[l] * APART * cell(l))) { GL42C.glMemoryBarrier(GL43C.GL_SHADER_STORAGE_BARRIER_BIT); all(l, 2); }
        }
        listed(); leave(); MatterGl.mark("grains");
    }

    /** Begins the other list (3) or counts its groups (4). */
    private void list(int what) { grains.i("ALL", first[LEVELS]); GL20C.glUniform2i(grains.at("LISTS"), half, 1 - half); grains.i("WHAT", what); MatterGl.run(1, 1, 1); GL42C.glMemoryBarrier(GL43C.GL_SHADER_STORAGE_BARRIER_BIT); }
    /** The other list is whole, and holds from here on. */
    private void listed() { GL42C.glMemoryBarrier(GL43C.GL_SHADER_STORAGE_BARRIER_BIT); list(4); GL42C.glMemoryBarrier(GL43C.GL_SHADER_STORAGE_BARRIER_BIT | GL42C.GL_COMMAND_BARRIER_BIT); half = 1 - half; GL20C.glUniform2i(grains.at("LISTS"), half, 1 - half); }
    private void all(int l, int what) { grains.i("WHAT", what); MatterGl.run((first[l + 1] - first[l]) / 64, 1, 1); }
    private void awake(int l, int what) { grains.i("WHAT", what); MatterGl.run(lists, 16L * (LEVELS * half + l)); }

    /** The engine's own at the place the lists had: the air's passes find it there. */
    private void leave() { GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 4, e.edges); }
    private void bind() { GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 4, lists); GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 3, of); GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 7, sums); }

    private void lattice(int l) { GL20C.glUniform4i(grains.at("LATTICE"), WIDE[l], TALL[l], first[l], l); grains.f("SPACE", APART * cell(l)); }

    private void pages(MatterGl.Program q) { GL30C.glUniform3iv(q.at("PLO"), e.low); MatterGl.read(4, e.page); }

    /** The lowest and the highest ground in a window: by that of the burst and of the eye alone a valley beside a hill was cut off below, and a hill beside a valley above. */
    private float[] land(int l) {
        float half = .5f * ACROSS * cell(l), at = e.blocks.height(e.eyeX, e.eyeZ), low = at, high = at;
        for (int i = 0; i < 24; i++) { double a = i * Math.PI / 4, r = half * (1 + i / 8) / 3; float g = e.blocks.height((float) (e.eyeX + r * Math.cos(a)), (float) (e.eyeZ + r * Math.sin(a))); low = Math.min(low, g); high = Math.max(high, g); }
        return new float[]{low, high};
    }

    /** One window of the step's solution, a work of its own: all of them in one frame would be seen. */
    void gather(int l) {
        if (fresh) return; if (l == 0) { made = 0; while (made == shown[0] || made == shown[1]) made++; } if (made < 0) return;
        float c = cell(l), land[] = land(l), low = Math.max(Math.min(land[0], e.eyeY - 2) - 4 * c, e.eyeY - UNDER * UP * c), snap = 8 * c; float[] w = {(float) Math.floor((e.eyeX - .5f * ACROSS * c) / snap) * snap, (float) Math.floor(low / c) * c, (float) Math.floor((e.eyeZ - .5f * ACROSS * c) / snap) * snap, c};
        int k = LEVELS * made + l, high = Math.clamp((int) Math.ceil((Math.max(e.eyeY, land[1]) + HIGHEST * crest - w[1]) / c / 8), 1, UP / 8); System.arraycopy(w, 0, windows, 4 * k, 4); tops[k] = high * 8f / UP;
        GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, sums); GL43C.glClearBufferData(GL43C.GL_SHADER_STORAGE_BUFFER, GL30C.GL_R32UI, GL30C.GL_RED_INTEGER, GL11C.GL_UNSIGNED_INT, (ByteBuffer) null);
        GL42C.glMemoryBarrier(GL42C.GL_BUFFER_UPDATE_BARRIER_BIT | GL43C.GL_SHADER_STORAGE_BARRIER_BIT); bind();
        grains.use(); lattice(l); grains.f4("WINDOW", w[0], w[1], w[2], c); GL20C.glUniform3i(grains.at("SIDE"), ACROSS, UP, ACROSS); awake(l, 1); leave();
        GL42C.glMemoryBarrier(GL43C.GL_SHADER_STORAGE_BARRIER_BIT); MatterGl.mark("splat");
        float s = APART * c; gather.use(); GL20C.glUniform3i(gather.at("SIDE"), ACROSS, UP, ACROSS); gather.f("NORM", s * s * .8f * crest / TALL[l] / (c * c * c) / 256);
        GL42C.glBindImageTexture(0, density, 0, true, 0, GL15C.GL_WRITE_ONLY, GL30C.GL_R16F); MatterGl.run(ACROSS / 8, UP / 8, ACROSS / 8); MatterGl.barrier(); MatterGl.mark("density"); MatterGl.read(0, density);
        mean.use(); for (int n = 1; n < MEANS && c * (1 << n - 1) < ASKED; n++) {
            int x = ACROSS >> n, y = UP >> n; mean.i("LEVEL", n); GL20C.glUniform3i(mean.at("SIDE"), x, y, x); GL42C.glBindImageTexture(0, density, n, true, 0, GL15C.GL_WRITE_ONLY, GL30C.GL_R16F);
            MatterGl.run((x + 7) / 8, (y + 7) / 8, (x + 7) / 8); MatterGl.barrier();
        }
        MatterGl.mark("means");
        told.use(); pages(told); GL20C.glUniform3i(told.at("SIDE"), ACROSS, UP, ACROSS); told.f4("WINDOW", w[0], w[1], w[2], c); told.i("LAYER", l); told.i("SLOT", made);
        GL42C.glBindImageTexture(0, window, 0, true, 0, GL15C.GL_WRITE_ONLY, GL30C.GL_RG8); MatterGl.run(ACROSS / 8, high, ACROSS / 8); MatterGl.barrier(); MatterGl.mark("gather");
        // their shade on each other, in cells twice as wide: by the light of the last picture
        float[] key = e.picture.key; shade.use(); MatterGl.read(1, window); GL20C.glUniform3i(shade.at("SIDE"), ACROSS / 2, UP / 2, ACROSS / 2); shade.f4("WINDOW", w[0], w[1], w[2], c); shade.f3("WIDTH", ACROSS, UP, ACROSS); shade.f3("KEY", key[0], key[1], key[2]); shade.i("LAYER", l); shade.i("SLOT", made);
        GL42C.glBindImageTexture(0, shaded, 0, true, 0, GL15C.GL_WRITE_ONLY, GL30C.GL_R8); MatterGl.run(ACROSS / 16, (high + 1) / 2, ACROSS / 16); MatterGl.barrier(); MatterGl.mark("gather");
    }
    /** So many crests over the eye at most the dust is told. */
    private static final float HIGHEST = 1.7f;

    /** The step's solution is the picture's later one from here on, in its half {@code late}. */
    void show(int late) { shown[late] = made; made = -1; }

    /** For a kept state (the lab's): the buffer of all grains, its bytes, and until when some live and how high the crest was. */
    int buffer() { make(); return of; }
    int bytes() { return 16 * first[LEVELS]; }
    double[] alive() { return new double[]{until, crest}; }
    void alive(double[] was) { until = was[0]; crest = (float) was[1]; fresh = false; unlisted = true; }

    /** What the march asks them. */
    void tell(MatterGl.Program q) {
        float[] w = new float[8 * LEVELS], high = new float[2 * LEVELS]; for (int h = 0; h < 2; h++) if (shown[h] >= 0) { System.arraycopy(windows, 4 * LEVELS * shown[h], w, 4 * LEVELS * h, 4 * LEVELS); System.arraycopy(tops, LEVELS * shown[h], high, LEVELS * h, LEVELS); }
        GL20C.glUniform4fv(q.at("WINDOWS"), w); GL20C.glUniform1fv(q.at("TOLDUP"), high); q.f2("SHOWN", shown[0], shown[1]); q.f3("WIDTH", ACROSS, UP, ACROSS); MatterGl.read(12, window); MatterGl.read(13, shaded);
        float over = Math.clamp((e.eyeY - e.blocks.height(e.eyeX, e.eyeZ)) / Math.max(crest, 1), 0, 1); q.f("INMURK", on() ? 1 - over * over * (3 - 2 * over) : 0);
    }
}
