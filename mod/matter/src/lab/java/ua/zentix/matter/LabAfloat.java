package ua.zentix.matter;

import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.system.MemoryUtil;

import java.nio.FloatBuffer;
import java.util.ArrayDeque;
import java.util.BitSet;
import java.util.Locale;

/**
 * Matter that comes in clean air away from any: asked after every step, each body of matter that does not reach the ground and had none beside it a step ago. What the air carries was beside its place before, and what a front lifts
 * stands on the ground. A trace is asked for and not what is seen: a source gives over many steps, and once a puff is seen its own trace is there already. A source in the air, as a burst's own cloud, is to have given before the first step asked of.
 * It does not see what comes within {@link #NEAR} places of other matter, nor what begins in fewer than {@link #LEAST} places, one cell 64 m wide.
 */
final class LabAfloat {
    /** Places it is asked at, m across and up, and how many of them there are; a level's cells narrower than that share one. */
    private static final int ACROSS = 32, UP = 8, WIDE = 512, HIGH = 512;
    /** Optical depth of a cell that is a trace of matter; how near one counts as beside, places across and up; the fewest places of a body; height over the ground that a layer on it reaches down to, m. */
    private static final float TRACE = 1e-3f;
    private static final int NEAR = 4, NEAR_UP = 4, LEAST = 8, FOOT = 24;

    private final MatterEngine e; private final FloatBuffer all; private final float ground; private final int x0, z0;
    private BitSet before; private int found;

    /** Round the engine's place {@code x}, {@code z} over even ground of height {@code ground}. */
    LabAfloat(MatterEngine e, float x, float z, float ground) {
        this.e = e; this.ground = ground; all = MemoryUtil.memAllocFloat(e.ax * MatterEngine.PAD * e.ay * MatterEngine.PAD * e.az * MatterEngine.PAD * 4);
        x0 = Math.floorDiv((int) x, ACROSS) - WIDE / 2; z0 = Math.floorDiv((int) z, ACROSS) - WIDE / 2;
    }

    private static int at(int x, int y, int z) { return x + WIDE * (z + WIDE * y); }

    /** After a step; {@code ox}, {@code oz}: the engine's zero in the world. */
    void step(int ox, int oz) {
        BitSet trace = new BitSet(); java.util.Map<Integer, float[]> of = new java.util.HashMap<>(); int foot = Math.floorDiv((int) ground, UP), pad = MatterEngine.PAD;
        GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, e.m); GL11C.glGetTexImage(GL12C.GL_TEXTURE_3D, 0, GL11C.GL_RGBA, GL11C.GL_FLOAT, all);
        for (Brick b : e.grid.at) if (b != null) {
            float w = MatterGrid.ACROSS[b.level], h = MatterGrid.UP[b.level]; int up = b.level == 0 ? 1 : MatterGrid.ratioUp(b.level - 1);
            for (int z = 0; z < 16; z++) for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                if (b.child[(x >> 3) + 2 * (y * up >> 4) + 4 * (z >> 3)] != null) continue;
                int k = 4 * (b.slot % e.ax * pad + 1 + x + e.ax * pad * (b.slot / e.ax % e.ay * pad + 1 + y + e.ay * pad * (b.slot / (e.ax * e.ay) * pad + 1 + z)));
                float d = all.get(k) + all.get(k + 1) + all.get(k + 2), depth = d * w; if (depth < TRACE) continue;
                int xa = (int) Math.floor((b.x * 16 + x) * w / ACROSS) - x0, ya = (int) Math.floor((b.y * 16 + y) * h / UP) - foot, za = (int) Math.floor((b.z * 16 + z) * w / ACROSS) - z0, n = Math.max((int) w / ACROSS, 1), m = Math.max((int) h / UP, 1);
                for (int j = Math.max(ya, 0); j < Math.min(ya + m, HIGH); j++) for (int l = Math.max(za, 0); l < Math.min(za + n, WIDE); l++) for (int i = Math.max(xa, 0); i < Math.min(xa + n, WIDE); i++) {
                    int p = at(i, j, l); trace.set(p); of.merge(p, new float[]{b.level, d}, (a, c) -> a[1] > c[1] ? a : c);
                }
            }
        }
        if (before != null) bodies((BitSet) trace.clone(), of, ox, oz);
        before = trace;
    }

    private void bodies(BitSet left, java.util.Map<Integer, float[]> of, int ox, int oz) {
        ArrayDeque<Integer> next = new ArrayDeque<>();
        for (int s = left.nextSetBit(0); s >= 0; s = left.nextSetBit(s + 1)) {
            int n = 0, low = HIGH, high = 0, level = 0; double x = 0, z = 0, sum = 0; boolean fresh = true; next.add(s); left.clear(s);
            while (!next.isEmpty()) {
                int p = next.poll(), i = p % WIDE, l = p / WIDE % WIDE, j = p / WIDE / WIDE; float[] o = of.get(p); n++; low = Math.min(low, j); high = Math.max(high, j); level = Math.max(level, (int) o[0]); x += i; z += l; sum += o[1] * ACROSS * ACROSS * UP; fresh = fresh && !beside(i, j, l);
                for (int dj = -1; dj <= 1; dj++) for (int dl = -1; dl <= 1; dl++) for (int di = -1; di <= 1; di++) {
                    int a = i + di, b = j + dj, c = l + dl; if (a < 0 || b < 0 || c < 0 || a >= WIDE || b >= HIGH || c >= WIDE) continue; int q = at(a, b, c); if (left.get(q)) { left.clear(q); next.add(q); }
                }
            }
            if (!fresh || n < LEAST || low * UP <= FOOT) continue;
            found++;
            System.out.printf(Locale.ROOT, "AFLOAT %.2f s: matter came in clean air at %.0f %.0f, from %d to %d m over the ground, %.0f m2 in cells of up to %.0f m%n", e.time, (x / n + x0 + .5) * ACROSS + ox, (z / n + z0 + .5) * ACROSS + oz, low * UP, (high + 1) * UP, sum, MatterGrid.ACROSS[level]);
        }
    }

    private boolean beside(int x, int y, int z) {
        for (int j = Math.max(y - NEAR_UP, 0); j <= Math.min(y + NEAR_UP, HIGH - 1); j++) for (int l = Math.max(z - NEAR, 0); l <= Math.min(z + NEAR, WIDE - 1); l++) { int from = at(Math.max(x - NEAR, 0), j, l), is = before.nextSetBit(from); if (is >= 0 && is <= at(Math.min(x + NEAR, WIDE - 1), j, l)) return true; }
        return false;
    }

    /** Whether none came. */
    boolean end() {
        MemoryUtil.memFree(all); System.out.printf(Locale.ROOT, "%s: %d bodies of matter came in clean air%n", found == 0 ? "afloat" : "FAILED afloat", found); return found == 0;
    }
}
