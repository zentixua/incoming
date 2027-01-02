import java.util.*;
import java.util.stream.*;

/** Caves nobody chose: a hall and two or three winding ways out, by seed. How much of a charge's gas is out after 3 s and the hall's pressure on the way there: the judge at 1 m, and cubes of 8 at eight places. */
public final class Caves {
    static final int X = 48, Y = 24, Z = 48;
    static World cave(long seed) {
        Random r = new Random(seed);
        boolean[] o = new boolean[X * Y * Z];
        double hx = 20 + r.nextDouble() * 8, hy = 8 + r.nextDouble() * 4, hz = 20 + r.nextDouble() * 8;
        ball(o, hx, hy, hz, 4 + r.nextDouble() * 3);
        int ways = 2 + r.nextInt(2);
        for (int k = 0; k < ways; k++) {
            double x = hx, y = hy, z = hz, a = k * 2 * Math.PI / ways + r.nextDouble(), wide = 1 + r.nextDouble() * 1.6;
            for (int s = 0; s < 200 && x > 3 && x < X - 3 && z > 3 && z < Z - 3; s++) { ball(o, x, y, z, wide); a += (r.nextDouble() - .5) * .5; x += .7 * Math.cos(a); z += .7 * Math.sin(a); y = Math.clamp(y + (r.nextDouble() - .5) * .6, 3, Y - 6); }
            for (int s = 0; s < 12; s++) { ball(o, x, y, z, wide); x += .7 * Math.signum(x - hx) * (Math.abs(x - hx) > Math.abs(z - hz) ? 1 : 0); z += .7 * Math.signum(z - hz) * (Math.abs(x - hx) > Math.abs(z - hz) ? 0 : 1); }
        }
        // past the edge of the box is the open sky
        return (x, y, z) -> x >= 2 && z >= 2 && x < X - 2 && z < Z - 2 ? y < 0 || y >= Y || !o[x + X * (y + Y * z)] : y < 0 || y >= Y;
    }
    static void ball(boolean[] o, double x, double y, double z, double r) { for (int i = (int) (x - r - 1); i <= x + r + 1; i++) for (int j = (int) (y - r - 1); j <= y + r + 1; j++) for (int k = (int) (z - r - 1); k <= z + r + 1; k++) if (i >= 0 && j >= 0 && k >= 0 && i < X && j < Y && k < Z && (i + .5 - x) * (i + .5 - x) + (j + .5 - y) * (j + .5 - y) + (k + .5 - z) * (k + .5 - z) <= r * r) o[i + X * (j + Y * k)] = true; }
    static boolean in(double x, double z) { return x > 2 && z > 2 && x < X - 2 && z < Z - 2; }

    public static void main(String[] a) {
        Locale.setDefault(Locale.ROOT);
        int[] off = new int[5];
        for (int seed = Integer.parseInt(a[0]); seed < Integer.parseInt(a[1]); seed++) {
            World w = cave(seed);
            double kg = seed % 2 == 0 ? 19 : 100;
            // the charge lies where the hall was made
            Random r = new Random(seed);
            double cx = 20 + r.nextDouble() * 8, cy = 8 + r.nextDouble() * 4, cz = 20 + r.nextDouble() * 8, reach = Math.max(1, .5 * Math.cbrt(kg));
            int air = 0;
            for (int x = 2; x < X - 2; x++) for (int y = 0; y < Y; y++) for (int z = 2; z < Z - 2; z++) if (!w.solid(x, y, z)) air++;
            double[] at = {.1, .3, 3};
            Euler e = new Euler(w, 1, -4, -1, -4, X + 4, Y + 1, Z + 4);
            e.give(cx, cy, cz, reach, kg * Trial.HEAT, kg, kg);
            double[] judge = new double[3];
            for (int c = 0; c < 3; c++) { while (e.time < at[c] - 1e-9) e.step(Math.min(at[c] - e.time, e.longest(.45))); judge[c] = c < 2 ? e.over((x, y, z) -> Math.abs(x - cx) < 4 && Math.abs(z - cz) < 4 && Math.abs(y - cy) < 4) / 1000 : 100 - 100 / kg * e.sum(5, (x, y, z) -> in(x, z)); }
            List<double[]> all = IntStream.range(0, 8).parallel().mapToObj(k -> {
                int ox = k * 3 & 7, oy = k * 5 & 7, oz = k * 7 & 7;
                World v = (x, y, z) -> w.solid(x - ox, y - oy, z - oz);
                Mesh m = Mesh.of(v, ox - 4, oy - 1, oz - 4, ox + X + 4, oy + Y + 1, oz + Z + 4, Mesh.even(Integer.getInteger("cube", 8)), true);
                Flow f = new Flow(m);
                f.give(cx + ox, cy + oy, cz + oz, reach, kg * Trial.HEAT, kg, kg);
                double[] v2 = new double[3];
                for (int t = 1; t <= 60; t++) { f.tick(.05, 1, 50); if (t == 2 || t == 6) v2[t == 2 ? 0 : 1] = f.over(i -> Math.abs(m.cx[i] - ox - cx) < 5 && Math.abs(m.cz[i] - oz - cz) < 5) / 1000; }
                v2[2] = 100 / kg * (f.outSmoke + f.sum(f.smoke, i -> !in(m.cx[i] - ox, m.cz[i] - oz)));
                return v2;
            }).toList();
            StringBuilder b = new StringBuilder();
            for (int c = 0; c < 3; c++) { int i = c; double[] v = all.stream().mapToDouble(q -> q[i]).sorted().toArray(); b.append(String.format(c < 2 ? "  %.1f s: judge %4.0f, ours %4.0f..%4.0f kPa" : "  gas out at %.0f s: judge %3.0f, ours %3.0f..%3.0f %%", at[c], judge[c], v[0], v[7])); }
            System.out.printf("cave %d, %d m3, %.0f kg:%s%n", seed, air, kg, b);
        }
    }
}
