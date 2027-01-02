package ua.zentix.matter;

import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;

/**
 * A trial: long paths of the air, so that its curls are read anew once in {@link #ON} steps and not at each. After Sun et al. 2025 (Leapfrog Flow Maps): the steps between go as they always do and say how the air moved; at the end of a cycle the
 * air of its beginning, with all the forces since laid where they belong in it, is brought over the whole way at once, its own error found by the way back and taken off, and made free of divergence. {@code -Dmatter.maps=} steps to a cycle; 0: off.
 */
final class Maps {
    static final int ON = Integer.getInteger("matter.maps", 0);
    private static final boolean MENDS = !"false".equals(System.getProperty("matter.maps.mends")), CLAMPS = Boolean.getBoolean("matter.maps.clamps"), STRETCHES = !"false".equals(System.getProperty("matter.maps.stretches"));
    private static final int SOLVES = Integer.getInteger("matter.maps.solves", 1), RGBA32F = GL30C.GL_RGBA32F;

    /** {@code hold.csh}; under 0: not held. */
    private static final float SLACK = Float.parseFloat(System.getProperty("matter.maps.slack", ".25"));

    private final MatterEngine e; private final int x, y, z;
    /** The air before each step of the cycle; that of its beginning with the forces since; what the last forces gave; the ways back and forward; the pressure of the long solve. */
    private final int[] was = new int[ON]; private final int first, gave, back, on; private int long_;
    private final float[] lasted = new float[ON]; private int k = -1;
    final MatterGl.Program path = MatterGl.program("path"), pull = MatterGl.program("pull"), less = MatterGl.program("less"), hold = MatterGl.program("hold"); final MatterGl.Program[] all = {path, pull, less, hold};

    Maps(MatterEngine e, int x, int y, int z) {
        this.e = e; this.x = x; this.y = y; this.z = z; for (int i = 0; i < ON; i++) was[i] = MatterGl.volume(MatterGl.RGBA16F, x, y, z, true);
        first = MatterGl.volume(MatterGl.RGBA16F, x, y, z, true); gave = MatterGl.volume(MatterGl.RGBA16F, x, y, z, true); back = MatterGl.volume(RGBA32F, x, y, z, false); on = MatterGl.volume(RGBA32F, x, y, z, false); long_ = MatterGl.volume(MatterGl.R32F, x, y, z, true);
    }

    private void copy(int from, int to) { GL43C.glCopyImageSubData(from, GL12C.GL_TEXTURE_3D, 0, 0, 0, 0, to, GL12C.GL_TEXTURE_3D, 0, 0, 0, 0, x, y, z); MatterGl.barrier(); }

    /** The air was changed by another hand: a cycle begins with it. */
    void anew() { k = 0; copy(e.u, first); copy(e.u, was[0]); }

    /** New bricks know the air of the steps before as their parents do. */
    void born(MatterGl.Program birth, int n) {
        if (k < 0) return; birth.use(); birth.i("ONLY", 1); birth.i("SEAM", 0);
        for (int i = 0; i <= k + 1; i++) { int t = i <= k ? was[i] : first; MatterGl.read(0, t); MatterGl.write(1, t, MatterGl.RGBA16F); MatterGl.run(n * 27, 1, 1); MatterGl.barrier(); }
        birth.i("ONLY", 0);
        // and as much of the way: none is known, so they begin it where they are; its error is small, they are born at the edge of what moves
        path.use(); path.i("OFS", 0); path.i("FIRST", 1); path.f("ALONG", 0); MatterGl.read(0, e.u); MatterGl.read(2, e.u); MatterGl.write(0, on, RGBA32F); MatterGl.run(n * 27, 1, 1); MatterGl.barrier();
    }

    /** The air before the pressure, in {@code u}, less what the transport alone made of it, in {@code u1}. */
    void forces() {
        if (k < 0) return; less.use(); MatterGl.read(0, e.u); MatterGl.read(1, e.a); MatterGl.read(2, e.u1); MatterGl.write(0, gave, MatterGl.RGBA16F); whole(less); e.still(true); e.average(gave, 1); e.aprons(gave, 1); e.still(false);
    }

    private void whole(MatterGl.Program q) { e.ends(q, e.total * 2); e.over(q, 8); }
    private void way(int to, int from, int until, float along, boolean anew) { path.use(); path.i("OFS", 0); path.i("FIRST", anew ? 1 : 0); path.f("ALONG", along); MatterGl.read(0, from); MatterGl.read(1, e.a); MatterGl.read(2, until); MatterGl.write(0, to, RGBA32F); MatterGl.run(e.total * 27, 1, 1); MatterGl.barrier(); MatterGl.mark("path"); }
    private void bring(int of, int way, int stays, int to, float carried, float stay, boolean clamps, boolean gas) {
        pull.use(); pull.i("STRETCHES", STRETCHES ? 1 : 0); pull.i("CLAMPS", clamps ? 1 : 0); pull.i("GAS", gas ? 1 : 0); org.lwjgl.opengl.GL20C.glUniform2f(pull.at("PARTS"), carried, stay); MatterGl.read(0, of); MatterGl.read(1, e.a); MatterGl.read(2, way); MatterGl.read(3, stays); MatterGl.write(0, to, MatterGl.RGBA16F); whole(pull);
    }
    private void spread(int t, boolean air) { if (!air) e.still(true); e.average(t, 1); e.aprons(t, 1); if (!air) e.still(false); }

    /** A step of {@code d} s is done. */
    void after(float d) {
        e.buffers();
        if (k >= 0) {
            lasted[k] = d; way(on, was[k], e.u, d, k == 0); copy(first, e.u1); bring(gave, on, e.u1, first, 1, 1, false, false);
            if (++k == ON) {
                spread(first, true); copy(e.u, gave); for (int i = ON - 1; i >= 0; i--) way(back, was[i], i == ON - 1 ? e.u : was[i + 1], -lasted[i], i == ON - 1);
                bring(first, back, first, e.u1, 1, 0, false, false); spread(e.u1, true);
                if (MENDS) { bring(e.u1, on, first, e.phi, 1, -1, false, false); spread(e.phi, false); bring(e.phi, back, e.u1, e.u, -.5f, 1, CLAMPS, true); } else bring(e.u1, back, e.u1, e.u, 0, 1, false, true);
                e.average(e.u, 1); e.aprons(e.u, 1); int p = e.p; e.p = long_; for (int i = 0; i < SOLVES; i++) { e.pressure(); e.average(e.u, 1); e.aprons(e.u, MatterEngine.LAST); } long_ = e.p; e.p = p; if (SLACK >= 0) { hold.use(); hold.f("SLACK", SLACK); MatterGl.read(1, e.a); MatterGl.read(2, gave); MatterGl.write(0, e.u, MatterGl.RGBA16F); whole(hold); e.average(e.u, 1); e.aprons(e.u, 1); e.pressure(); e.average(e.u, 1); e.aprons(e.u, MatterEngine.LAST); } k = -1;
            }
        }
        if (k < 0) { k = 0; copy(e.u, first); }
        copy(e.u, was[k]); MatterGl.read(1, e.a);
    }
}
