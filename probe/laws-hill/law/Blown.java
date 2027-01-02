package ua.zentix.destruction.law;

import front.OneFront;
import ua.zentix.base.api.Shock;

import java.util.*;

/**
 * Front, air and solid together, as the foundation has them: the front (#1668) brings every face its first blow, the air (#1672) has all the heat and presses from then on, the front being an advance that its suction takes back; each
 * wall is asked by {@link Break} with the push it has had so far, goes when it has had too much, lets the air through and takes its motion from it; and what is then left is asked by {@link Stand}. Air is worked only where a roof or
 * walls shut the charge in.
 */
public final class Blown {
    private static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    static final double HEAT = 4.6e6, AFTER = 10.4e6, CALM = 300, LOW = -.9 * 101325;
    final Cells t;
    final int[] c;
    final double kg;
    final Stand s;
    final boolean[] broken;
    /** When each block that the push took went, s after the burst; and the last of them. What falls falls then. */
    final double[] when;
    double lastWent;
    final Stand.Push px, pz;
    /** What the front brings to each face: peak, how long, when. With the blocks it is all an answer hangs on. */
    final double[] peak, lasts, comes;
    /** Sums beside it: J given, J paid for what flies, J the air has over what it had. */
    double given, paid, after, end;
    int byFront;
    long steps, rounds, rounds2;

    Blown(Cells t, Stand s, int[] charge, double kg, double fine) {
        this.t = t; this.s = s; c = charge; this.kg = kg;
        Tap tap = TAP.get();
        int n = s.n;
        broken = new boolean[n];
        when = new double[n];
        px = new Stand.Push(n, true, true);
        pz = new Stand.Push(n, false, true);
        int[] lo = {Integer.MAX_VALUE, Integer.MAX_VALUE}, hi = {Integer.MIN_VALUE, 0, Integer.MIN_VALUE};
        // land that was listed makes neither the building nor the worked air larger
        for (int i = 0; i < n; i++) if (!s.ground[i]) {
            lo[0] = Math.min(lo[0], s.x[i]); lo[1] = Math.min(lo[1], s.z[i]);
            hi[0] = Math.max(hi[0], s.x[i]); hi[1] = Math.max(hi[1], s.y[i]); hi[2] = Math.max(hi[2], s.z[i]);
        }
        int wide = hi[0] - lo[0] + 1, deep = hi[2] - lo[1] + 1;
        int[] tops = new int[wide * deep];
        Arrays.fill(tops, -1);
        for (int i = 0; i < n; i++) if (!s.ground[i]) { int k = (s.x[i] - lo[0]) * deep + s.z[i] - lo[1]; tops[k] = Math.max(tops[k], s.y[i]); }
        int low = 0;
        while (low < c[1] && t.at(c[0], low, c[2]).natural()) low++;
        int lift = low;
        OneFront.Wave wave = OneFront.Wave.tnt(kg);
        // the front sees the land as it lies, all it reaches, and land and water throw it back whole: no push breaks a hill
        Lie lie = BARE == 0 ? null : new Lie(60, hi[1]);
        OneFront.Land land = lie != null ? lie.front(false) : new OneFront.Land() {
            public Stuff at(int x, int y, int z) { return t.at(x + c[0], y + c[1], z + c[2]); }
            public int top(int x, int z) { x += c[0] - lo[0]; z += c[2] - lo[1]; return -c[1] + (x >= 0 && z >= 0 && x < wide && z < deep ? Math.max(tops[x * deep + z], lift - 1) : lift - 1); }
            public int low() { return lift - 4 - c[1]; }
            public int high() { return hi[1] + 1 - c[1]; }
        };
        OneFront front = new OneFront(land, 0, 0, 0, wave, 60);
// what the front takes on its way says only how much of it goes on; whether a wall is lost is asked once, here, by all the push it has had
        front.field((x, y, z, r) -> { if (s.at(x + c[0], y + c[1], z + c[2]) >= 0) byFront++; });
        peak = new double[6 * n]; lasts = new double[6 * n]; comes = new double[6 * n];
        double[] had = new double[6 * n], most = new double[6 * n], owed = new double[6 * n], asked = new double[6 * n];
        double last = 0;
        for (int i = 0; i < n; i++) for (int k = 0; k < 6; k++) {
            int x = s.x[i] + D[k][0], y = s.y[i] + D[k][1], z = s.z[i] + D[k][2];
            if (s.ground[i] || t.at(x, y, z).solid() || y < 0) continue;
            double dx = x - c[0], dy = y - c[1], dz = z - c[2], r = Math.max(.5, Math.sqrt(dx * dx + dy * dy + dz * dz)), p = wave.peak(r) * front.share(x - c[0], y - c[1], z - c[2], false), im = wave.impulse(r) * front.share(x - c[0], y - c[1], z - c[2], true);
            if (p < 100) continue;
            double cos = Math.max(0, -(dx * D[k][0] + dy * D[k][1] + dz * D[k][2]) / r);
            int o = 6 * i + k;
            peak[o] = Math.rint(Break.onFace(p, cos));
            lasts[o] = Math.E * whole(im / p, 1e6);
            comes[o] = whole(arrives(wave, r), 1e6);
            last = Math.max(last, comes[o] + lasts[o]);
        }
        if (fine == 0) return;
        // the front's curve has in it what the gas does in the open; the air gives only what the walls add to that: the same charge is worked twice on one grid, among the walls and on bare ground, and the second is taken off. So no rule
        // says what is "inside", and where nothing shuts the gas in the difference is nothing by itself. Past NEAR it is not worked, for so far off nothing of a house breaks, gas or no gas (Far)
        double far = Math.sqrt(sq(c[0], lo[0], hi[0]) + sq(c[2], lo[1], hi[2]) + sq(c[1], 0, hi[1])), cube = Math.cbrt(kg);
        boolean roof = far <= NEAR * cube;
        int edge = 3 + (int) Math.ceil(EDGE * cube);
        int[] box = {Math.min(lo[0], c[0] - 1) - edge, lie == null ? -1 : lie.floor(Math.min(lo[0], c[0] - 1) - edge, Math.min(lo[1], c[2] - 1) - edge, Math.max(hi[0], c[0] + 1) + edge, Math.max(hi[2], c[2] + 1) + edge, edge), Math.min(lo[1], c[2] - 1) - edge, Math.max(hi[0], c[0] + 1) + edge + 1, Math.max(hi[1], c[1] + 1) + edge + 1, Math.max(hi[2], c[2] + 1) + edge + 1};
        Gas air = roof ? new Gas(this::solid, box[0], box[1], box[2], box[3], box[4], box[5]) : null;
        Bare bare = roof && BARE == 0 ? Bare.of(kg, c[1] - lift, fine) : null;
        Gas own = roof && BARE == 1 ? new Gas((x, y, z) -> lie.is(x, y, z), box[0], box[1], box[2], box[3], box[4], box[5]) : null;
        Plain plain = roof && BARE > 1 ? new Plain(lie, front, kg, fine) : null;
        if (own != null) { own.fine = fine; own.from(c[0] + .5, c[1] + .5, c[2] + .5); own.give(own.at(c[0], c[1], c[2]), kg * HEAT, kg); }
        double burns = 0;
        if (air != null) {
            air.fine = fine;
            if (RIM) air.from(c[0] + .5, c[1] + .5, c[2] + .5);
            air.give(air.at(c[0], c[1], c[2]), kg * HEAT, kg);
            given = kg * HEAT;
            burns = BURNS;
        }
        int[] node = new int[6 * n], open = new int[6 * n];
        if (own != null) for (int i = 0; i < n; i++) for (int k = 0; k < 6; k++) open[6 * i + k] = own.at(s.x[i] + D[k][0], s.y[i] + D[k][1], s.z[i] + D[k][2]);
        if (bare != null) for (int i = 0; i < n; i++) for (int k = 0; k < 6; k++) open[6 * i + k] = bare.at(s.x[i] + D[k][0] - c[0], s.y[i] + D[k][1] - lift, s.z[i] + D[k][2] - c[2]);
        faces(node, air);
        double now = 0;
        int step = 0;
        boolean[] given0 = new boolean[n];
        double[] v = new double[n], x0 = new double[n];
        while (now < 4) {
            double h = step(now, fine), top = 0;
            boolean change = false;
            for (int i = 0; i < n; i++) if (!broken[i]) { double flies = 0, hard = 0; int sides = 0; for (int k = 0; k < 6; k++) {
                int o = 6 * i + k;
                if (node[o] == -2) continue;
                double u = peak[o] == 0 ? -1 : (now + h / 2 - comes[o]) / lasts[o], g = air == null ? 0 : whole(air.over(node[o]) - (bare != null ? bare.over(step, open[o]) : own != null ? own.over(open[o]) : plain.over(step, o)), 1), p = g;
                if (u >= 0 && u < 1) { p = Math.max(g, peak[o] * (1 - u) * Math.exp(-u)); owed[o] += (p - g) * h; }
                else if (u >= 1 && u < 12) p = Math.max(LOW, g - owed[o] * Math.E * (u - 1) * Math.exp(-u) / lasts[o]);
                top = Math.max(top, Math.abs(p));
                if (tap != null) tap.at(now, h, o, p, g);
                if (given0[i]) { if (p > hard) { hard = p; sides = 1 << k; } else if (p == hard && p > 0) sides |= 1 << k; continue; }
                // what sucks it takes back what has pressed it, never below rest: else a wall goes by how long a room rings, and that hangs on how the step damps it
                if (p <= 0) { had[o] = Math.max(0, had[o] + p * h); continue; }
                had[o] += p * h;
                most[o] = Math.max(most[o], p);
                // far from its limit it is asked again when it has had a tenth more; near it at every step, for the moment it goes lets the air out
                if (most[o] < 300 || had[o] < asked[o]) continue;
                long a = Break.press(t, s.x[i], s.y[i], s.z[i], most[o], had[o], k ^ 1);
                if (Break.breaks(a)) { flies = Math.max(flies, Break.speed(a)); sides |= 1 << k; continue; }
                asked[o] = Break.strain(a) < .4 ? 1.1 * had[o] : 0;
            }
            // what has given is pressed on and flies; the gap round it is as large as its face when it has gone a quarter of a metre, and only then the gas is out and the block away: who gives first does not spare its neighbours at once
            if (given0[i]) {
                v[i] += hard / s.stuff[i].mass() * h;
                x0[i] += v[i] * h;
                if (x0[i] >= .25) { when[i] = lastWent = now + h; goes(i, air, v[i], sides, node, i); change = true; }
            } else if (sides != 0) { given0[i] = true; v[i] = flies; }
            }
            if (change && air != null) { air.anew(this::solid); faces(node, air); }
            if (air != null) {
                if (now < burns) given += air.burn(kg * AFTER * Math.min(h, burns - now) / burns);
                air.on(h);
                if (own != null) { if (now < burns) own.burn(kg * AFTER * Math.min(h, burns - now) / burns); own.on(h); }
            }
            now += h;
            step++;
            if (now > last && now > burns && top < CALM) break;
        }
        end = now;
        if (air != null) { steps = air.steps; rounds = air.rounds; rounds2 = air.rounds2; }
        for (int i = 0; i < n; i++) if (given0[i] && !broken[i]) { broken[i] = true; when[i] = lastWent = end; }
        if (air != null) { after = air.energy(); }
        for (int i = 0; i < n; i++) for (int k = 0; k < 6; k++) if (had[6 * i + k] > 0 && k / 2 != 1) {
            double m = most[6 * i + k], im = had[6 * i + k];
            if (broken[i]) { double b = Blast.bore(t, s.x[i], s.y[i], s.z[i], m, im, k ^ 1); m *= b; im *= b; }
            Stand.Push to = k < 2 ? px : pz;
            to.force[i] += (k & 1) == 0 ? -Math.round(m) : Math.round(m);
            to.blow[i] += (k & 1) == 0 ? -Math.round(im) : Math.round(im);
        }
    }

    /** A share of the time gone by since the charge went off: what presses changes the slower the later it is. */
    static double step(double now, double fine) { return fine * Math.clamp(now * SHARE, FIRST, LAST); }
    static double SHARE = Double.parseDouble(System.getProperty("share", ".01")), FIRST = Double.parseDouble(System.getProperty("first", "1e-4")), LAST = Double.parseDouble(System.getProperty("last", "2e-3"));

    /** The gas of a charge on bare ground, on the grid and in the steps of the building's: worked once for a weight and a height and kept, an eighth of it, for the rest is the same turned. */
    static final class Bare {
        /** The last few asked for: some 10 MB each. */
        private static final Map<String, Bare> KEPT = Collections.synchronizedMap(new LinkedHashMap<>(16, .75f, true) { protected boolean removeEldestEntry(Map.Entry<String, Bare> e) { return size() > 8; } });
        private final int wide, high;
        private final List<float[]> at = new ArrayList<>();
        static Bare of(double kg, int y, double fine) { String k = kg + " " + y + " " + fine; Bare b = KEPT.get(k); if (b == null) KEPT.put(k, b = new Bare(kg, y, fine)); return b; }
        private Bare(double kg, int y, double fine) {
            double cube = Math.cbrt(kg);
            wide = (int) Math.ceil(5 * cube) + 1; high = y + wide;
            OneFront.Wave w = OneFront.Wave.tnt(kg);
            double till = arrives(w, wide) + Math.E * w.impulse(wide) / w.peak(wide), burns = BURNS, now = 0;
            Gas r = new Gas((a, b, c) -> b < 0, -wide, -1, -wide, wide + 1, high + 1, wide + 1);
            r.fine = fine;
            if (RIM) r.from(.5, y + .5, .5);
            r.give(r.at(0, y, 0), kg * HEAT, kg);
            double most = 1e9;
            while (now < till || most > CALM && now < 1) {
                most = 0;
                float[] f = new float[(wide + 1) * (wide + 2) / 2 * (high + 1)];
                for (int b = 0; b <= high; b++) for (int a = 0; a <= wide; a++) for (int c = 0; c <= a; c++) { float q = (float) r.over(r.at(a, b, c)); f[b * (wide + 1) * (wide + 2) / 2 + a * (a + 1) / 2 + c] = q; most = Math.max(most, Math.abs(q)); }
                at.add(f);
                double h = step(now, fine);
                if (now < burns) r.burn(kg * AFTER * Math.min(h, burns - now) / burns);
                r.on(h);
                now += h;
            }
        }
        int at(int x, int y, int z) { int a = Math.max(Math.abs(x), Math.abs(z)), c = Math.min(Math.abs(x), Math.abs(z)); return y < 0 || y > high || a > wide ? -1 : y * (wide + 1) * (wide + 2) / 2 + a * (a + 1) / 2 + c; }
        double over(int step, int node) { return node < 0 || step >= at.size() ? 0 : at.get(step)[node]; }
    }

    /** For trials: what presses on each face, and the gas's share in it. */
    interface Tap { void at(double now, double h, int face, double p, double gas); }
    static final ThreadLocal<Tap> TAP = new ThreadLocal<>();
    /** What bare ground is: 0 as before, a plain at the height of the land under the charge; 1 this land without the building; 2 a plain as near as the land is, laid along it; 3 that, as far as the land lets the front through; 4 as far as land and building do. */
    static int BARE = Integer.getInteger("bare", 3);
    static final double POWER = Double.parseDouble(System.getProperty("power", "1"));
    static final int ROUND = Integer.getInteger("round", 3);
    /** To a wave water is as hard as rock. */
    static boolean water(Stuff s) { return !s.solid() && s.density() > 500; }

    /** The land as it lies: soil, rock and water that are no part of the building. */
    private final class Lie {
        final int reach, floor, high;
        final int[] tops;
        final boolean[] any = new boolean[1];
        Lie(int reach, int roof) {
            this.reach = reach;
            tops = new int[(2 * reach + 3) * (2 * reach + 3)];
            int lo = c[1], hi = roof;
            for (int i = 0; i < s.n; i++) if (!s.ground[i]) lo = Math.min(lo, s.y[i]);
            for (int a = -reach - 1, k = 0; a <= reach + 1; a++) for (int b = -reach - 1; b <= reach + 1; b++, k++) {
                int y = Math.max(roof, c[1] + reach), least = Math.max(-1, c[1] - reach);
                while (y > least) { Stuff q = t.at(c[0] + a, y, c[2] + b); if (q.solid() || water(q)) break; y--; }
                tops[k] = y;
                lo = Math.min(lo, y + 1);
                hi = Math.max(hi, y);
            }
            floor = lo; high = hi;
        }
        boolean is(int x, int y, int z) { if (y < 0) return true; int i = s.at(x, y, z); Stuff q = t.at(x, y, z); return i >= 0 ? s.ground[i] : q.natural() || water(q); }
        int top(int x, int z) { int a = x - c[0] + reach + 1, b = z - c[2] + reach + 1; return a < 0 || b < 0 || a > 2 * reach + 2 || b > 2 * reach + 2 ? c[1] - 1 : tops[a * (2 * reach + 3) + b]; }
        OneFront.Land front(boolean bare) {
            return new OneFront.Land() {
                public Stuff at(int x, int y, int z) { x += c[0]; y += c[1]; z += c[2]; return is(x, y, z) ? ROCK : bare ? Stuff.AIR : t.at(x, y, z); }
                public int top(int x, int z) { return Lie.this.top(x + c[0], z + c[2]) - c[1]; }
                public int low() { return floor - 4 - c[1]; }
                public int high() { return high + 1 - c[1]; }
            };
        }
        /** The lowest the air is worked: as far under house and charge as beside them, or where all is land. */
        int floor(int x0, int z0, int x1, int z1, int edge) {
            int h = c[1];
            for (int i = 0; i < s.n; i++) if (!s.ground[i]) h = Math.min(h, s.y[i]);
            for (int y = h - 1 - edge; y < h; y++) for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) if (!Blown.this.solid(x, y, z)) return y - 1;
            return h - 1;
        }
        /**
         * How high over a plain the charge would have as much land as near: each column round it by 1 / (its height over that land + 1/2), land higher than the charge as much over as land lower is under, the mean of that read back.
         * On a plain its height; on an even slope none; one shaft under it is one column of many.
         */
        double height() {
            double sum = 0;
            int many = 0;
            for (int a = -ROUND; a <= ROUND; a++) for (int b = -ROUND; b <= ROUND; b++) if (a * a + b * b <= ROUND * ROUND) {
                int d = 0;
                if (is(c[0] + a, c[1], c[2] + b)) { while (d < 16 && is(c[0] + a, c[1] + d, c[2] + b)) d++; sum += 4 - 1 / (d + .5); }
                else { while (!is(c[0] + a, c[1] - 1 - d, c[2] + b)) d++; sum += 1 / (d + .5); }
                many++;
            }
            return Math.max(0, Math.rint((many / sum - .5) * 1e6) / 1e6);
        }
    }
    private static final Stuff ROCK = Stuff.of(ua.zentix.base.api.Material.FIRM, 1);

    /** The gas of the charge on a plain, asked at the faces of a house on any land: a place lower than the plain lies on it, as far from the charge. */
    private final class Plain {
        final Bare[] of;
        final int[] at;
        final float[] by;
        static final int M = 8;
        Plain(Lie lie, OneFront front, double kg, double fine) {
            double h = lie.height();
            int k0 = (int) h;
            double f = h - k0;
            of = f == 0 ? new Bare[]{Bare.of(kg, k0, fine)} : new Bare[]{Bare.of(kg, k0, fine), Bare.of(kg, k0 + 1, fine)};
            at = new int[6 * s.n * M * of.length / 2];
            by = new float[at.length];
            Arrays.fill(at, -1);
            OneFront alone = null;
            if (BARE == 3) { alone = new OneFront(lie.front(true), 0, 0, 0, OneFront.Wave.tnt(kg), 60); alone.field(null); } else if (BARE == 4) alone = front;
            int m = M / 2 * of.length;
            for (int i = 0; i < s.n; i++) if (!s.ground[i]) for (int k = 0; k < 6; k++) {
                int dx = s.x[i] + D[k][0] - c[0], dy = s.y[i] + D[k][1] - c[1], dz = s.z[i] + D[k][2] - c[2], o = (6 * i + k) * m;
                double way = alone == null ? 1 : Math.pow(alone.share(dx, dy, dz, true), POWER);
                for (int q = 0; q < of.length; q++) {
                    int up = k0 + q;
                    double w = way * (of.length == 1 ? 1 : q == 0 ? 1 - f : f), ax = Math.abs(dx), az = Math.abs(dz);
                    int y = dy + up;
                    if (y < 0 && BARE == 5) continue;
                    if (y < 0) {
                        double flat = ax * ax + az * az, on = Math.sqrt(Math.max(0, flat + dy * dy - up * up));
                        if (flat == 0) ax = on; else { ax *= on / Math.sqrt(flat); az *= on / Math.sqrt(flat); }
                        y = 0;
                    }
                    int x0 = (int) ax, z0 = (int) az;
                    for (int j = 0; j < 4; j++) {
                        double g = ((j & 1) == 0 ? 1 - ax + x0 : ax - x0) * ((j & 2) == 0 ? 1 - az + z0 : az - z0) * w;
                        if (g <= 0) continue;
                        at[o + 4 * q + j] = of[q].at(x0 + (j & 1), y, z0 + (j >> 1));
                        by[o + 4 * q + j] = (float) g;
                    }
                }
            }
        }
        double over(int step, int face) {
            int m = M / 2 * of.length;
            double p = 0;
            for (int j = 0; j < m; j++) if (at[face * m + j] >= 0) p += by[face * m + j] * of[j / 4].over(step, at[face * m + j]);
            return p;
        }
    }

    private void goes(int i, Gas air, double speed, int sides, int[] node, int b) {
        broken[i] = true;
        if (air == null || speed <= 0) return;
        // no more than the air there has: what it cannot pay the piece does not get, and flies the slower
        double j = .5 * s.stuff[i].mass() * speed * speed / Math.max(1, Integer.bitCount(sides));
        if (sides == 0) { air.pays(-1, j); paid += j; }
        for (int k = 0; k < 6; k++) if ((sides >> k & 1) != 0) { double q = Math.min(j, air.can(node[6 * b + k])); air.pays(node[6 * b + k], q); paid += q; }
    }
    /** What burns on after the burst takes as long as its gas needs to find air: a wave four and a half times across some 8 m (after Oswald 2018; est.). Measured along lines through the charge, one log before the door changed it. */
    private static final double BURNS = .08;
    /** In units of a charge's own size, m / kg^(1/3): past this from all that is asked the gas is not worked. At 4 a fence post that came nearer than the house turned it on for the house too. */
    static final boolean RIM = !Boolean.getBoolean("still");
    static double EDGE = Double.parseDouble(System.getProperty("edge", "1"));
    static final double NEAR = Double.parseDouble(System.getProperty("near", "16"));
    private static double sq(int v, int lo, int hi) { double d = Math.max(0, Math.max(lo - v, v - hi)); return d * d; }
    private static double whole(double v, double of) { return Math.rint(v * of) / of; }
    /** To the air: what covers less than half of its face, a fence or a rail, shuts nothing in. */
    private boolean solid(int x, int y, int z) { if (y < 0) return true; int i = s.at(x, y, z); if (i < 0) { Stuff q = t.at(x, y, z); return q.solid() || BARE > 0 && water(q); } return !broken[i] && s.stuff[i].solid() && s.stuff[i].cover() >= .5; }
    private void faces(int[] node, Gas air) { for (int i = 0; i < s.n; i++) for (int k = 0; k < 6; k++) { int x = s.x[i] + D[k][0], y = s.y[i] + D[k][1], z = s.z[i] + D[k][2]; node[6 * i + k] = broken[i] || s.ground[i] || solid(x, y, z) ? -2 : air == null ? -1 : air.at(x, y, z); } }
    private static double arrives(OneFront.Wave w, double r) { double s = 0; for (double x = .05; x < r; x += .1) s += .1 / Shock.front(w.peak(x)); return s; }

    /**
     * When each block goes: what the push took at its own moment, and what falls when its own last hold has gone. Which blocks fall is settled once, by all that is lost; when is asked afterwards, of the building as it stood at some of the
     * moments between, so it changes the picture and never the ruin. Sixteen moments are as many as an eye tells apart (est.).
     */
    private static double[] falls(Cells world, List<int[]> blocks, Stand s, Blown b) {
        double[] when = b.when.clone();
        boolean any = false;
        for (int i = 0; i < s.n; i++) if (!s.here[i] && !b.broken[i]) { when[i] = b.lastWent; any = true; }
        if (!any) return when;
        double[] t = java.util.stream.IntStream.range(0, s.n).filter(i -> b.broken[i]).mapToDouble(i -> b.when[i]).sorted().distinct().toArray();
        for (int k = Math.min(16, t.length) - 1, m = Math.min(16, t.length); k >= 0; k--) {
            double now = t[(int) ((long) k * (t.length - 1) / Math.max(1, m - 1))];
            Stand then = stand(world, blocks);
            for (int i = 0; i < s.n; i++) if (b.broken[i] && b.when[i] <= now) then.lose(s.x[i], s.y[i], s.z[i]);
            then.settle();
            for (int i = 0; i < s.n; i++) if (!s.here[i] && !b.broken[i] && !then.here[i]) when[i] = Math.min(when[i], now);
        }
        return when;
    }

    /** The building in one order, by height, then x, then z, whoever listed it: blocks that go in one step pay from one cell of air after each other, and in numbers of 32 bits that order shows. */
    static Stand stand(Cells world, Collection<int[]> blocks) {
        List<int[]> l = new ArrayList<>(blocks);
        l.sort(Comparator.<int[]>comparingInt(p -> p[1]).thenComparingInt(p -> p[0]).thenComparingInt(p -> p[2]));
        int[][] at = new int[3][l.size()];
        for (int i = 0; i < l.size(); i++) for (int k = 0; k < 3; k++) at[k][i] = l.get(i)[k];
        return new Stand(world, at[0], at[1], at[2]);
    }

    /** One block that is gone: where, when (s after the burst), and whether the push took it or it lost its hold. */
    public record Gone(int x, int y, int z, double when, boolean fell) {}

    /**
     * The whole law behind one call. Any thread; nothing is kept but the answer of bare ground. {@code blocks}: all that hangs together and might be reached, air left out, ground (y below the charge's floor, here y < 0) left out;
     * {@code world} answers for any place, and is asked from this thread alone. The same call gives the same blocks, whoever asks and in whatever order they are listed.
     */
    public static List<Gone> burst(Cells world, List<int[]> blocks, int x, int y, int z, double kg) {
        Stand s = stand(world, blocks);
        Blown b = new Blown(world, s, new int[]{x, y, z}, kg, 1);
        s.blow(b.broken, b.px, b.pz);
        List<Gone> l = new ArrayList<>();
        double[] when = falls(world, blocks, s, b);
        for (int i = 0; i < s.n; i++) if (!s.here[i]) l.add(new Gone(s.x[i], s.y[i], s.z[i], when[i], !b.broken[i]));
        l.sort(Comparator.comparingDouble(Gone::when));
        return l;
    }
}
