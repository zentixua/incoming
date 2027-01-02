package air;

/** The full equations of a gas (Euler of ../laws-one/air) with charges that go off at their moments, and the push on patches of walls. */
public final class Equations {
    public interface Solid { boolean at(int x, int y, int z); }
    /** x, y, z of its middle, kg, moment. */
    public record Charge(double x, double y, double z, double kg, double at) {}
    /** 2 x 2 m of a wall whose air begins at the block x on its side {@code way} (+1: the air lies at greater x), middle y, z. */
    public record Patch(int x, int way, double y, double z) {}

    /** Pa s on each patch until each moment. */
    public static double[][] push(Solid w, double dx, int[] box, Charge[] c, Patch[] p, double[] until) {
        Euler e = new Euler(w::at, dx, box[0], box[1], box[2], box[3], box[4], box[5]);
        double[][] r = new double[p.length][until.length];
        double[] sum = new double[p.length];
        int next = 0;
        for (int k = 0; k < until.length; k++) {
            while (true) {
                while (next < c.length && c[next].at <= e.time + 1e-9) { Charge q = c[next++]; e.give(q.x, q.y, q.z, .6, q.kg * 4.6e6, q.kg, q.kg); }
                if (e.time >= until[k] - 1e-9) break;
                double to = next < c.length ? Math.min(until[k], c[next].at) : until[k], dt = Math.min(to - e.time, e.longest(.45));
                for (int i = 0; i < p.length; i++) {
                    double s = 0; int n = 0, x = (int) Math.round((p[i].x - box[0]) / dx) + (p[i].way > 0 ? 0 : (int) Math.round(1 / dx) - 1);
                    for (double y = p[i].y - 1 + dx / 2; y < p[i].y + 1; y += dx) for (double z = p[i].z - 1 + dx / 2; z < p[i].z + 1; z += dx) { s += e.p(e.at(x, (int) Math.floor((y - box[1]) / dx), (int) Math.floor((z - box[2]) / dx))) - Flow.P0; n++; }
                    sum[i] += s / n * dt;
                }
                e.step(dt);
            }
            for (int i = 0; i < p.length; i++) r[i][k] = sum[i];
        }
        return r;
    }
}
