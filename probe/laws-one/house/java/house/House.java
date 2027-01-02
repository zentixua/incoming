package ua.zentix.destruction.law;

import air.Room;
import front.OneFront;
import ua.zentix.base.api.Shock;

import java.util.*;
import java.util.stream.*;

/**
 * One charge in one house, by the three real laws together: the front (#1668) finds what comes to each face, the air (#1672) has all the heat and presses, and the building bends and breaks by its own joints in time.
 * Each face is given the greater of front and gas; what the pressure does to a block the air behind that face pays for; what has come loose leaves and opens the wall. The sums of J, N s and kg are kept beside it.
 */
final class House {
    /** Panes alone break by the front's own rule, or every block does ("the front's quick answer"). */
    static boolean quick;
    /** How often what hangs on nothing is let go, s; how fine the air and the pressures go, beside the building. */
    static final double BASE = Double.parseDouble(System.getProperty("base", "1"));
    static double LOOK = Double.parseDouble(System.getProperty("look", ".00416666")), AIR = Double.parseDouble(System.getProperty("air", "4"));
    static final double HEAT = 4.6e6;
    /** What its gas gives when it burns with the air of the room, J/kg, spread over 4.5 crossings of the room by the wave (Oswald 2018, after Hager 2006); under 1.6 kg/m3 there is air enough for all. */
    static final double AFTER = Double.parseDouble(System.getProperty("after", "10.4e6"));
    double burns;
    final Quick d;
    final Room air;
    final OneFront front;
    final OneFront.Wave wave;
    final int[] c;
    final double kg;
    final Map<Long, Integer> who = new HashMap<>();
    final TreeMap<Double, List<Integer>> due = new TreeMap<>();
    final Town town;
    final int n;
    /** By block and side: the piece of air before it, -1 the open, -2 no face; peak and push of the front there, when it comes. */
    final int[] node;
    final double[] peak, lasts, comes;
    int byFront;
    // the account
    double given, work, weightWork, damped, left, kinetic0;
    final double[] pressed = new double[3], ground = new double[3], took = new double[3], drag = new double[3];
    double heavy;
    static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    boolean account;

    House(Town t, List<int[]> at, int[] charge, double kg, double fine) {
        town = t;
        c = charge;
        this.kg = kg;
        d = new Quick(t, at, fine);
        n = d.n;
        for (int i = 0; i < n; i++) who.put(Town.key(d.s.x[i], d.s.y[i], d.s.z[i]), i);
        int[] lo = {999, 0, 999}, hi = {-999, 0, -999};
        for (int i = 0; i < n; i++) { lo[0] = Math.min(lo[0], d.s.x[i]); lo[2] = Math.min(lo[2], d.s.z[i]); hi[0] = Math.max(hi[0], d.s.x[i]); hi[1] = Math.max(hi[1], d.s.y[i]); hi[2] = Math.max(hi[2], d.s.z[i]); }
        air = new Room(this::solid, c, lo[0] - 3, -1, lo[2] - 3, hi[0] + 4, hi[1] + 4, hi[2] + 4);
        wave = OneFront.Wave.tnt(kg);
        int[] tops = new int[1 << 16];
        Arrays.fill(tops, -1);
        for (int i = 0; i < n; i++) { int k = d.s.x[i] + 128 << 8 | d.s.z[i] + 128; tops[k] = Math.max(tops[k], d.s.y[i]); }
        // in the event's own places, so that a pane's chance is drawn from where it stands in the event
        OneFront.Land land = new OneFront.Land() {
            public Stuff at(int x, int y, int z) { Stuff s = t.at(x + c[0], y + c[1], z + c[2]); return quick || s == Stuffs.GLASS || !s.solid() ? s : Stuffs.FIRM; }
            public int top(int x, int z) { x += c[0]; z += c[2]; return -c[1] + (Math.abs(x) < 128 && Math.abs(z) < 128 ? tops[x + 128 << 8 | z + 128] : -1); }
            public int low() { return -4 - c[1]; }
            public int high() { return hi[1] + 1 - c[1]; }
        };
        front = new OneFront(land, 0, 0, 0, wave, 60);
        Map<Integer, Double> gone = new HashMap<>();
        long begun = System.nanoTime();
        front.field((x, y, z, r) -> { Integer i = who.get(Town.key(x + c[0], y + c[1], z + c[2])); if (i != null) gone.merge(i, arrives(r), Math::min); });
        nsFront = System.nanoTime() - begun;
        gone.forEach((i, s) -> due.computeIfAbsent(s, k -> new ArrayList<>()).add(i));
        byFront = gone.size();
        node = new int[6 * n];
        peak = new double[6 * n];
        lasts = new double[6 * n];
        comes = new double[6 * n];
        for (int i = 0; i < n; i++) for (int k = 0; k < 6; k++) {
            int x = d.s.x[i] + D[k][0], y = d.s.y[i] + D[k][1], z = d.s.z[i] + D[k][2];
            if (t.at(x, y, z).solid() || y < 0) continue;
            double dx = x - c[0], dy = y - c[1], dz = z - c[2], r = Math.max(.5, Math.sqrt(dx * dx + dy * dy + dz * dz)), p = wave.peak(r) * front.share(x - c[0], y - c[1], z - c[2], false), im = wave.impulse(r) * front.share(x - c[0], y - c[1], z - c[2], true);
            if (p < 100) continue;
            // the side of the block looks along D; the wave comes to it against that
            double cos = front.onto(x - c[0], y - c[1], z - c[2], -D[k][0], -D[k][1], -D[k][2]), f = Break.onFace(p, cos);
            // in whole pascals and microseconds: what is handed over must not carry which way round it was summed
            peak[6 * i + k] = Math.rint(f);
            lasts[6 * i + k] = Math.rint(im / p * 1e6) / 1e6;
            double by = front.seconds(x - c[0], y - c[1], z - c[2]);
            comes[6 * i + k] = Math.rint((by < 0 ? arrives(r) : by) * 1e6) / 1e6;
            last = Math.max(last, comes[6 * i + k]);
        }
        air.give(c[0] + .5, c[1] + .5, c[2] + .5, .6, kg * HEAT, kg);
        given = kg * HEAT;
        // how far the charge's own room goes, by what stands in the way
        int wide = 1;
        for (int k = 0; k < 6; k += 2) { int l = 1; for (int q = k; q < k + 2; q++) for (int m = 1; m < 24 && !t.at(c[0] + m * D[q][0], c[1] + m * D[q][1], c[2] + m * D[q][2]).solid() && c[1] + m * D[q][1] >= 0; m++) l++; wide = Math.max(wide, l); }
        burns = AFTER > 0 ? 4.5 * wide / 450 : 0;
        faces();
        d.outer = new double[3 * n];
    }

    private boolean solid(int x, int y, int z) {
        if (y < 0) return true;
        Integer i = who.get(Town.key(x, y, z));
        return i != null && d.s.here[i] && d.s.stuff[i].solid();
    }

    private double arrives(double r) {
        double s = 0;
        for (double x = .05; x < r; x += .1) s += .1 / Shock.front(wave.peak(x));
        return s;
    }

    private void faces() {
        for (int i = 0; i < n; i++) for (int k = 0; k < 6; k++) {
            int x = d.s.x[i] + D[k][0], y = d.s.y[i] + D[k][1], z = d.s.z[i] + D[k][2];
            node[6 * i + k] = !d.s.here[i] || solid(x, y, z) ? -2 : air.at(x, y, z);
        }
    }

    /** Until {@code most} s; steps that follow from the time since the burst alone. */
    void run(double most, double fine) {
        double t = 0, look = 0;
        double[] was = new double[3 * n];
        while (t < most) {
            if (t > .5 && t - d.last > .5 && d.still()) break;
            double h = fine * AIR * (t < .03 ? 5e-5 : t < .3 ? 2.5e-4 : 1e-3);
            boolean change = false;
            while (!due.isEmpty() && due.firstKey() <= t) for (int i : due.pollFirstEntry().getValue()) if (d.s.here[i]) { leaves(i); d.s.take(i); d.fell.add(i); change = true; }
            if (t >= look) {
                int many = d.fell.size();
                double[] v = d.v.clone();
                d.s.release(d.fell);
                for (int k = many; k < d.fell.size(); k++) { int i = d.fell.get(k); System.arraycopy(v, 6 * i, d.v, 6 * i, 6); leaves(i); change = true; }
                look += LOOK;
            }
            long z0 = System.nanoTime();
            if (change && !calm) { air.anew(this::solid); faces(); }
            nsMesh += System.nanoTime() - z0;
            Arrays.fill(d.outer, 0);
            boolean any = false;
            double top = 0;
            z0 = System.nanoTime();
            if (!calm) for (int i = 0; i < n; i++) if (d.s.here[i]) for (int k = 0; k < 6; k++) {
                int o = 6 * i + k;
                if (node[o] == -2) continue;
                double p = press(o, t);
                if (p == 0) continue;
                any = true;
                top = Math.max(top, Math.abs(p));
                for (int a = 0; a < 3; a++) d.outer[3 * i + a] -= p * D[k][a];
            }
            // when what presses is less than a strong wind, and no front is still to come, the air's part in the breaking is over: from here on it goes in cubes
            if (!calm && CALM > 0 && t > last && t > burns && top < CALM) { calm = true; calmAt = t; }
            nsFace += System.nanoTime() - z0;
            z0 = System.nanoTime();
            for (int i = 0; i < n; i++) for (int a = 0; a < 3; a++) was[3 * i + a] = d.s.q[6 * i + a];
            // whole steps of the building; what is over is taken along in the next round
            while (d.time < t + h) { if (account) sums(); d.step(); if (account) held(); }
            nsSolid += System.nanoTime() - z0;
            z0 = System.nanoTime();
            if (any && !calm) for (int i = 0; i < n; i++) if (d.s.here[i]) for (int k = 0; k < 6; k++) {
                int o = 6 * i + k;
                if (node[o] == -2) continue;
                double p = press(o, t);
                if (p == 0) continue;
                double w = 0;
                for (int a = 0; a < 3; a++) w -= p * D[k][a] * (d.s.q[6 * i + a] - was[3 * i + a]);
                work += w;
                air.pays(node[o], w);
            }
            if (!calm && burns > 0 && t < burns) given += air.burn(kg * AFTER * Math.min(h, burns - t) / burns);
            if (!calm) air.on(h);
            nsAir += System.nanoTime() - z0;
            t += h;
        }
        d.s.release(d.fell);
        end = t;
    }

    double end, last, calmAt;
    boolean calm;
    long nsFront, nsMesh, nsFace, nsSolid, nsAir;
    static final double CALM = Double.parseDouble(System.getProperty("calm", "300"));

    private double press(int o, double t) {
        double g = air.over(node[o]);
        return t < comes[o] || peak[o] == 0 ? g : Math.max(g, peak[o] * Math.exp(-(t - comes[o]) / lasts[o]));
    }

    private void leaves(int i) {
        if (!account) return;
        double m = d.s.mass[i];
        for (int a = 0; a < 3; a++) { took[a] += m * d.v[6 * i + a]; left += .5 * m * d.v[6 * i + a] * d.v[6 * i + a]; left += m / 12 * d.v[6 * i + 3 + a] * d.v[6 * i + 3 + a]; }
        for (int k = 0; k < 6; k++) d.v[6 * i + k] = 0;
    }

    /** What the ground, the weight and the damping give in the step that comes, by the numbers of the step before: N s and J. */
    private void sums() {
        for (int i = 0; i < n; i++) if (d.s.here[i]) for (int a = 0; a < 3; a++) {
            double v = d.v[6 * i + a], m = d.s.mass[i];
            pressed[a] += d.outer[3 * i + a] * d.dt;
            drag[a] += d.alpha * d.dt * m * v;
            if (a == 1) { heavy -= m * 9.81 * d.dt; weightWork -= m * 9.81 * v * d.dt; }
        }
    }

    /** What the joints to the ground gave in the step just made. */
    private void held() {
        for (int e = 0; e < d.inertia; e++) if (d.g.b[e] < 0) for (int a = 0; a < 3; a++) ground[a] += d.w[6 * e + a] * d.dt;
    }

    double[] motion() {
        double[] p = new double[4];
        for (int i = 0; i < n; i++) if (d.s.here[i]) for (int a = 0; a < 3; a++) {
            double m = d.s.mass[i], v = d.v[6 * i + a];
            p[a] += m * v;
            p[3] += .5 * m * v * v + m / 12 * d.v[6 * i + 3 + a] * d.v[6 * i + 3 + a];
        }
        return p;
    }

    Set<List<Integer>> lost() {
        Set<List<Integer>> s = new HashSet<>();
        for (int i : d.fell) s.add(List.of(d.s.x[i], d.s.y[i], d.s.z[i]));
        return s;
    }

    static Set<List<Integer>> of(Town t, List<int[]> at, int[] c, double kg, double fine, double[] say) {
        fine *= BASE;
        House h;
        synchronized (House.class) { h = new House(t, at, c, kg, .8 * fine); }
        long z = System.nanoTime();
        h.run(12, fine);
        if (Boolean.getBoolean("cost")) System.out.printf(Locale.ROOT, "   %.1f kg: front %.2f s, shaping the air %.2f, its pressure on faces %.2f, air %.2f, solid %.2f; calm at %.3f of %.2f s; pieces of air %d, blocks %d%n", kg, h.nsFront / 1e9, h.nsMesh / 1e9, h.nsFace / 1e9, h.nsAir / 1e9, h.nsSolid / 1e9, h.calmAt, h.end, h.air.pieces(), at.size());
        if (say != null) { say[0] = h.byFront; say[1] = h.end; say[2] = (System.nanoTime() - z) / 1e9; say[3] = h.d.s.unsettled ? 1 : 0; }
        return h.lost();
    }

    static Object[][] SCENES = {{"cottage, on its floor", Buildings.cottage(), new int[]{3, 1, 5}}, {"five storeys, second floor", Trial.storeys(2), new int[]{7, 6, 6}}, {"flats, a room of the ground floor", Buildings.flats(), new int[]{8, 1, 3}},
        {"wooden house", (Town) Home.OF[0][1], new int[]{4, 1, 5}}, {"brick house", (Town) Home.OF[1][1], new int[]{4, 1, 5}}, {"stone house", (Town) Home.OF[2][1], new int[]{4, 1, 5}},
        {"tower, in its foot", Buildings.tower(), new int[]{3, 1, 3}}};

    public static void main(String[] a) {
        quick = a[0].equals("quick");
        Solid.strength = Double.parseDouble(a[1]);
        Object[] o = SCENES[Integer.parseInt(a[2])];
        Town t = (Town) o[1];
        int[] c = (int[]) o[2];
        List<int[]> at = Trial.blocks(t);
        double[] kgs = Arrays.stream(a, 3, a.length).mapToDouble(Double::parseDouble).toArray();
        String[] out = new String[kgs.length];
        IntStream.range(0, kgs.length).parallel().forEach(k -> { double[] s = new double[4]; Set<List<Integer>> l = of(t, at, c, kgs[k], 1, s); out[k] = String.format(Locale.ROOT, "%s, %.1f kg: %d of %d blocks lost, %.0f by the front's own rule; %.2f s of play in %.1f s", o[0], kgs[k], l.size(), at.size(), s[0], s[1], s[2]); });
        for (String s : out) System.out.println(s);
    }
}
