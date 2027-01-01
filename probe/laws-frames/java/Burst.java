package ua.zentix.destruction.law;

import java.util.*;

/** {@link Blown}, word by word, for blocks of several lands: front, gas and walls. A wall is asked in its own land's axes; what lies before its face is whoever's the place is. */
final class Burst {
    static final double HEAT = 4.6e6, AFTER = 10.4e6, CALM = 300, LOW = -.9 * 101325;
    static final boolean TRACE = Boolean.getBoolean("trace");
    final Space s;
    final Meets front;
    final Grids air;
    /** All blocks that can be lost: land, cell. */
    final int[] land, cell;
    final int n;
    final boolean[] broken;
    final double[] peak, lasts, comes, had, most;
    /** N s and N m s on each land as a whole, in the world's axes, about its own middle. */
    final double[][] push, turn;
    /** By block, N s in its land's axes: what it has passed on. */
    final double[][] got;
    double end, given, paid;
    final Map<Land, Integer> lost = new LinkedHashMap<>();
    Stand stand;

    /** @param ground the axes in which the ground lies flat, and its height under the charge in whole blocks */
    Burst(Space s, double[] charge, double kg, double P0, double RHO0, boolean front0) { this(s, charge, kg, P0, RHO0, front0, Stance.still(), (int) Math.max(0, Math.floor(charge[1] + 1e-6))); }
    Burst(Space s, double[] charge, double kg, double P0, double RHO0, boolean front0, Stance ground, int high) {
        this.s = s;
        double[] o = new double[3], w = new double[3];
        // front in the axes of the land whose block is nearest: a charge on a deck works in the craft's, one on the hangar's floor in the world's; and from the middle of the block of that land it is in
        int in = s.land(s.whose(charge[0], charge[1], charge[2], o));
        double near = 1e9;
        for (int k = 0; k < s.of.length; k++) { Land a = s.of[k]; a.pose.own(charge[0], charge[1], charge[2], o); for (int c = 0; c < a.holds.length; c++) if (a.wall(c)) { double x = a.x(c) + .5 - o[0], y = a.y(c) + .5 - o[1], z = a.z(c) + .5 - o[2], r = x * x + y * y + z * z; if (r < near - 1e-6) { near = r; in = k; } } }
        s.of[in].pose.own(charge[0], charge[1], charge[2], o);
        s.of[in].pose.world(Math.floor(o[0] + 1e-7) + .5, Math.floor(o[1] + 1e-7) + .5, Math.floor(o[2] + 1e-7) + .5, w);
        charge = w.clone();
        // the gas begins in the piece of whoever owns the place, so the bare ground's is asked from that piece's middle
        double[] begins = new double[3];
        int cell0 = s.whose(charge[0], charge[1], charge[2], o), l0 = s.land(cell0);
        s.of[l0].pose.world(s.of[l0].x(cell0 - s.base[l0]) + .5, s.of[l0].y(cell0 - s.base[l0]) + .5, s.of[l0].z(cell0 - s.base[l0]) + .5, begins);

        final int axes = in;
        front = new Meets(s, s.of[axes].pose, charge, kg, 1, 40);
        List<int[]> l = new ArrayList<>();
        for (int k = 0; k < s.of.length; k++) { Land a = s.of[k]; for (int c = 0; c < a.holds.length; c++) if (a.holds[c] && (a.craft || a.y(c) >= 0) && a.cells.at(a.x(c), a.y(c), a.z(c)) != Stuff.AIR) l.add(new int[]{k, c}); }
        // by height, then x, then z, as Blown
        l.sort(Comparator.<int[]>comparingInt(b -> b[0]).thenComparingInt(b -> s.of[b[0]].y(b[1])).thenComparingInt(b -> s.of[b[0]].x(b[1])).thenComparingInt(b -> s.of[b[0]].z(b[1])));
        n = l.size();
        land = new int[n]; cell = new int[n];
        for (int i = 0; i < n; i++) { land[i] = l.get(i)[0]; cell[i] = l.get(i)[1]; }
        broken = new boolean[n];
        peak = new double[6 * n]; lasts = new double[6 * n]; comes = new double[6 * n]; had = new double[6 * n]; most = new double[6 * n];
        push = new double[s.of.length][3]; turn = new double[s.of.length][3]; got = new double[n][3];
        air = new Grids(s, P0, RHO0, charge);
        double[] owed = new double[6 * n], asked = new double[6 * n];
        int[][] who = new int[6 * n][];
        double[][] part = new double[6 * n][];
        double[][] at = new double[6 * n][], flat = new double[6 * n][];
        int[] buf = new int[64]; double[] bs = new double[64];
        double last = 0;
        for (int i = 0; i < n; i++) for (int d = 0; d < 6; d++) {
            Land a = s.of[land[i]];
            int c = cell[i], e = 6 * i + d;
            a.pose.world(a.x(c) + .5 + Grids.D[d][0], a.y(c) + .5 + Grids.D[d][1], a.z(c) + .5 + Grids.D[d][2], w);
            double x = w[0] - charge[0], y = w[1] - charge[1], z = w[2] - charge[2];
            at[e] = new double[]{x, y, z};
            flat[e] = ground.in(w[0] - begins[0], w[1] - begins[1], w[2] - begins[2]);
            press(e, who, part, buf, bs);
            if (!front0 || who[e] == null) continue;
            double r = Math.max(.5, Math.sqrt(x * x + y * y + z * z)), p = front.peak(r) * front.share(w[0], w[1], w[2], false), im = front.impulse(r) * front.share(w[0], w[1], w[2], true);
            if (p < 100) continue;
            double[] v = a.pose.out(Grids.D[d][0], Grids.D[d][1], Grids.D[d][2]);
            double cos = Math.max(0, -(x * v[0] + y * v[1] + z * v[2]) / r);
            if (r <= .5) cos = 0;
            peak[e] = Math.rint(Break.onFace(p, Math.rint(cos * 1e9) / 1e9));
            lasts[e] = Math.E * whole(im / p, 1e6);
            comes[e] = whole(arrives(front.wave, r), 1e6);
            last = Math.max(last, comes[e] + lasts[e]);
        }
        Blown.Bare bare = front0 ? Blown.Bare.of(kg, high, 1) : null;
        air.give(charge[0], charge[1], charge[2], kg * HEAT, kg);
        given = kg * HEAT;
        int span = 1;
        // how far the wave runs to and fro: along the axes of the charge's own land, until a wall of anyone's
        for (int k = 0; k < 3; k++) { int m = 1; for (int q = -1; q <= 1; q += 2) for (int i = 1; i < 24; i++) { double[] v = s.of[axes].pose.out(k == 0 ? q * i : 0, k == 1 ? q * i : 0, k == 2 ? q * i : 0); int c = s.whose(charge[0] + v[0], charge[1] + v[1], charge[2] + v[2], o); if (c >= 0 && s.wall(c)) break; m++; } span = Math.max(span, m); }
        double burns = 4.5 * Math.min(span, 12) / 450, now = 0, tick = 0;
        boolean moves = false;
        for (Land a : s.of) for (int k = 0; k < 3; k++) moves |= a.pose.speed[k] != 0 || a.pose.spin[k] != 0;
        boolean[] goes = new boolean[n];
        double[] v = new double[n], gone = new double[n];
        int step = 0;
        while (now < 4) {
            if (moves && now >= tick - 1e-9) { if (tick > 0) air.after(); air.make(.05); tick += .05; for (int e = 0; e < 6 * n; e++) press(e, who, part, buf, bs); if (tick > .06) for (int e = 0; e < 6 * n; e++) { Land a = s.of[land[e / 6]]; int c = cell[e / 6], d = e % 6; a.pose.later(now).world(a.x(c) + .5 + Grids.D[d][0], a.y(c) + .5 + Grids.D[d][1], a.z(c) + .5 + Grids.D[d][2], w); flat[e] = ground.in(w[0] - begins[0], w[1] - begins[1], w[2] - begins[2]); } }
            double h = Blown.step(now, 1), top = 0;
            if (moves) h = Math.min(h, tick - now);
            boolean change = false;
            for (int i = 0; i < n; i++) if (!broken[i]) {
                double flies = 0, hard = 0;
                int sides = 0;
                Land a = s.of[land[i]];
                for (int d = 0; d < 6; d++) {
                    int e = 6 * i + d;
                    if (who[e] == null) continue;
                    double g = 0;
                    for (int k = 0; k < who[e].length; k++) g += part[e][k] * air.air.over(who[e][k]);
                    if (bare != null) g -= bare(bare, step, flat[e], high + .5);
                    g = whole(g, 1);
                    double u = peak[e] == 0 ? -1 : (now + h / 2 - comes[e]) / lasts[e], p = g;
                    if (u >= 0 && u < 1) { p = Math.max(g, peak[e] * (1 - u) * Math.exp(-u)); owed[e] += (p - g) * h; }
                    else if (u >= 1 && u < 12) p = Math.max(LOW, g - owed[e] * Math.E * (u - 1) * Math.exp(-u) / lasts[e]);
                    top = Math.max(top, Math.abs(p));
                    got[i][d / 2] -= Grids.D[d][d / 2] * p * h;
                    if (goes[i]) { if (p > hard) { hard = p; sides = 1 << d; } else if (p == hard && p > 0) sides |= 1 << d; continue; }
                    if (p <= 0) continue;
                    had[e] += p * h;
                    most[e] = Math.max(most[e], p);
                    if (most[e] < 300 || had[e] < asked[e]) continue;
                    int c = cell[i];
                    long q = Break.press(a.cells, a.x(c), a.y(c), a.z(c), most[e], had[e], d ^ 1);
                    if (Break.breaks(q)) { flies = Math.max(flies, Break.speed(q)); sides |= 1 << d; continue; }
                    asked[e] = Break.strain(q) < .4 ? 1.1 * had[e] : 0;
                }
                if (goes[i]) {
                    v[i] += hard / a.cells.at(a.x(cell[i]), a.y(cell[i]), a.z(cell[i])).mass() * h;
                    gone[i] += v[i] * h;
                    if (gone[i] >= .25) { goes(i, v[i], sides, who, part); change = true; }
                } else if (sides != 0) { goes[i] = true; v[i] = flies; }
            }
            if (change) {
                pay();
                if (moves) { air.after(now - tick + .05); air.make(tick - now); } else air.make(0);
                for (int e = 0; e < 6 * n; e++) press(e, who, part, buf, bs);
            }
            if (now < burns) air.air.burn(kg * AFTER * Math.min(h, burns - now) / burns);
            air.air.on(h, moves ? tick - now : 1);
            if (TRACE) { int q = 0; for (boolean b : goes) if (b) q++; double e2 = 0, m2 = 0; for (double e : air.air.energy) e2 += e * e; for (double e : peak) m2 += e; System.out.printf("T %d %.15g %.9g %d %d %d %.12g%n", step, e2, top, q, air.air.n, air.links, m2); }
            now += h;
            step++;
            if (now > last && now > burns && top < CALM) break;
        }
        end = now;
        for (int i = 0; i < n; i++) if (goes[i] && !broken[i]) { broken[i] = true; s.of[land[i]].gone[cell[i]] = true; }
        // on each land as a whole; a block that is thrown has taken its own push with it
        for (int i = 0; i < n; i++) if (!broken[i]) {
            Land a = s.of[land[i]];
            double[] f = a.pose.out(got[i][0], got[i][1], got[i][2]), x = new double[3];
            a.pose.world(a.x(cell[i]) + .5, a.y(cell[i]) + .5, a.z(cell[i]) + .5, x);
            for (int k = 0; k < 3; k++) { push[land[i]][k] += f[k]; x[k] -= a.pose.at[k]; }
            for (int k = 0; k < 3; k++) turn[land[i]][k] += x[(k + 1) % 3] * f[(k + 2) % 3] - x[(k + 2) % 3] * f[(k + 1) % 3];
        }
    }

    /** What of the world stands then. */
    void settle(Land world) {
        List<int[]> b = new ArrayList<>();
        int k = Arrays.asList(s.of).indexOf(world);
        for (int i = 0; i < n; i++) if (land[i] == k) b.add(new int[]{world.x(cell[i]), world.y(cell[i]), world.z(cell[i]), i});
        stand = Blown.stand(world.cells, b);
        Stand.Push px = new Stand.Push(stand.n, true, true), pz = new Stand.Push(stand.n, false, true);
        boolean[] gone = new boolean[stand.n];
        for (int[] q : b) {
            int j = stand.at(q[0], q[1], q[2]), i = q[3];
            gone[j] = broken[i];
            for (int d = 0; d < 6; d++) if (d / 2 != 1 && had[6 * i + d] > 0) {
                double m = most[6 * i + d], im = had[6 * i + d];
                if (broken[i]) { double r = Blast.bore(world.cells, q[0], q[1], q[2], m, im, d ^ 1); m *= r; im *= r; }
                Stand.Push to = d < 2 ? px : pz;
                to.force[j] += (d & 1) == 0 ? -Math.round(m) : Math.round(m);
                to.blow[j] += (d & 1) == 0 ? -Math.round(im) : Math.round(im);
            }
        }
        stand.blow(gone, px, pz);
    }

    private void press(int e, int[][] who, double[][] part, int[] buf, double[] bs) {
        int i = e / 6;
        who[e] = null;
        if (broken[i]) return;
        int m = air.pressing(land[i], cell[i], e % 6, Grids.DOORS, buf, bs);
        if (m == 0) return;
        who[e] = Arrays.copyOf(buf, m); part[e] = Arrays.copyOf(bs, m);
    }

    /** J asked of a piece in this step, by piece: paid together at its end, so who stands first in the list does not pay first. */
    private final Map<Integer, Double> owes = new TreeMap<>();
    private void pay() { for (var w : owes.entrySet()) { double q = Math.min(w.getValue(), .5 * air.air.energy[w.getKey()]); air.air.energy[w.getKey()] -= q; paid += q; } owes.clear(); }

    private void goes(int i, double speed, int sides, int[][] who, double[][] part) {
        broken[i] = true;
        Land a = s.of[land[i]];
        int c = cell[i];
        a.gone[c] = true;
        if (speed <= 0) return;
        double j = .5 * a.cells.at(a.x(c), a.y(c), a.z(c)).mass() * speed * speed / Math.max(1, Integer.bitCount(sides));
        for (int d = 0; d < 6; d++) if ((sides >> d & 1) != 0 && who[6 * i + d] != null) {
            // each of those before the face pays by its share of it
            int[] w = who[6 * i + d];
            double all = 0;
            for (double f : part[6 * i + d]) all += f;
            for (int k = 0; k < w.length; k++) { double f = j * part[6 * i + d][k] / all; if (w[k] < 0) { air.air.outEnergy -= f; paid += f; } else owes.merge(w[k], f, Double::sum); }
        }
    }

    /** The bare ground's, between its places. */
    private static double bare(Blown.Bare b, int step, double[] at, double high) {
        double x = at[0], y = at[1] + high - .5, z = at[2], sum = 0;
        int i = (int) Math.floor(x + 1e-9), j = (int) Math.floor(y + 1e-9), k = (int) Math.floor(z + 1e-9);
        double fx = Math.max(0, x - i), fy = Math.max(0, y - j), fz = Math.max(0, z - k);
        for (int c = 0; c < 8; c++) {
            double g = ((c & 1) == 0 ? 1 - fx : fx) * ((c & 2) == 0 ? 1 - fy : fy) * ((c & 4) == 0 ? 1 - fz : fz);
            if (g > 1e-6) sum += g * b.over(step, b.at(i + (c & 1), j + (c >> 1 & 1), k + (c >> 2)));
        }
        return sum;
    }
    private static double whole(double v, double of) { return Math.rint(v * of) / of; }
    private static double arrives(OneFront.Wave w, double r) { double s = 0; for (double x = .05; x < r; x += .1) s += .1 / ua.zentix.base.api.Shock.front(w.peak(x)); return s; }
    /** Blocks of a land the push took, as its own places. */
    Set<Long> taken(Land a) { Set<Long> t = new HashSet<>(); for (int i = 0; i < n; i++) if (broken[i] && s.of[land[i]] == a) t.add(Town.key(a.x(cell[i]), a.y(cell[i]), a.z(cell[i]))); return t; }
}
