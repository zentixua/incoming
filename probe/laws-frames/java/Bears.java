package ua.zentix.destruction.law;

import java.util.*;

/** {@link Hull} by hand sums, and laid over: a craft on its side is the craft built on its side. */
final class Bears {
    static Land craft(Town t, int[] box, double tilt) { t.ground = Stuff.AIR; return new Land("c", t, box, new Stance(new double[3], new double[3]).turn(tilt, 0, 0, 1), true); }
    public static void main(String[] a) {
        // n blocks of metal beside a carried mast, piled the way the weight goes, on one joint: shorn level, pulled when they hang under it; the joint was three wide until two thirds of it are shot away
        for (double tilt : new double[]{0, -30, -60, -90}) {
            StringBuilder s = new StringBuilder();
            for (Stuff w : new Stuff[]{Stuffs.BOARDS, Stuffs.BRICK}) {
                int last = 0;
                for (int lo = 1, hi = 300, n = lo; lo < hi; n = (lo + hi) / 2) {
                    Town t = new Town().box(0, 0, 0, 0, 0, 2, Stuffs.METAL).box(1, 0, 0, 1, 0, 2, w);
                    for (int i = 0; i < n; i++) t.set(tilt < -45 ? 2 + i / 3 : 2, tilt < -45 ? 0 : i / 3, new int[]{1, 0, 2}[i % 3], Stuffs.METAL);
                    Land l = craft(t, new int[]{0, 0, 0, tilt < -45 ? 135 : 2, tilt < -45 ? 0 : 135, 2}, tilt);
                    double kg = 0; for (int c = 0; c < l.holds.length; c++) kg += l.cells.at(l.x(c), l.y(c), l.z(c)).mass();
                    Hull h = new Hull(l, Map.of(l.cell(0, 0, 1), kg));
                    boolean[] g = new boolean[l.holds.length];
                    g[l.cell(1, 0, 0)] = g[l.cell(1, 0, 2)] = true;
                    h.after(g);
                    if (h.parts > 1) hi = n; else { last = n; lo = n + 1; }
                }
                double tau = 1e99, pull = 1e99;
                // of the two that touch the weaker
                for (Stuff x : new Stuff[]{w, Stuffs.METAL}) { tau = Math.min(tau, 5e6 * x.hold().crush() / 30 * .1 * x.thickness()); pull = Math.min(pull, x.bend() * (x.turn() > 0 ? 1 : .1) * x.thickness()); }
                double rad = Math.toRadians(-tilt);
                // the lift stays when two of the three are gone: the craft goes up faster, and the joint bears that too
                double most = 1 / Math.max(Math.sin(rad) / pull, Math.cos(rad) / tau), iron = Stuffs.METAL.mass(), hand = 0;
                while (hand < 300 && 9.81 * (iron * (hand + 1) + w.mass()) * (iron * (hand + 4) + 3 * w.mass()) / (iron * (hand + 4) + w.mass()) <= most) hand++;
                s.append(String.format(Locale.ROOT, "  %s %d blocks (by hand %.0f)", w.name(), last, Math.min(hand, 299)));
            }
            System.out.printf("hanging over by %2.0f deg, one joint still bears%s%n", -tilt, s);
        }
        int off = 0, torn = 0;
        for (int k = 0; k < 200; k++) {
            Random r = new Random(k);
            Town t = new Town(), u = new Town();
            Stuff[] of = {Stuffs.BOARDS, Stuffs.LOG, Stuffs.METAL, Stuffs.BRICK, Stuffs.METAL};
            List<int[]> put = new ArrayList<>();
            for (int i = 0; i < 9; i++) { int x = r.nextInt(8), y = r.nextInt(8), z = r.nextInt(8), dx = r.nextInt(5), dy = r.nextInt(3), dz = r.nextInt(5); Stuff s = of[r.nextInt(5)]; for (int p = x; p <= Math.min(9, x + dx); p++) for (int q = y; q <= Math.min(9, y + dy); q++) for (int w = z; w <= Math.min(9, z + dz); w++) { t.set(p, q, w, s); u.set(9 - q, p, w, s); put.add(new int[]{p, q, w}); } }
            Land l = craft(t, new int[]{0, 0, 0, 9, 9, 9}, 90), m = craft(u, new int[]{0, 0, 0, 9, 9, 9}, 0);
            Map<Integer, Double> la = new HashMap<>(), lb = new HashMap<>();
            for (int i = 0; i < 6; i++) { int[] p = put.get(r.nextInt(put.size())); la.put(l.cell(p[0], p[1], p[2]), 3000.); lb.put(m.cell(9 - p[1], p[0], p[2]), 3000.); }
            boolean[] ga = new boolean[1000], gb = new boolean[1000];
            for (int i = 0; i < put.size() / 4; i++) { int[] p = put.get(r.nextInt(put.size())); ga[l.cell(p[0], p[1], p[2])] = true; gb[m.cell(9 - p[1], p[0], p[2])] = true; }
            Hull h = new Hull(l, la), g = new Hull(m, lb);
            h.after(ga); g.after(gb);
            Map<Integer, Integer> pa = new HashMap<>(), same = new HashMap<>();
            for (int i = 0; i < h.cell.length; i++) pa.put(l.cell(9 - 0, 0, 0) * 0 + h.cell[i], h.part[i]);
            boolean eq = h.parts == g.parts;
            for (int i = 0; i < g.cell.length; i++) { int c = g.cell[i], x = m.x(c), y = m.y(c), z = m.z(c), was = pa.get(l.cell(y, 9 - x, z)); Integer o = same.putIfAbsent(g.part[i], was); eq &= o == null || o == was; }
            if (!eq) off++;
            if (h.torn > 0) torn++;
        }
        System.out.printf("200 crafts of chance, a quarter of their blocks shot away: joints let go in %d; laid on the side against built on the side: %d differ%n", torn, off);
    }
}
