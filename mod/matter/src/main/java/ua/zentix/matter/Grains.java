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
    /** Of each level: grains across and up its lattice; the cell of its window, m; metres between grains, by that cell. */
    private static final int[] WIDE = {208, 176, 176, 176}, TALL = {56, 32, 18, 10}; private static final float CELL = .3f, APART = 1.3f;
    /** Seconds after the last throw for which some live yet ({@code LIVES}). */
    private static final double LAST = 8;
    private final MatterEngine e; private final MatterGl.Program grains = MatterGl.program("grains"), gather = MatterGl.program("gather");
    private final int[] first = new int[LEVELS + 1]; private final int of, sums, density, window;
    /** Low corner and cell of the windows, the earlier solution's half and the later's as the volume has them. */
    private final float[] windows = new float[8 * LEVELS];
    /** Checks: the picture without them. */
    private static final boolean OFF = "false".equals(System.getProperty("matter.grains"));
    private double until = -1e9; private float crest = 25; private boolean fresh = true;

    Grains(MatterEngine engine) {
        e = engine; for (int l = 0; l < LEVELS; l++) first[l + 1] = first[l] + (WIDE[l] * WIDE[l] * TALL[l] + 63) / 64 * 64;
        of = MatterGl.buffer(GL43C.GL_SHADER_STORAGE_BUFFER, 16L * first[LEVELS], GL15C.GL_DYNAMIC_COPY); sums = MatterGl.buffer(GL43C.GL_SHADER_STORAGE_BUFFER, 4L * ACROSS * UP * ACROSS, GL15C.GL_DYNAMIC_COPY);
        window = MatterGl.volume(GL30C.GL_RG16F, ACROSS, UP, ACROSS * 2 * LEVELS, true);
        density = MatterGl.texture(GL11C.glGenTextures(), GL30C.GL_R16F, ACROSS * UP * ACROSS * 8L / 7); GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, density); GL42C.glTexStorage3D(GL12C.GL_TEXTURE_3D, 6, GL30C.GL_R16F, ACROSS, UP, ACROSS);
        GL11C.glTexParameteri(GL12C.GL_TEXTURE_3D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_LINEAR_MIPMAP_LINEAR); GL11C.glTexParameteri(GL12C.GL_TEXTURE_3D, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_LINEAR);
        for (int a : new int[]{GL11C.GL_TEXTURE_WRAP_S, GL11C.GL_TEXTURE_WRAP_T, GL12C.GL_TEXTURE_WRAP_R}) GL11C.glTexParameteri(GL12C.GL_TEXTURE_3D, a, GL12C.GL_CLAMP_TO_EDGE);
        constants();
    }

    void constants() { e.pictured(grains); e.pictured(gather); }
    void close() { MatterGl.free(density, window); MatterGl.freeBuffers(of, sums); }

    /** A throwing front runs, its crest so high, m. */
    void thrown(float crest) { if (OFF) return; until = e.time + LAST; this.crest = crest; }
    boolean on() { return e.time < until; }

    private float cell(int l) { return CELL * (1 << l); }

    /** A part of a step: they wake where the front comes and go with its air. */
    void step(float dt, Waves waves) {
        if (!on()) { fresh = true; return; }
        if (fresh) { fresh = false; GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, of); GL43C.glClearBufferData(GL43C.GL_SHADER_STORAGE_BUFFER, GL30C.GL_R32UI, GL30C.GL_RED_INTEGER, GL11C.GL_UNSIGNED_INT, (ByteBuffer) null); }
        e.air(grains, dt); pages(grains); grains.i("WHAT", 0); grains.i("FIRST", 0); grains.f3("EYE", e.eyeX, e.eyeY, e.eyeZ); waves.use(grains, e.time, e.time + dt); MatterGl.read(0, e.u); MatterGl.read(1, e.a);
        GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 3, of); GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 7, sums);
        for (int l = 0; l < LEVELS; l++) { lattice(l); grains.f("FAR", .5f * ACROSS * cell(l) + 12); grains.f4("WINDOW", 0, 0, 0, cell(l)); MatterGl.run((first[l + 1] - first[l]) / 64, 1, 1); }
        GL42C.glMemoryBarrier(GL43C.GL_SHADER_STORAGE_BARRIER_BIT); MatterGl.mark("grains");
    }

    private void lattice(int l) { GL20C.glUniform4i(grains.at("LATTICE"), WIDE[l], TALL[l], first[l], l); grains.f("SPACE", APART * cell(l)); }

    private void pages(MatterGl.Program q) { GL30C.glUniform3iv(q.at("PLO"), e.low); MatterGl.read(4, e.page); }

    /** The windows of the solution just made, in the volume's half {@code late}. */
    void gather(int late) {
        for (int l = 0; l < LEVELS; l++) windows[4 * (LEVELS * late + l) + 3] = 0;
        if (!on() || fresh) return;
        for (int l = 0; l < LEVELS; l++) {
            float c = cell(l), low = Math.max(e.law.ground - 4 * c, e.eyeY - .75f * UP * c), snap = 8 * c; float[] w = {(float) Math.floor((e.eyeX - .5f * ACROSS * c) / snap) * snap, (float) Math.floor(low / c) * c, (float) Math.floor((e.eyeZ - .5f * ACROSS * c) / snap) * snap, c};
            System.arraycopy(w, 0, windows, 4 * (LEVELS * late + l), 4);
            GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, sums); GL43C.glClearBufferData(GL43C.GL_SHADER_STORAGE_BUFFER, GL30C.GL_R32UI, GL30C.GL_RED_INTEGER, GL11C.GL_UNSIGNED_INT, (ByteBuffer) null);
            GL42C.glMemoryBarrier(GL42C.GL_BUFFER_UPDATE_BARRIER_BIT | GL43C.GL_SHADER_STORAGE_BARRIER_BIT);
            GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 3, of); GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 7, sums);
            grains.use(); grains.i("WHAT", 1); grains.i("FIRST", 0); lattice(l); grains.f4("WINDOW", w[0], w[1], w[2], c); GL20C.glUniform3i(grains.at("SIDE"), ACROSS, UP, ACROSS); MatterGl.run((first[l + 1] - first[l]) / 64, 1, 1);
            GL42C.glMemoryBarrier(GL43C.GL_SHADER_STORAGE_BARRIER_BIT); MatterGl.mark("splat");
            gather.use(); pages(gather); gather.i("WHAT", 0); GL20C.glUniform3i(gather.at("SIDE"), ACROSS, UP, ACROSS); gather.f4("WINDOW", w[0], w[1], w[2], c); gather.i("LAYER", LEVELS * late + l);
            float s = APART * c; gather.f("NORM", s * s * .8f * crest / TALL[l] / (c * c * c) / 256);
            GL42C.glBindImageTexture(0, density, 0, true, 0, GL15C.GL_WRITE_ONLY, GL30C.GL_R16F); MatterGl.run(ACROSS / 8, UP / 8, ACROSS / 8); MatterGl.barrier();
            MatterGl.read(0, density); GL30C.glGenerateMipmap(GL12C.GL_TEXTURE_3D); gather.i("WHAT", 1); GL42C.glBindImageTexture(0, window, 0, true, 0, GL15C.GL_WRITE_ONLY, GL30C.GL_RG16F);
            MatterGl.run(ACROSS / 8, UP / 8, ACROSS / 8); MatterGl.barrier(); MatterGl.mark("gather");
            if (System.getProperty("matter.grains.dump") != null) dump(l, w);   // TRIAL
        }
    }

    // TRIAL
    private void dump(int l, float[] w) {
        GL11C.glFinish(); GL42C.glMemoryBarrier(GL42C.GL_ALL_BARRIER_BITS); ByteBuffer b = org.lwjgl.BufferUtils.createByteBuffer(4 * ACROSS * UP * ACROSS); GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, density); GL11C.glGetTexImage(GL12C.GL_TEXTURE_3D, 0, GL11C.GL_RED, GL11C.GL_FLOAT, b); byte[] o = new byte[b.capacity()]; b.get(0, o);
        try { java.nio.file.Files.write(java.nio.file.Path.of(System.getProperty("matter.grains.dump"), "g" + l + ".raw"), o); } catch (java.io.IOException x) { throw new java.io.UncheckedIOException(x); } System.out.println("GRAINS window " + l + " " + java.util.Arrays.toString(w));
    }

    /** For a kept state: all grains and how long some live yet. */
    ByteBuffer kept() { ByteBuffer b = org.lwjgl.BufferUtils.createByteBuffer(16 * first[LEVELS] + 16); GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, of); GL15C.glGetBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, 0, b.slice(0, 16 * first[LEVELS])); b.putDouble(16 * first[LEVELS], until).putFloat(16 * first[LEVELS] + 8, crest); return b; }
    void keep(ByteBuffer b) { if (b.capacity() != 16 * first[LEVELS] + 16) return; GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, of); GL15C.glBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, 0, b.slice(0, 16 * first[LEVELS])); until = b.getDouble(16 * first[LEVELS]); crest = b.getFloat(16 * first[LEVELS] + 8); fresh = false; }

    /** What the march asks them. */
    void tell(MatterGl.Program q) { GL20C.glUniform4fv(q.at("WINDOWS"), windows); q.f3("WIDTH", ACROSS, UP, ACROSS); MatterGl.read(12, window); }
}
