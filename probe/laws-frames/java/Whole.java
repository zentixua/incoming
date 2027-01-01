package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/** F5: front, gas, walls and joints of a hull in a hangar that stands on the ground, and the same scene turned. */
final class Whole {
    static final Stuff B = Stuffs.BOARDS, K = Stuffs.BRICK, O = Stuff.AIR;

    /** Brick walls, a roof of boards, a gate of 5 x 5: 15 x 8 x 11 outside. Its floor is the ground, or boards if it is a craft. */
    static Town hangar(boolean floor) {
        Town t = new Town();
        t.box(0, 0, 0, 14, 7, 10, K).box(1, 0, 1, 13, 7, 9, O).box(0, 7, 0, 14, 7, 10, B).box(14, 0, 3, 14, 4, 7, O);
        for (int x = 3; x < 13; x += 3) t.set(x, 3, 0, Stuffs.GLASS).set(x, 3, 10, Stuffs.GLASS);
        if (floor) { t.ground = O; t.box(0, -1, 0, 14, -1, 10, Stuffs.FIRM); }
        return t;
    }
    /** The same blocks a quarter further round, k times, and as in a mirror; about the middle of the hangar. */
    static Town turned(Town t, int k, boolean mirror) {
        Town r = new Town(); r.ground = t.ground;
        for (int x = -2; x < 17; x++) for (int y = -1; y < 9; y++) for (int z = -4; z < 15; z++) { Stuff s = t.at(x, y, z); if (y >= 0 && s != O) { int[] p = to(x, z, k, mirror); r.set(p[0], y, p[1], s); } }
        return r;
    }
    static int[] to(int x, int z, int k, boolean mirror) {
        int a = x - 7, b = z - 5;
        if (mirror) b = -b;
        for (int i = 0; i < k; i++) { int c = a; a = b; b = -c; }
        return new int[]{a + 7, b + 5};
    }
    record End(Set<Long> hangar, Set<Long> hull, Set<Long> parts, int n, Burst b) {}

    /** @param tilt the hull's, about z; k quarters and a mirror of everything */
    static End run(double tilt, boolean own, double[] charge, double kg, int k, boolean mirror, boolean two) {
        Town h = turned(hangar(false), k, mirror), u = new Town();
        u.ground = O;
        for (int x = 0; x < 9; x++) for (int y = 0; y < 5; y++) for (int z = 0; z < 5; z++) { Stuff s = Gas2.hull().at(x, y, z); u.set(x, y, mirror ? 4 - z : z, s); }
        int[] box = {-3, -1, -5, 17, 10, 15};
        double[] m = {7.5, 3.9, 5.5};
        Stance p = new Stance(new double[]{4.5, 2.5, 2.5}, m).turn(tilt, 0, 0, 1).turn(90 * k, 0, 1, 0);
        // the middle of the hangar stays where it is
        double[] c = charge.clone();
        if (own) { if (mirror) c[2] = 5 - c[2]; double[] w = new double[3]; p.world(c[0], c[1], c[2], w); c = w; }
        else { double a = c[0] - 7.5, b = c[2] - 5.5; if (mirror) b = -b; for (int i = 0; i < k; i++) { double q = a; a = b; b = -q; } c[0] = a + 7.5; c[2] = b + 5.5; }
        Land world = new Land("hangar", h, box, Stance.still(), false), hull = new Land("hull", u, Gas2.HULL, p, true);
        Burst b = new Burst(new Space(world, hull), c, kg, 101325, 101325 / (287 * 288.15), true);
        b.settle(world);
        // carried by its roof, all along
        Map<Integer, Double> lift = new HashMap<>();
        double weighs = 0;
        for (int i = 0; i < hull.holds.length; i++) weighs += u.at(hull.x(i), hull.y(i), hull.z(i)).mass();
        for (int i = 0; i < 45; i++) lift.put(hull.cell(i % 9, 4, i / 9), weighs / 45);
        Hull q = new Hull(hull, lift);
        q.after(hull.gone);
        Set<Long> a = new TreeSet<>(), d = new TreeSet<>(), e = new TreeSet<>();
        for (int i = 0; i < b.stand.n; i++) if (!b.stand.here[i]) { int x = b.stand.x[i] - 7, z = b.stand.z[i] - 5; for (int j = 0; j < (4 - k) % 4; j++) { int s = x; x = z; z = -s; } if (mirror) z = -z; a.add(Town.key(x + 7, b.stand.y[i], z + 5)); }
        for (int i = 0; i < q.cell.length; i++) { int f = q.cell[i]; long y = Town.key(hull.x(f), hull.y(f), mirror ? 4 - hull.z(f) : hull.z(f)); if (hull.gone[f]) d.add(y); else if (q.part[i] > 1) e.add(y); }
        return new End(a, d, e, b.stand.n, b);
    }
    static int off(Set<Long> a, Set<Long> b) { int n = 0; for (long x : a) if (!b.contains(x)) n++; for (long x : b) if (!a.contains(x)) n++; return n; }

    public static void main(String[] a) {
        if (a[0].equals("same")) {
            // one land alone is Blown
            for (double kg : new double[]{1, 4}) {
                Town t = hangar(false);
                List<int[]> l = new ArrayList<>();
                for (int y = 0; y < 8; y++) for (int x = 0; x < 15; x++) for (int z = 0; z < 11; z++) if (t.at(x, y, z) != O) l.add(new int[]{x, y, z});
                Stand s = Blown.stand(t, l);
                long z = System.nanoTime();
                Blown j = new Blown(t, s, new int[]{7, 2, 5}, kg, 1);
                int by = 0; for (boolean q : j.broken) if (q) by++;
                s.blow(j.broken, j.px, j.pz);
                double one = (System.nanoTime() - z) / 1e9;
                z = System.nanoTime();
                Land w = new Land("hangar", t, new int[]{-3, -1, -3, 18, 11, 14}, Stance.still(), false);
                Burst b = new Burst(new Space(w), new double[]{7.5, 2.5, 5.5}, kg, 101325, 101325 / (287 * 288.15), true);
                b.settle(w);
                System.out.printf(Locale.ROOT, "%.0f kg in the empty hangar: Blown %d by push, %d in all, %.1f s; here %d and %d, %.1f s%n", kg, by, s.lost(), one, b.taken(w).size(), b.stand.lost(), (System.nanoTime() - z) / 1e9);
            }
            return;
        }
        if (a[0].equals("any")) {
            // hangar and hull both craft, in empty air, turned together as one likes: what the push takes
            boolean own = a[1].equals("in");
            double kg = Double.parseDouble(a[2]);
            double[][] turns = {{0, 0, 0, 1}, {90, 1, 0, 0}, {17, 0, 1, 0}, {30, 0, 0, 1}, {45, 0, 1, 0}, {77, .3, .5, 1}, {140, -1, .4, .2}, {221, .5, 1, -.7}, {0, 0, 0, 1}};
            double[][] by = a.length < 4 ? turns : new double[][]{{Double.parseDouble(a[3]), .3, .5, 1}, {Double.parseDouble(a[3]), .3, .5, 1}};
            // the last: as the first, with a charge 3 % greater
            List<Set<Long>> g = Arrays.stream(by).parallel().map(w -> {
                double kg0 = w == by[by.length - 1] ? 1.03 * kg : kg;
                double[] m = {20.3, 31.7, -11.9}, x = new double[3];
                Stance ph = new Stance(new double[]{7.5, 4, 5.5}, m).turn(w[0], w[1], w[2], w[3]);
                ph.world(7.5, 3.9, 5.5, x);
                Stance pu = new Stance(new double[]{4.5, 2.5, 2.5}, x.clone()).turn(30, 0, 0, 1).turn(w[0], w[1], w[2], w[3]);
                Town sky = new Town(); sky.ground = O;
                Land h = new Land("hangar", hangar(true), new int[]{0, -1, 0, 14, 7, 10}, ph, true), u = new Land("hull", Gas2.hull(), Gas2.HULL, pu, true), s = new Land("sky", sky, new int[]{(int) m[0] - 14, (int) m[1] - 14, (int) m[2] - 14, (int) m[0] + 14, (int) m[1] + 14, (int) m[2] + 14}, Stance.still(), false);
                if (own) pu.world(5.5, 2.5, 2.5, x); else ph.world(3.5, 1.5, 8.5, x);
                Burst b = new Burst(new Space(h, u, s), x, kg0, 101325, 101325 / (287 * 288.15), true, ph, own ? 3 : 1);
                Set<Long> t = new TreeSet<>(b.taken(h));
                for (long q : b.taken(u)) t.add(q + (100L << 40));
                return t;
            }).toList();
            StringBuilder s = new StringBuilder();
            for (Set<Long> t : g.subList(0, by.length - 1)) s.append(String.format(" %d/%d", off(g.get(0), t), t.size()));
            if (Boolean.getBoolean("all")) for (Set<Long> t : g) { StringBuilder c = new StringBuilder(t.size() + ":"); for (long v : t) if (!g.get(0).contains(v)) c.append(String.format(" %d,%d,%d", (v >> 40) - 4096, (v >> 20 & 0xFFFFF) - 4096, (v & 0xFFFFF) - 4096)); System.out.println(c); }
            System.out.printf("both craft, %s kg %s: the push takes %d blocks; turned with all: others/taken%s; for 3 %% more charge %d%n", a[2], own ? "in the hull" : "beside it", g.get(0).size(), s, off(g.get(0), g.get(by.length - 1)));
            return;
        }
        double tilt = Double.parseDouble(a[0]), kg = Double.parseDouble(a[2]);
        boolean own = a[1].equals("in");
        double[] c = own ? new double[]{5.5, 2.5, 2.5} : new double[]{3.5, 1.5, 8.5};
        int all = Integer.getInteger("turns", 8);
        List<End> e = (Burst.TRACE ? IntStream.range(0, all) : IntStream.range(0, all).parallel()).mapToObj(i -> run(tilt, own, c, kg, i % 4, i > 3 || Boolean.getBoolean("mirror") && i == 1, true)).toList();
        StringBuilder s = new StringBuilder();
        for (int i = 1; i < all; i++) s.append(String.format(" %d+%d+%d", off(e.get(0).hangar, e.get(i).hangar), off(e.get(0).hull, e.get(i).hull), off(e.get(0).parts, e.get(i).parts)));
        End f = e.get(0);
        System.out.printf(Locale.ROOT, "hull %.0f deg, %s kg %s: hangar loses %d of %d, hull %d of %d, in %d cut off; %.2f s of play; other blocks when all is turned or mirrored (hangar+hull+parts):%s%n", tilt, a[2], own ? "in the hull" : "beside it", f.hangar.size(), f.n, f.hull.size(), 153, f.parts.size(), f.b.end, s);
    }
}
