package air;

import java.util.function.IntBinaryOperator;

/** The air's trial (../air) behind a small wall, so that the house can use it: a box of land, its pieces, what presses in each. */
public final class Room {
    public interface Land { boolean solid(int x, int y, int z); }

    public static int CUBE = Integer.getInteger("cube", 7);
    /** False: cubes are counted from the world's own corner, as #1672 has them. */
    static final boolean MIDDLE = !Boolean.getBoolean("world");
    private final int[] box, o;
    private Flow f;
    public double before, came;

    /** Cubes are counted from the block that woke this air, which lies in the middle of one: so where the house stands, and which way it is turned, is no part of the answer. */
    public Room(Land land, int[] middle, int... box) {
        this.box = box;
        o = MIDDLE ? new int[]{middle[0] - CUBE / 2, middle[1] - CUBE / 2, middle[2] - CUBE / 2} : new int[3];
        f = new Flow(mesh(land));
        for (double e : f.energy) before += e;
    }

    private Mesh mesh(Land l) { Mesh.middle = MIDDLE ? new int[]{CUBE / 2, CUBE / 2, CUBE / 2} : null; return Mesh.of((x, y, z) -> l.solid(x + o[0], y + o[1], z + o[2]), box[0] - o[0], box[1] - o[1], box[2] - o[2], box[3] - o[0], box[4] - o[1], box[5] - o[2], Mesh.even(CUBE), true); }

    public void give(double x, double y, double z, double r, double joules, double kg) { f.give(x - o[0], y - o[1], z - o[2], r, joules, kg, kg); }

    /** The land is another now. */
    public void anew(Land l) {
        double was = f.newAir;
        f = f.on(mesh(l));
        came += (f.newAir - was) * Flow.P0 / Flow.G1;
    }

    public int at(int x, int y, int z) { return f.m.at(x - o[0], y - o[1], z - o[2]); }
    /** Above the open air's, Pa. */
    public double over(int node) { return node < 0 ? 0 : f.p[node] - Flow.P0; }
    /** Work done by a piece of air on what it presses, taken from it. */
    public void pays(int node, double joules) { if (node < 0) f.outEnergy -= joules; else f.energy[node] -= joules; }
    public void on(double dt) { f.tick(dt, 1, 10); }
    /** Energy of the air here, of its motion, and what the open air has got, J. */
    public double energy() { double e = f.outEnergy; for (double v : f.energy) e += v; return e + f.motion(); }
    public double mass() { double e = f.outMass; for (double v : f.mass) e += v; return e; }
    public double smoke() { double e = f.outSmoke; for (double v : f.smoke) e += v; return e; }
    public int pieces() { return f.n; }
}
