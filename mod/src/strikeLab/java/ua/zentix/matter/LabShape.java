package ua.zentix.matter;

import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;

import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Locale;

/**
 * What a cloud looks like in numbers, for one moment beside the same of another run: how thick it stands before the sky seen from the south and from the west, {@link #SIDE} by {@link #SIDE} places {@link #STEP} m wide, the burst's own foot in the
 * middle of the lowest row, and the room it fills. Smoke, dust and drops alike, by their extinction.
 */
record LabShape(double t, float[][] deep, double[] room) {
    static final int SIDE = 512; static final double STEP = 16;
    /** A ray through this much of it no longer shows what is behind (e⁻¹ of the light is left); a cell is a part of the cloud from so much on, 1/m: a kilometre of it does the same. */
    private static final double PLAIN = 1, THIN = .001;
    /** Under this height, m, lies the dust of the wave. */
    private static final double FOOT = 200;

    /** The share of the outline two runs of one burst may part by: 100 kt at 60 and 15 frames a second do by .009 at 10 s and .008 at 20, two seeds by .008 at 20. */
    private static final double APART = .02;

    static LabShape of(MatterEngine e, double t, double x0, double z0, double base) {
        float[][] deep = new float[2][SIDE * SIDE]; double[] room = new double[SIDE]; java.nio.FloatBuffer all = org.lwjgl.system.MemoryUtil.memAllocFloat(e.ax * MatterEngine.PAD * e.ay * MatterEngine.PAD * e.az * MatterEngine.PAD * 4); float[] sum = new float[all.capacity() / 4];
        for (int half = 0; half < 2; half++) { GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, half == 0 ? e.m : e.n); GL11C.glGetTexImage(GL12C.GL_TEXTURE_3D, 0, GL11C.GL_RGBA, GL11C.GL_FLOAT, all); for (int i = 0; i < sum.length; i++) sum[i] += half == 0 ? all.get(4 * i) + all.get(4 * i + 1) + all.get(4 * i + 2) : all.get(4 * i); }
        org.lwjgl.system.MemoryUtil.memFree(all);
        for (Brick b : e.grid.at) if (b != null) {
            double w = MatterGrid.ACROSS[b.level], h = MatterGrid.UP[b.level]; int up = b.level == 0 ? 1 : MatterGrid.ratioUp(b.level - 1);
            for (int z = 0; z < 16; z++) for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                if (b.child[(x >> 3) + 2 * (y * up >> 4) + 4 * (z >> 3)] != null) continue;
                float s = sum[b.slot % e.ax * MatterEngine.PAD + 1 + x + e.ax * MatterEngine.PAD * (b.slot / e.ax % e.ay * MatterEngine.PAD + 1 + y + e.ay * MatterEngine.PAD * (b.slot / (e.ax * e.ay) * MatterEngine.PAD + 1 + z))]; if (!(s > 0)) continue;
                double low = (b.y * 16 + y) * h - base, east = (b.x * 16 + x) * w - x0 + SIDE * STEP / 2, south = (b.z * 16 + z) * w - z0 + SIDE * STEP / 2;
                if (s > THIN && low + h > SIDE * STEP) throw new IllegalStateException("the cloud is higher than the " + SIDE * STEP + " m that are measured");
                lay(deep[0], east, w, low, h, s * w); lay(deep[1], south, w, low, h, s * w);
                if (s > THIN) for (int j = (int) Math.max(low / STEP, 0); j < SIDE && j * STEP < low + h; j++) room[j] += w * w * Math.max(Math.min(low + h, (j + 1) * STEP) - Math.max(low, j * STEP), 0);
            }
        }
        LabShape r = new LabShape(t, deep, room); System.out.println(r); return r;
    }

    /** A cell's extinction by its depth goes to the places it covers, by the share of each. */
    private static void lay(float[] on, double x, double w, double y, double h, double much) {
        for (int j = (int) Math.max(Math.floor(y / STEP), 0); j < SIDE && j * STEP < y + h; j++) for (int i = (int) Math.max(Math.floor(x / STEP), 0); i < SIDE && i * STEP < x + w; i++)
            on[j * SIDE + i] += (float) (much * (Math.min(x + w, (i + 1) * STEP) - Math.max(x, i * STEP)) * (Math.min(y + h, (j + 1) * STEP) - Math.max(y, j * STEP)) / STEP / STEP);
    }

    private boolean plain(int side, int i, int j) { return deep[side][j * SIDE + i] > PLAIN; }

    /** How high it stands, m. */
    double top() { int j = SIDE - 1; while (j > 0 && wide(0, j) + wide(1, j) == 0) j--; return (j + 1) * STEP; }

    /** Its width at a row, m. */
    double wide(int side, int j) { int n = 0; for (int i = 0; i < SIDE; i++) if (plain(side, i, j)) n++; return n * STEP; }

    /** The mean of both sides' widest row of the upper half, m. */
    double cap() { double all = 0; for (int s = 0; s < 2; s++) { double most = 0; for (int j = (int) (top() / 2 / STEP); j < SIDE; j++) most = Math.max(most, wide(s, j)); all += most / 2; } return all; }

    /** The mean width between .15 and .35 of its height, m, above the wave's dust. */
    double stem() { double all = 0; int n = 0; for (int j = (int) (Math.max(.15 * top(), FOOT) / STEP); j <= Math.max(.35 * top(), FOOT) / STEP; j++, n++) all += (wide(0, j) + wide(1, j)) / 2; return all / n; }

    /** The room it fills above the wave's dust, km³. */
    double room_() { double all = 0; for (int j = (int) (FOOT / STEP); j < SIDE; j++) all += room[j]; return all / 1e9; }

    /** The share of the outline, above the wave's dust, that only one of the two has, of what either has. */
    double apart(LabShape o) {
        int one = 0, both = 0; for (int s = 0; s < 2; s++) for (int j = (int) (FOOT / STEP); j < SIDE; j++) for (int i = 0; i < SIDE; i++) { boolean a = plain(s, i, j), b = o.plain(s, i, j); if (a != b) one++; if (a || b) both++; } return both == 0 ? 0 : one / (double) both;
    }

    /** Says how far this is from the same moment of another run; false: farther than {@link #APART}. */
    boolean like(LabShape o) {
        double off = apart(o); boolean good = off < APART; System.out.printf(Locale.ROOT, "%s: at %.2f s, the other at %.2f: %.1f %% of the outline is of one alone; top %+.1f %%, cap %+.1f, stem %+.1f, room %+.1f%n", good ? "like" : "FAILED like", t, o.t, 100 * off,
                100 * (top() / o.top() - 1), 100 * (cap() / o.cap() - 1), 100 * (stem() / o.stem() - 1), 100 * (room_() / o.room_() - 1)); return good;
    }

    static LabShape read(File from) throws IOException {
        java.nio.FloatBuffer d = java.nio.ByteBuffer.wrap(java.nio.file.Files.readAllBytes(from.toPath())).order(java.nio.ByteOrder.LITTLE_ENDIAN).asFloatBuffer(); float[][] deep = new float[2][SIDE * SIDE]; double[] room = new double[SIDE];
        for (float[] f : deep) d.get(f); for (int i = 0; i < SIDE; i++) room[i] = d.get(); return new LabShape(d.hasRemaining() ? d.get() : Double.NaN, deep, room);
    }

    @Override public String toString() { return String.format(Locale.ROOT, "SHAPE %.2f s: top %.0f m, cap %.0f, stem %.0f, room %.3f km3", t, top(), cap(), stem(), room_()); }

    void write(File to) throws IOException {
        java.nio.ByteBuffer d = java.nio.ByteBuffer.allocate(4 * (2 * SIDE * SIDE + SIDE + 1)).order(java.nio.ByteOrder.LITTLE_ENDIAN); for (float[] f : deep) for (float v : f) d.putFloat(v); for (double v : room) d.putFloat((float) v); d.putFloat((float) t);
        try (DataOutputStream o = new DataOutputStream(new FileOutputStream(to))) { o.write(d.array()); }
    }
}
