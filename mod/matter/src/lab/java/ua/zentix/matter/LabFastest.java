package ua.zentix.matter;

import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;

import java.util.ArrayList;
import java.util.List;

/** Where the air is fastest, and what stands there: the first question about a jet. */
final class LabFastest {
    private LabFastest() {}

    /** The {@code n} fastest cells, no two within 3 m: place, cell, velocity, pressure, what is open of its low and high faces, its air, what bodies take
     * of the low ones (w: inside one), the gas given and the distance to the nearest solid. Reads the whole volumes back. */
    static String of(MatterEngine e, int n) {
        int PAD = MatterEngine.PAD, ax = e.ax, ay = e.ay, az = e.az;
        int side = ax * PAD * ay * PAD * az * PAD; java.nio.FloatBuffer v = org.lwjgl.system.MemoryUtil.memAllocFloat(side * 4), o = org.lwjgl.system.MemoryUtil.memAllocFloat(side * 4), q = org.lwjgl.system.MemoryUtil.memAllocFloat(side), t = org.lwjgl.system.MemoryUtil.memCallocFloat(side * 4);
        GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, e.u); GL11C.glGetTexImage(GL12C.GL_TEXTURE_3D, 0, GL11C.GL_RGBA, GL11C.GL_FLOAT, v);
        GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, e.a); GL11C.glGetTexImage(GL12C.GL_TEXTURE_3D, 0, GL11C.GL_RGBA, GL11C.GL_FLOAT, o);
        GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, e.p); GL11C.glGetTexImage(GL12C.GL_TEXTURE_3D, 0, GL11C.GL_RED, GL11C.GL_FLOAT, q); if (e.bodies.taken != 0) { GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, e.bodies.taken); GL11C.glGetTexImage(GL12C.GL_TEXTURE_3D, 0, GL11C.GL_RGBA, GL11C.GL_FLOAT, t); }
        record Cell(double speed, Brick b, int x, int y, int z, int at) { double mid(int i) { return i == 1 ? (b.y * 16 + y + .5) * MatterGrid.UP[b.level] : (i == 0 ? b.x * 16 + x + .5 : b.z * 16 + z + .5) * MatterGrid.ACROSS[b.level]; } }
        List<Cell> all = new ArrayList<>();
        for (Brick b : e.grid.at) {
            if (b == null) continue; int up = b.level == 0 ? 1 : MatterGrid.ratioUp(b.level - 1); List<Cell> here = new ArrayList<>();
            for (int z = 0; z < 16; z++) for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                if (b.child[(x >> 3) + 2 * (y * up >> 4) + 4 * (z >> 3)] != null) continue;
                int k = b.slot % ax * PAD + 1 + x + ax * PAD * (b.slot / ax % ay * PAD + 1 + y + ay * PAD * (b.slot / (ax * ay) * PAD + 1 + z));
                here.add(new Cell(Math.sqrt(v.get(4 * k) * v.get(4 * k) + v.get(4 * k + 1) * v.get(4 * k + 1) + v.get(4 * k + 2) * v.get(4 * k + 2)), b, x, y, z, k));
            }
            here.sort(java.util.Comparator.comparingDouble(c -> -c.speed)); all.addAll(here.subList(0, Math.min(8, here.size())));
        }
        all.sort(java.util.Comparator.comparingDouble(c -> -c.speed)); List<Cell> told = new ArrayList<>(); StringBuilder s = new StringBuilder(); int[] on = {4, 4 * ax * PAD, 4 * ax * PAD * ay * PAD};
        for (Cell c : all) {
            if (told.size() == n) break; if (told.stream().anyMatch(d -> Math.abs(d.mid(0) - c.mid(0)) + Math.abs(d.mid(1) - c.mid(1)) + Math.abs(d.mid(2) - c.mid(2)) < 3)) continue; told.add(c); int k = 4 * c.at;
            s.append(String.format(java.util.Locale.ROOT, "%n   %.0f m/s at %.2f %.2f %.2f cell %.1f: u %.0f %.0f %.0f p %.1f low %.2f %.2f %.2f high %.2f %.2f %.2f air %.2f body %.2f %.2f %.2f %.0f given %.1f solid at %.2f m", c.speed, c.mid(0), c.mid(1), c.mid(2), MatterGrid.ACROSS[c.b.level], v.get(k), v.get(k + 1), v.get(k + 2), q.get(c.at),
                    o.get(k), o.get(k + 1), o.get(k + 2), o.get(k + on[0]), o.get(k + on[1] + 1), o.get(k + on[2] + 2), o.get(k + 3), t.get(k), t.get(k + 1), t.get(k + 2), t.get(k + 3), v.get(k + 3), near(e.bodies, c.mid(0), c.mid(1), c.mid(2))));
        }
        for (java.nio.FloatBuffer f : List.of(v, o, q, t)) org.lwjgl.system.MemoryUtil.memFree(f);
        return s.toString();
    }

    /** Pressure over the air's density times the step, m²/s, in the finest cells at places. */
    static String pressure(MatterEngine e, double[]... at) {
        int PAD = MatterEngine.PAD, ax = e.ax, ay = e.ay; java.nio.FloatBuffer q = org.lwjgl.system.MemoryUtil.memAllocFloat(ax * PAD * ay * PAD * e.az * PAD); GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, e.p); GL11C.glGetTexImage(GL12C.GL_TEXTURE_3D, 0, GL11C.GL_RED, GL11C.GL_FLOAT, q); StringBuilder s = new StringBuilder("p");
        for (double[] p : at) {
            Brick best = null; int x = 0, y = 0, z = 0;
            for (Brick b : e.grid.at) if (b != null && (best == null || b.level < best.level)) { double h = MatterGrid.ACROSS[b.level]; int i = (int) Math.floor(p[0] / h) - b.x * 16, j = (int) Math.floor(p[1] / MatterGrid.UP[b.level]) - b.y * 16, k = (int) Math.floor(p[2] / h) - b.z * 16; if (i >= 0 && j >= 0 && k >= 0 && i < 16 && j < 16 && k < 16) { best = b; x = i; y = j; z = k; } }
            // what is kept is the detail over the coarser levels: a room's walls are not in theirs
            s.append(best == null ? " -" : String.format(java.util.Locale.ROOT, " %.1f", q.get(best.slot % ax * PAD + 1 + x + ax * PAD * (best.slot / ax % ay * PAD + 1 + y + ay * PAD * (best.slot / (ax * ay) * PAD + 1 + z)))));
        }
        org.lwjgl.system.MemoryUtil.memFree(q); return s.toString();
    }

    /** From a point to the nearest box, m; 0 in one. */
    private static double near(Bodies of, double x, double y, double z) {
        double least = Double.POSITIVE_INFINITY;
        for (Bodies.Held h : of.all) { Solid.Pose p = (h.shown == null ? h.pose : h.shown).on(of.to); for (Solid.Box b : h.solid.boxes()) {
            org.joml.Vector3d q = new org.joml.Quaterniond(p.turn).conjugate().transform(new org.joml.Vector3d(x - p.x, y - p.y, z - p.z)).sub(b.x(), b.y(), b.z()); new org.joml.Quaterniond(b.turn()).conjugate().transform(q);
            least = Math.min(least, Math.sqrt(sq(Math.abs(q.x) - b.halfX()) + sq(Math.abs(q.y) - b.halfY()) + sq(Math.abs(q.z) - b.halfZ())));
        } }
        return least;
    }

    private static double sq(double over) { return over > 0 ? over * over : 0; }
}
