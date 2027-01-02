package ua.zentix.matter;

import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.system.MemoryUtil;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What each pass of a step makes and loses of soot, fine and coarse dust, m²: the sums of the finest cells there are before and after it, and where. A brick's
 * own balance is what it holds after a pass of the transport, less what it held before and what crossed its sides; what a new brick has over the
 * cells of its parent it takes the place of, and what the parent has over a brick that goes.
 */
final class Balance implements MatterEngine.Watch {
    static final int KINDS = 3;
    private static final int PAD = MatterEngine.PAD;
    private final MatterEngine e; private final FloatBuffer now; private float[] was = {}, is = {}; private Brick[] had = {};
    private double[] leaves = new double[KINDS];
    /** By pass: change of soot, fine, coarse; what single bricks made; what they lost. */
    final Map<String, double[]> passes = new LinkedHashMap<>();
    /** By brick and pass: what it made of soot and fine dust, m²; lost: below zero. */
    final Map<String, Double> places = new HashMap<>();

    Balance(MatterEngine e) { this.e = e; now = MemoryUtil.memAllocFloat(e.ax * PAD * e.ay * PAD * e.az * PAD * 4); was = new float[now.capacity()]; is = new float[now.capacity()]; e.watch = this; }

    void close() { e.watch = null; MemoryUtil.memFree(now); }

    private int cell(int slot, int x, int y, int z) { return 4 * (slot % e.ax * PAD + 1 + x + e.ax * PAD * (slot / e.ax % e.ay * PAD + 1 + y + e.ay * PAD * (slot / (e.ax * e.ay) * PAD + 1 + z))); }

    private static double volume(int level) { return MatterGrid.ACROSS[level] * MatterGrid.ACROSS[level] * MatterGrid.UP[level]; }

    private static int up(Brick b) { return b.level == 0 ? 1 : MatterGrid.ratioUp(b.level - 1); }

    private static boolean covered(Brick b, int x, int y, int z) { return b.kids > 0 && b.child[(x >> 3) + 2 * (y * up(b) >> 4) + 4 * (z >> 3)] != null; }

    /** Of a brick's cells, or those a finer brick stands in the place of ({@code octant} of its children; -1: all). */
    private double[] sum(float[] of, Brick b, int octant) {
        double[] s = new double[KINDS]; double v = volume(b.level); int up = up(b);
        for (int z = 0; z < 16; z++) for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            if (octant >= 0 && (x >> 3) + 2 * (y * up >> 4) + 4 * (z >> 3) != octant) continue;
            int k = cell(b.slot, x, y, z); for (int i = 0; i < KINDS; i++) s[i] += of[k + i] * v;
        }
        return s;
    }

    /** All in the finest cells there are. */
    private double[] leaves(float[] of) {
        double[] s = new double[KINDS];
        for (Brick b : e.grid.at) if (b != null) { double v = volume(b.level); for (int z = 0; z < 16; z++) for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) if (!covered(b, x, y, z)) { int k = cell(b.slot, x, y, z); for (int i = 0; i < KINDS; i++) s[i] += of[k + i] * v; } }
        return s;
    }

    private void place(Brick b, String pass, double[] made, double[] t) {
        double d = made[0] + made[1]; for (int i = 0; i < KINDS; i++) t[(made[i] > 0 ? KINDS : 2 * KINDS) + i] += made[i];
        if (d != 0) places.merge(String.format(Locale.ROOT, "%s level %d at %d/%d/%d%s%s%s", pass, b.level, (int) (b.x * 16 * MatterGrid.ACROSS[b.level]), (int) (b.y * 16 * MatterGrid.UP[b.level]), (int) (b.z * 16 * MatterGrid.ACROSS[b.level]), b.walls ? " walled" : "", b.roofed ? " roofed" : "", b.kids > 0 ? " kids " + b.kids : ""), d, Double::sum);
    }

    @Override
    public void after(String pass, int m, int n) {
        // the passes go on with what is bound
        int bound = GL11C.glGetInteger(GL12C.GL_TEXTURE_BINDING_3D), buffer = GL11C.glGetInteger(GL43C.GL_SHADER_STORAGE_BUFFER_BINDING); look(pass, m, n);
        GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, bound); GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, buffer);
    }

    private void look(String pass, int m, int n) {
        GL42C.glMemoryBarrier(GL42C.GL_ALL_BARRIER_BITS); now.clear(); GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, m); GL11C.glGetTexImage(GL12C.GL_TEXTURE_3D, 0, GL11C.GL_RGBA, GL11C.GL_FLOAT, now); now.get(0, is);
        double[] all = leaves(is), t = passes.computeIfAbsent(pass, k -> new double[3 * KINDS]); for (int i = 0; i < KINDS; i++) t[i] += all[i] - leaves[i];
        if (pass.equals("bricks")) bricks(t); else if (pass.length() == 1) crossed(pass, pass.charAt(0) - 'x', t);
        float[] s = was; was = is; is = s; leaves = all; had = e.grid.at.clone();
    }

    private void bricks(double[] t) {
        java.util.Set<Brick> old = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()), new_ = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (Brick b : had) if (b != null) old.add(b); for (Brick b : e.grid.at) if (b != null) new_.add(b);
        for (Brick b : new_) if (!old.contains(b) && b.parent != null) { double[] a = sum(is, b, -1), p = sum(is, b.parent, b.octant); for (int i = 0; i < KINDS; i++) a[i] -= p[i]; place(b, "born", a, t); }
        for (Brick b : old) if (!new_.contains(b) && b.parent != null && new_.contains(b.parent)) { double[] a = sum(was, b, -1), p = sum(is, b.parent, b.octant); for (int i = 0; i < KINDS; i++) a[i] = p[i] - a[i]; place(b, "gone", a, t); }
    }

    private void crossed(String pass, int axis, double[] t) {
        int slots = e.grid.slots; IntBuffer f = MemoryUtil.memAllocInt(slots * 2 * 256 * 4), l = MemoryUtil.memAllocInt(slots * 8); int a1 = (axis + 1) % 3, a2 = (axis + 2) % 3;
        GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, e.edges); GL15C.glGetBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, 0, f); GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, e.live); GL15C.glGetBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, 0, l);
        double[][][] side = new double[slots][][];
        for (Brick b : e.grid.at) if (b != null) {
            double[][] q = side[b.slot] = new double[2][KINDS]; double v = volume(b.level); int[] c = new int[3];
            for (int s = 0; s < 2; s++) for (int i = 0; i < 256; i++) {
                c[a1] = i & 15; c[a2] = i >> 4; boolean awake = false; for (int k = 0; k < 4; k++) { c[axis] = 4 * k; int o = (c[0] >> 2) + 4 * (c[1] >> 2) + 16 * (c[2] >> 2); awake |= (l.get(8 * b.slot + 4 + (o >> 5)) >> (o & 31) & 1) != 0; }
                if (!awake) continue;
                int at = 4 * ((b.slot * 2 + s) * 256 + i), x = f.get(at), y = f.get(at + 1); q[s][0] += Float.float16ToFloat((short) x) * v; q[s][1] += Float.float16ToFloat((short) (x >>> 16)) * v; q[s][2] += Float.float16ToFloat((short) y) * v;
            }
        }
        for (Brick b : e.grid.at) if (b != null) {
            double[] a = sum(is, b, -1), p = sum(was, b, -1); for (int i = 0; i < KINDS; i++) a[i] -= p[i] + side[b.slot][0][i] - side[b.slot][1][i]; place(b, pass, a, t);
            Brick next = b.near[axis == 0 ? 14 : axis == 1 ? 16 : 22]; if (next == null) continue;
            double[] g = new double[KINDS]; for (int i = 0; i < KINDS; i++) g[i] = side[next.slot][0][i] - side[b.slot][1][i]; place(b, "side " + pass, g, passes.computeIfAbsent("side " + pass, k -> new double[3 * KINDS]));
        }
        MemoryUtil.memFree(f); MemoryUtil.memFree(l);
    }

    /** The table since it was printed last, m², and the places that made and lost most. */
    void print(String head, int most) {
        System.out.println("BALANCE " + head + ": soot " + Math.round(leaves[0]) + ", fine " + Math.round(leaves[1]) + ", coarse " + Math.round(leaves[2]));
        passes.forEach((k, v) -> { double top = 0; for (double x : v) top = Math.max(top, Math.abs(x)); if (top >= .005) System.out.printf(Locale.ROOT, "  %-8s changed %9.2f %9.2f %9.2f  bricks made %9.2f %9.2f %9.2f  lost %9.2f %9.2f %9.2f%n", k, v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7], v[8]); });
        List<Map.Entry<String, Double>> l = new ArrayList<>(places.entrySet()); l.sort((x, y) -> Double.compare(Math.abs(y.getValue()), Math.abs(x.getValue())));
        for (var x : l.subList(0, Math.min(most, l.size()))) System.out.printf(Locale.ROOT, "    %9.2f %s%n", x.getValue(), x.getKey());
        passes.clear(); places.clear();
    }
}
