package air;
import java.util.*;
import java.util.stream.*;
/** The judge on any land: the full equations of the gas (Euler, #1672) with the heat of the law, given in the law's time; what presses on faces of blocks. */
public final class Truth {
    public interface Land { boolean solid(int x, int y, int z); }
    public static final double HEAT = 4.6e6, AFTER = 10.4e6, BURNS = .08;
    /**
     * @param faces x y z of an open block and the way to the wall beside it (0 +x 1 -x 2 +y 3 -y 4 +z 5 -z), by gauge
     * @return by gauge: push until each of the moments, Pa s, and the most, Pa
     */
    public static double[][] push(Land l, double dx, int[] box, double[] c, double kg, int[][][] faces, double[] until, boolean burns) {
        Euler e = new Euler((x, y, z) -> l.solid(x, y, z), dx, box[0], box[1], box[2], box[3], box[4], box[5]);
        e.give(c[0], c[1], c[2], .6, kg * HEAT, kg, kg);
        int per = (int) Math.round(1 / dx), G = faces.length;
        int[][] at = new int[G][];
        for (int g = 0; g < G; g++) at[g] = Arrays.stream(faces[g]).flatMapToInt(f -> IntStream.range(0, per * per).map(q -> {
            int a = q / per, b = q % per, w = f[3], x = (f[0] - box[0]) * per, y = (f[1] - box[1]) * per, z = (f[2] - box[2]) * per, near = w % 2 == 0 ? per - 1 : 0;
            return w < 2 ? e.at(x + near, y + a, z + b) : w < 4 ? e.at(x + a, y + near, z + b) : e.at(x + a, y + b, z + near);
        })).toArray();
        double[][] out = new double[G][until.length + 1];
        double[] sum = new double[G];
        for (int k = 0; k < until.length; k++) {
            while (e.time < until[k] - 1e-9) {
                double dt = Math.min(until[k] - e.time, e.longest(.45));
                for (int g = 0; g < G; g++) { double p = 0; for (int i : at[g]) p += e.p(i); p = p / at[g].length - Flow.P0; sum[g] += p * dt; out[g][until.length] = Math.max(out[g][until.length], p); }
                if (burns && e.time < BURNS) { double j = AFTER * Math.min(dt, BURNS - e.time) / BURNS; IntStream.range(0, e.solid.length).parallel().forEach(i -> { if (!e.solid[i]) e.q[4][i] += j * e.q[5][i]; }); }
                e.step(dt);
            }
            for (int g = 0; g < G; g++) out[g][k] = sum[g];
        }
        return out;
    }
    /** At places in the open, one block each: the most, Pa, and the push of all that is over the open air's until {@code till}, Pa s. */
    public static double[][] front(Land l, double dx, int[] box, double[] c, double kg, int[][] places, double till) {
        Euler e = new Euler((x, y, z) -> l.solid(x, y, z), dx, box[0], box[1], box[2], box[3], box[4], box[5]);
        e.give(c[0], c[1], c[2], .6, kg * HEAT, kg, kg);
        int per = (int) Math.round(1 / dx);
        double[][] out = new double[places.length][2];
        while (e.time < till) {
            double dt = e.longest(.45);
            for (int g = 0; g < places.length; g++) { int[] f = places[g]; double p = 0; for (int q = 0; q < per * per * per; q++) p += e.p(e.at((f[0] - box[0]) * per + q % per, (f[1] - box[1]) * per + q / per % per, (f[2] - box[2]) * per + q / per / per)); p = p / per / per / per - Flow.P0; out[g][0] = Math.max(out[g][0], p); out[g][1] += Math.max(0, p) * dt; }
            e.step(dt);
        }
        return out;
    }
}
