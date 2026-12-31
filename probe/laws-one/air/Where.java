import java.util.*;
/** Which cut of the cubes holds the pressure of the winding cave too long. */
public final class Where {
    public static void main(String[] a) {
        for (int k = 0; k < 20; k++) {
            int ox = (k * 3 + (k >> 3)) & 7, oy = (k * 5 + 1) & 7, oz = (k * 7 + (k >> 2)) & 7;
            if (k == 0) ox = oy = oz = 0;
            final int px = ox, py = oy, pz = oz;
            World v = (x, y, z) -> Stir.LONG.solid(x - px, y - py, z - pz);
            Mesh m = Mesh.of(v, -16 + ox, -4 + oy, -16 + oz, 32 + ox, 32 + oy, 48 + oz, Mesh.even(8), true);
            Flow f = new Flow(m);
            f.give(5.5 + ox, 3.5 + oy, 9.5 + oz, Math.max(1, .5 * Math.cbrt(200)), 200 * Trial.HEAT, 200, 200);
            int holes = 0; for (int l = 0; l < m.links; l++) if (m.hole[l] && m.a[l] >= 0 && m.b[l] >= 0) holes++;
            for (int t = 0; t < 10; t++) f.tick(.05, 1, Integer.getInteger("parts", 50));
            System.out.printf(Locale.ROOT, "%d,%d,%d: %.0f kPa at .5 s, %d nodes, %d links that are holes, clipped %d%n", ox, oy, oz, f.over(i -> m.cx[i] - px > -1 && m.cx[i] - px < 30) / 1000, m.nodes, holes, f.floors);
        }
    }
}
