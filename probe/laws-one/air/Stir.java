import java.util.*;
import java.util.stream.*;

/** Smoke out of a cave in cubes of 8 with whirls and without, at every place of the cubes, beside the judge at 1 m. stir <kg> <cave>: java -Dstir=.. Stir kg cave [judge]. */
public final class Stir {
    static final double[] AT = {.25, .5, 1, 2, 4};

    /** A second cave: a winding way of 4 x 4 with a hall at its end, a mouth of 4 x 4, no other. */
    static final World LONG = (x, y, z) -> {
        if (x >= 32) return y < 0;
        if (World.in(x, 0, 11) && World.in(y, 0, 7) && World.in(z, 4, 15)) return false;
        if (World.in(x, 12, 19) && World.in(y, 0, 3) && World.in(z, 8, 11)) return false;
        if (World.in(x, 16, 19) && World.in(y, 0, 3) && World.in(z, 8, 23)) return false;
        return !(World.in(x, 16, 31) && World.in(y, 0, 3) && World.in(z, 20, 23));
    };

    public static void main(String[] a) {
        Locale.setDefault(Locale.ROOT);
        double kg = Double.parseDouble(a[0]);
        boolean cave = a[1].equals("cave");
        World w = cave ? World.CAVE : LONG;
        double cx = cave ? 15.5 : 5.5, cy = 3.5, cz = cave ? 12.5 : 9.5, reach = Math.max(1, .5 * Math.cbrt(kg));
        if (a.length > 2) {
            Euler e = new Euler(w, 1, -10, -1, -16, 48, 24, 48);
            e.give(cx, cy, cz, reach, kg * Trial.HEAT, kg, kg);
            StringBuilder b = new StringBuilder();
            for (double t : AT) {
                while (e.time < t - 1e-9) e.step(Math.min(t - e.time, e.longest(.45)));
                b.append(String.format("%5.1fs %5.1f%% (%4.0f kPa)", t, 100 - 100 / kg * e.sum(5, (x, y, z) -> x < 32), e.over((x, y, z) -> x > -1 && x < 30) / 1000));
            }
            System.out.printf("%s %.0f kg judge 1 m: %s%n", a[1], kg, b);
            return;
        }
        for (int size : new int[]{8, 4}) {
            double[][] gone = new double[AT.length][], kpa = new double[AT.length][];
            List<double[]> all = IntStream.range(0, 20).parallel().mapToObj(k -> {
                int ox = (k * 3 + (k >> 3)) & 7, oy = (k * 5 + 1) & 7, oz = (k * 7 + (k >> 2)) & 7;
                if (k == 0) ox = oy = oz = 0;
                final int px = ox, py = oy, pz = oz;
                World v = (x, y, z) -> w.solid(x - px, y - py, z - pz);
                Mesh m = Mesh.of(v, -16 + ox, -4 + oy, -16 + oz, 32 + ox, 32 + oy, 48 + oz, Mesh.even(size), true);
                Flow f = new Flow(m);
                f.give(cx + ox, cy + oy, cz + oz, reach, kg * Trial.HEAT, kg, kg);
                double[] r = new double[2 * AT.length + 1];
                int ticks = 0;
                long t0 = System.nanoTime();
                for (int c = 0; c < AT.length; c++) {
                    while (ticks * .05 < AT[c] - 1e-9) { f.tick(.05, 1, Integer.getInteger("parts", 50)); ticks++; }
                    r[c] = 100 * f.outSmoke / kg;
                    r[AT.length + c] = f.over(i -> m.cx[i] - px > -1 && m.cx[i] - px < 30) / 1000;
                }
                r[2 * AT.length] = (System.nanoTime() - t0) / 1e6 / ticks;
                return r;
            }).toList();
            StringBuilder b = new StringBuilder();
            for (int c = 0; c < AT.length; c++) {
                int i = c;
                double[] g = all.stream().mapToDouble(r -> r[i]).sorted().toArray(), p = all.stream().mapToDouble(r -> r[AT.length + i]).sorted().toArray();
                b.append(String.format("  %.2fs %3.0f..%3.0f..%3.0f%% (%3.0f..%3.0f)", AT[c], g[0], g[10], g[19], p[0], p[19]));
            }
            System.out.printf("%s %.0f kg cubes of %d, whirls %.2f of %.0f m, 20 places, %.2f ms a tick at most:%s%n", a[1], kg, size, Flow.SHARE, Flow.SIZE, all.stream().mapToDouble(r -> r[2 * AT.length]).max().getAsDouble(), b);
        }
    }
}
