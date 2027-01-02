package air;

import java.util.function.IntBinaryOperator;

/** The air's trial (../air) behind a small wall, so that the house can use it: a box of land, its pieces, what presses in each. */
public final class Room {
    public interface Land { boolean solid(int x, int y, int z); }

    public static int CUBE = Integer.getInteger("cube", 1);
    /** Of cubes larger than a block: counted from the charge, or from the world's own corner. Pieces of one block know neither, which is why they are used. */
    static final boolean MIDDLE = CUBE > 1 && !Boolean.getBoolean("world");
    private final int[] box, o;
    private Flow f;
    public double before, came;

    public Room(Land land, int[] middle, int... box) {
        this.box = box;
        o = MIDDLE ? new int[]{middle[0] - CUBE / 2, middle[1] - CUBE / 2, middle[2] - CUBE / 2} : Boolean.getBoolean("world") ? new int[3] : new int[]{box[0], box[1], box[2]};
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

    /** Heat of what is still burning, where its gas is. What has gone out into the open burns there. */
    public double burn(double joules) {
        double all = f.outSmoke, in = 0;
        for (double v : f.smoke) all += v;
        if (all <= 0) return 0;
        for (int i = 0; i < f.n; i++) { double j = joules * f.smoke[i] / all; f.energy[i] += j; f.p[i] += Flow.G1 * j / f.m.vol[i]; in += j; }
        return in;
    }

    public int at(int x, int y, int z) { return f.m.at(x - o[0], y - o[1], z - o[2]); }
    /** Above the open air's, Pa. */
    public double over(int node) { return node < 0 ? 0 : f.p[node] - Flow.P0; }
    /** Work done by a piece of air on what it presses, taken from it. */
    public void pays(int node, double joules) { if (node < 0) f.outEnergy -= joules; else f.energy[node] -= joules; }
    /** What a piece of air can give: half of what it has; the open air, as much as is asked. */
    public double can(int node) { return node < 0 ? Double.MAX_VALUE : .5 * f.energy[node]; }
    public void on(double dt) { f.tick(dt, 1, 10); }
    /** Energy of the air here, of its motion, and what the open air has got, J. */
    public double energy() { double e = f.outEnergy; for (double v : f.energy) e += v; return e + f.motion(); }
    public double mass() { double e = f.outMass; for (double v : f.mass) e += v; return e; }
    public double smoke() { double e = f.outSmoke; for (double v : f.smoke) e += v; return e; }
    public int pieces() { return f.n; }
}
