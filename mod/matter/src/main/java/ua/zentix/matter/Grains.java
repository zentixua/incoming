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
    private final MatterEngine e; private final MatterGl.Program grains = MatterGl.program("grains"), gather = MatterGl.program("gather"), told = MatterGl.program("gather", "TOLD_1"), mean = MatterGl.program("gather", "MEAN_1");
    private final int[] first = new int[LEVELS + 1]; private int of, sums, density, window;       // of: 0: not made yet
    /** The card has no room for them: the wave is the cells' alone. */
    private boolean none;
    /** Low corner and cell of the windows by slot, and the share of their height that is worked out: the dust does not reach higher. */
    private final float[] windows = new float[4 * LEVELS * SLOTS], tops = new float[LEVELS * SLOTS];
    /** The slot of the picture's halves, and the one that is made; -1: none. */
    private final int[] shown = {-1, -1}; private int made = -1;
    /** Checks: the picture without them. */
    private static final boolean OFF = "false".equals(System.getProperty("matter.grains"));
    private double until = -1e9; private float crest = 25; private boolean fresh = true;

    Grains(MatterEngine engine) {
        e = engine; for (int l = 0; l < LEVELS; l++) first[l + 1] = first[l] + (WIDE[l] * WIDE[l] * TALL[l] + 63) / 64 * 64;
        constants();
    }

    /** Its memory, 176 MB: made when a front that throws is told, seconds before its dust comes, and not for the smoke of a drone. */
    private void make() {
        if (of != 0 || none) return; MatterGl.forgetErrors();
        of = MatterGl.buffer(GL43C.GL_SHADER_STORAGE_BUFFER, 16L * first[LEVELS], GL15C.GL_DYNAMIC_COPY); sums = MatterGl.buffer(GL43C.GL_SHADER_STORAGE_BUFFER, 4L * ACROSS * UP * ACROSS, GL15C.GL_DYNAMIC_COPY);
        window = MatterGl.volume(GL30C.GL_RG8, ACROSS * SLOTS, UP, ACROSS * LEVELS, true);
        density = MatterGl.texture(GL11C.glGenTextures(), GL30C.GL_R16F, ACROSS * UP * ACROSS * 8L / 7); GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, density); GL42C.glTexStorage3D(GL12C.GL_TEXTURE_3D, MEANS, GL30C.GL_R16F, ACROSS, UP, ACROSS);
        GL11C.glTexParameteri(GL12C.GL_TEXTURE_3D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_LINEAR_MIPMAP_LINEAR); GL11C.glTexParameteri(GL12C.GL_TEXTURE_3D, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_LINEAR);
        for (int a : new int[]{GL11C.GL_TEXTURE_WRAP_S, GL11C.GL_TEXTURE_WRAP_T, GL12C.GL_TEXTURE_WRAP_R}) GL11C.glTexParameteri(GL12C.GL_TEXTURE_3D, a, GL12C.GL_CLAMP_TO_EDGE);
        if (GL11C.glGetError() != 0) { close(); none = true; }
    }

    void constants() { e.pictured(grains); e.pictured(gather); e.pictured(told); e.pictured(mean); }
    void close() { if (of != 0) { MatterGl.free(density, window); MatterGl.freeBuffers(of, sums); of = window = 0; } }

    private static float cell(int l) { return CELL * (1 << l); }
    private static float reach(int l) { return .5f * ACROSS * cell(l) + 12; }

    /** A step begins: whether a throwing front comes near enough to the eye to wake them. */
    void comes(Waves waves) { if (!OFF && waves.throwing()) make(); float c = of == 0 ? 0 : waves.crest(e.time, e.eyeX, e.eyeZ, 1.5f * reach(LEVELS - 1)); if (c > 0) { until = e.time + LAST; crest = c; } }
    boolean on() { return of != 0 && e.time < until; }

    /** A part of a step: they wake where the front comes and go with its air. */
    void step(float dt, Waves waves) {
        if (!on()) { fresh = true; return; }
        if (fresh) { fresh = false; GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, of); GL43C.glClearBufferData(GL43C.GL_SHADER_STORAGE_BUFFER, GL30C.GL_R32UI, GL30C.GL_RED_INTEGER, GL11C.GL_UNSIGNED_INT, (ByteBuffer) null); }
        e.air(grains, dt); pages(grains); grains.i("WHAT", 0); grains.i("FIRST", 0); grains.f3("EYE", e.eyeX, e.eyeY, e.eyeZ); waves.use(grains, e.time, e.time + dt); MatterGl.read(0, e.u); MatterGl.read(1, e.a); bind();
        for (int l = 0; l < LEVELS; l++) { lattice(l); grains.f("FAR", reach(l)); grains.f4("WINDOW", 0, 0, 0, cell(l)); MatterGl.run((first[l + 1] - first[l]) / 64, 1, 1); }
        GL42C.glMemoryBarrier(GL43C.GL_SHADER_STORAGE_BARRIER_BIT); MatterGl.mark("grains");
    }

    private void bind() { GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 3, of); GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 7, sums); }

    private void lattice(int l) { GL20C.glUniform4i(grains.at("LATTICE"), WIDE[l], TALL[l], first[l], l); grains.f("SPACE", APART * cell(l)); }

    private void pages(MatterGl.Program q) { GL30C.glUniform3iv(q.at("PLO"), e.low); MatterGl.read(4, e.page); }

    /** One window of the step's solution, a work of its own: all of them in one frame would be seen. */
    void gather(int l) {
        if (fresh) return; if (l == 0) { made = 0; while (made == shown[0] || made == shown[1]) made++; } if (made < 0) return;
        float c = cell(l), low = Math.max(Math.min(e.law.ground, e.eyeY - 2) - 4 * c, e.eyeY - .75f * UP * c), snap = 8 * c; float[] w = {(float) Math.floor((e.eyeX - .5f * ACROSS * c) / snap) * snap, (float) Math.floor(low / c) * c, (float) Math.floor((e.eyeZ - .5f * ACROSS * c) / snap) * snap, c};
        int k = LEVELS * made + l, high = Math.clamp((int) Math.ceil((e.eyeY + HIGHEST * crest - w[1]) / c / 8), 1, UP / 8); System.arraycopy(w, 0, windows, 4 * k, 4); tops[k] = high * 8f / UP;
        GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, sums); GL43C.glClearBufferData(GL43C.GL_SHADER_STORAGE_BUFFER, GL30C.GL_R32UI, GL30C.GL_RED_INTEGER, GL11C.GL_UNSIGNED_INT, (ByteBuffer) null);
        GL42C.glMemoryBarrier(GL42C.GL_BUFFER_UPDATE_BARRIER_BIT | GL43C.GL_SHADER_STORAGE_BARRIER_BIT); bind();
        grains.use(); grains.i("WHAT", 1); grains.i("FIRST", 0); lattice(l); grains.f4("WINDOW", w[0], w[1], w[2], c); GL20C.glUniform3i(grains.at("SIDE"), ACROSS, UP, ACROSS); MatterGl.run((first[l + 1] - first[l]) / 64, 1, 1);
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
    }
    /** So many crests over the eye at most the dust is told. */
    private static final float HIGHEST = 1.7f;

    /** The step's solution is the picture's later one from here on, in its half {@code late}. */
    void show(int late) { shown[late] = made; made = -1; }

    /** For a kept state (the lab's): the buffer of all grains, its bytes, and until when some live and how high the crest was. */
    int buffer() { make(); return of; }
    int bytes() { return 16 * first[LEVELS]; }
    double[] alive() { return new double[]{until, crest}; }
    void alive(double[] was) { until = was[0]; crest = (float) was[1]; fresh = false; }

    /** What the march asks them. */
    void tell(MatterGl.Program q) {
        float[] w = new float[8 * LEVELS], high = new float[2 * LEVELS]; for (int h = 0; h < 2; h++) if (shown[h] >= 0) { System.arraycopy(windows, 4 * LEVELS * shown[h], w, 4 * LEVELS * h, 4 * LEVELS); System.arraycopy(tops, LEVELS * shown[h], high, LEVELS * h, LEVELS); }
        GL20C.glUniform4fv(q.at("WINDOWS"), w); GL20C.glUniform1fv(q.at("TOLDUP"), high); q.f2("SHOWN", shown[0], shown[1]); q.f3("WIDTH", ACROSS, UP, ACROSS); MatterGl.read(12, window);
        float over = Math.clamp((e.eyeY - e.blocks.height(e.eyeX, e.eyeZ)) / Math.max(crest, 1), 0, 1); q.f("INMURK", on() ? 1 - over * over * (3 - 2 * over) : 0);
    }
}
