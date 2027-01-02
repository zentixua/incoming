package ua.zentix.destruction.law;

import swift.Sweep;
import ua.zentix.base.api.Shock;

import java.util.*;

/**
 * One building under fronts that come from outside, by the solid as it is. As {@code House} of laws-one has it, but the front is the burst's own, shared by all; the open air has no state (foundation, section 6), so no gas is
 * put into a building the charge is not in, and its rooms' air sleeps; and the clock is the building's own, from the moment the front meets it.
 */
final class Plot {
    /** The step in steps of Quick; 0: what the building itself allows, {@link Rest}; below 0: so much of that. */
    static double LONG = Double.parseDouble(System.getProperty("long", "0"));
    final Ward.House house;
    final Quick slow;
    final Light fast;
    final Solid s;
    final int n;
    /** When the front meets the building, s after the burst; the building's own time after that. */
    double begins = Double.MAX_VALUE, t, look, ends;
    /** Faces that are pressed: block, side, peak, how long, when. */
    final int[] face, side;
    final double[] peak, lasts, comes;
    final double[] until;
    final int[] order;
    private final TreeMap<Double, List<Integer>> due = new TreeMap<>();
    /** Blocks as they are lost: which, and when, s after the burst. */
    int[] lost = new int[64];
    float[] when = new float[64];
    int many;
    boolean calm, done;
    double last;
    /** Thread time in the solid, ns. */
    long ns;

    /** How long the wave has been on its way, s, by half metres. */
    static float[] arrivals(Sweep.Wave w, int reach) {
        float[] a = new float[2 * reach + 8];
        double s = 0;
        for (int k = 0; k < a.length; k++) { a[k] = (float) s; for (int j = 0; j < 5; j++) s += .1 / Shock.front(w.peak(Math.max(.05, k * .5 + j * .1 + .05))); }
        return a;
    }

    /** One charge: its front, when that comes where, and whether its gas is this building's. */
    record Charge(double kg, double x, double y, double z, Sweep f, Sweep.Wave wave, float[] arrives, Map<Long, Float> panes) {
        /** Near by the field itself is in blocks, and has said already which panes go. */
        boolean close(Ward.House h) { double m = Sweep.N - 1; return panes != null && h.x() - x >= -m && h.x() + h.wide() - x <= m && h.z() - z >= -m && h.z() + h.deep() - z <= m && h.high() - y <= m; }
    }

    /** What the air of its rooms has to do with it, if a charge is in it. */
    private Breath air;
    private final int[] node;
    private double burns, burning;
    private final List<Charge> inside = new ArrayList<>();
    private final float[][] was;
    /** Thread time in the air, ns. */
    long nsAir;

    Plot(Ward.House h, List<Charge> charges, boolean quick) {
        house = h;
        Quick q = Rest.of(h);
        s = q.s;
        n = s.n;
        slow = quick ? null : q;
        one = charges.size() == 1;
        gave = new double[6 * n];
        fast = quick ? new Light(q, LONG == 0 ? Rest.step(h, q) : LONG < 0 ? -LONG * Rest.step(h, q) : LONG * q.dt) : null;
        int c6 = 6 * n * charges.size();
        int[] fc = new int[c6], sd = new int[c6];
        double[] pk = new double[c6], ls = new double[c6], cm = new double[c6];
        int m = 0;
        Map<Long, Integer> who = new HashMap<>();
        for (int i = 0; i < n; i++) who.put(Town.key(s.x[i], s.y[i], s.z[i]), i);
        Map<Integer, Double> gone = new TreeMap<>();
        for (Charge q0 : charges) {
        Sweep f = q0.f;
        Sweep.Wave wave = q0.wave;
        float[] arrives = q0.arrives;
        double ox = q0.x, oy = q0.y, oz = q0.z;
        boolean close = q0.close(h);
        Sweep.Box b = close ? null : f.box(h.x(), h.z(), h.x() + h.wide() - 1, h.z() + h.deep() - 1, (x, y, z, r) -> {
            Integer i = who.get(Town.key(x - h.x(), y, z - h.z()));
            // panes and what has no joint to speak of go by the front's own rule, all else by its joints
            if (i != null && (s.stuff[i] == Stuffs.GLASS || !s.stuff[i].solid())) gone.merge(i, (double) at(arrives, r), Math::min);
        });
        if (close) for (int i = 0; i < n; i++) { Float r = q0.panes.get(Town.key(s.x[i] + h.x(), s.y[i], s.z[i] + h.z())); if (r != null && (s.stuff[i] == Stuffs.GLASS || !s.stuff[i].solid())) gone.merge(i, (double) at(arrives, r), Math::min); }
        for (int i = 0; i < n; i++) for (int k = 0; k < 6; k++) {
            int[] d = House.D[k];
            int x = s.x[i] + d[0], y = s.y[i] + d[1], z = s.z[i] + d[2];
            if (y < 0 || h.town().at(x, y, z).solid()) continue;
            double dx = x + h.x() - ox, dy = y - oy, dz = z + h.z() - oz, r = Math.max(.5, Math.sqrt(dx * dx + dy * dy + dz * dz));
            double p = wave.peak(r) * (close ? f.share(x + h.x(), y, z + h.z(), false) : b.share(x + h.x(), y, z + h.z(), false));
            if (p < 100) continue;
            double im = wave.impulse(r) * (close ? f.share(x + h.x(), y, z + h.z(), true) : b.share(x + h.x(), y, z + h.z(), true));
            double cos = f.onto(x + h.x(), y, z + h.z(), -d[0], -d[1], -d[2]), by = f.seconds(x + h.x(), y, z + h.z());
            fc[m] = i;
            sd[m] = k;
            pk[m] = Math.rint(Break.onFace(p, cos));
            ls[m] = Math.rint(im / p * 1e6) / 1e6;
            cm[m] = Math.rint((by < 0 ? at(arrives, r) : by) * 1e6) / 1e6;
            begins = Math.min(begins, cm[m++]);
        }
        if (q0.kg > 0 && ox >= h.x() && ox < h.x() + h.wide() && oz >= h.z() && oz < h.z() + h.deep() && oy < h.high()) inside.add(q0);
        }
        face = Arrays.copyOf(fc, m); side = Arrays.copyOf(sd, m); peak = Arrays.copyOf(pk, m); lasts = Arrays.copyOf(ls, m); comes = Arrays.copyOf(cm, m);
        if (!inside.isEmpty()) begins = 0;
        for (int k = 0; k < m; k++) { comes[k] = Math.max(0, comes[k] - begins); ends = Math.max(ends, comes[k]); }
        gone.forEach((i, at) -> due.computeIfAbsent(Math.max(0, at - begins), k -> new ArrayList<>()).add(i));
        until = null;
        order = null;
        begins0 = begins;
        first = new TreeMap<>(due);
        if (inside.isEmpty()) { node = null; was = null; }
        else {
            air = new Breath(this::solid, -3, -1, -3, h.wide() + 3, h.high() + 4, h.deep() + 3);
            int wide = 1;
            for (Charge c : inside) {
                int x = (int) Math.floor(c.x) - h.x(), y = (int) Math.floor(c.y), z = (int) Math.floor(c.z) - h.z();
                air.give(air.at(x, y, z), c.kg * House.HEAT, c.kg);
                burning += c.kg * House.AFTER;
                for (int k = 0; k < 6; k += 2) { int l = 1; for (int o = k; o < k + 2; o++) for (int i = 1; i < 24 && !h.town().at(x + i * House.D[o][0], y + i * House.D[o][1], z + i * House.D[o][2]).solid() && y + i * House.D[o][1] >= 0; i++) l++; wide = Math.max(wide, l); }
            }
            burns = 4.5 * wide / 450;
            node = new int[6 * n];
            was = new float[3][n];
            faces();
        }
        if (m == 0 && air == null) done = true;
        if (slow != null) slow.outer = new double[3 * n];
    }

    private boolean solid(int x, int y, int z) {
        if (y < 0) return true;
        if (at == null) { at = new HashMap<>(); for (int i = 0; i < n; i++) at.put(Town.key(s.x[i], s.y[i], s.z[i]), i); }
        Integer i = at.get(Town.key(x, y, z));
        return i != null && s.here[i] && s.stuff[i].solid();
    }
    private Map<Long, Integer> at;

    private void faces() {
        for (int i = 0; i < n; i++) for (int k = 0; k < 6; k++) { int[] d = House.D[k]; int x = s.x[i] + d[0], y = s.y[i] + d[1], z = s.z[i] + d[2]; node[6 * i + k] = !s.here[i] || solid(x, y, z) ? -2 : air.at(x, y, z); }
    }

    static float at(float[] a, double r) { double k = Math.min(a.length - 1.001, r * 2); int i = (int) k; return (float) (a[i] + (k - i) * (a[i + 1] - a[i])); }

    /** Whether another look at the same building has the same blocks under the same fronts: then its answer is the same too, for it hangs on nothing else. */
    boolean same(Plot o) {
        return house.kind() == o.house.kind() && begins0 == o.begins0 && Arrays.equals(face, o.face) && Arrays.equals(side, o.side) && Arrays.equals(peak, o.peak) && Arrays.equals(lasts, o.lasts) && Arrays.equals(comes, o.comes) && first.equals(o.first);
    }
    private double begins0;
    private Map<Double, List<Integer>> first;

    private void lose(int i) { if (many == lost.length) { lost = Arrays.copyOf(lost, 2 * many); when = Arrays.copyOf(when, 2 * many); } lost[many] = i; when[many++] = (float) (begins + t); }

    /** One step of the pressures and as many of the building as fit in; the lengths follow from the time since the front came, and from nothing else. */
    void step() {
        long z0 = System.nanoTime();
        double h = 4 * (t < .03 ? 5e-5 : t < .3 ? 2.5e-4 : 1e-3);
        while (!due.isEmpty() && due.firstKey() <= t) for (int i : due.pollFirstEntry().getValue()) if (s.here[i]) { if (fast != null) fast.take(i); else s.take(i); lose(i); }
        if (t >= look) {
            List<Integer> fell = fast != null ? fast.fell : slow.fell;
            int was = fell.size();
            if (fast != null) fast.release(); else s.release(fell);
            for (int k = was; k < fell.size(); k++) lose(fell.get(k));
            look += House.LOOK;
            if (many == n) { end(z0); return; }
        }
        if (air != null && !calm) {
            long z1 = System.nanoTime();
            if (many != shaped) { air.anew(this::solid); faces(); shaped = many; }
            nsAir += System.nanoTime() - z1;
        }
        if (!calm) press();
        else if (!eased) { eased = true; if (fast != null) for (float[] o : fast.outer) Arrays.fill(o, 0); else Arrays.fill(slow.outer, 0); }
        if (air != null && !calm) for (int i = 0; i < n; i++) if (s.here[i]) for (int a = 0; a < 3; a++) was[a][i] = moved(a, i);
        if (fast != null) { while (fast.time < t + h) fast.step(); last = fast.last; }
        else { while (slow.time < t + h) slow.step(); last = slow.last; }
        if (air != null && !calm) {
            long z1 = System.nanoTime();
            // the air before a face pays for what its pressure has moved
            for (int i = 0; i < n; i++) if (s.here[i]) for (int k = 0; k < 6; k++) {
                int o = node[6 * i + k];
                if (o == -2) continue;
                double p = gave[6 * i + k];
                if (p == 0) continue;
                int a = k >> 1;
                double by = moved(a, i) - was[a][i];
                air.pays(o, (k & 1) == 0 ? -p * by : p * by);
            }
            if (t < burns) air.burn(burning * Math.min(h, burns - t) / burns);
            air.on(h);
            nsAir += System.nanoTime() - z1;
        }
        t += h;
        if (t > .5 && t - last > .5 || t > 12) { end(z0); return; }
        ns += System.nanoTime() - z0;
    }

    private void end(long z0) { done = true; ns += System.nanoTime() - z0; }

    private void press() {
        if (fast != null) { for (float[] o : fast.outer) Arrays.fill(o, 0); fast.pressed = true; } else Arrays.fill(slow.outer, 0);
        double top = 0;
        if (air == null && one) for (int k = 0; k < face.length; k++) {
            int i = face[k];
            if (t < comes[k] || !s.here[i]) continue;
            double p = peak[k] * Math.exp(-(t - comes[k]) / lasts[k]);
            top = Math.max(top, p);
            put(i, side[k], p);
        } else {
            // several fronts add up by time; then the greater of front and gas
            Arrays.fill(gave, 0);
            for (int k = 0; k < face.length; k++) if (t >= comes[k] && s.here[face[k]]) gave[6 * face[k] + side[k]] += peak[k] * Math.exp(-(t - comes[k]) / lasts[k]);
            for (int o = 0; o < gave.length; o++) {
                int i = o / 6;
                if (!s.here[i]) { gave[o] = 0; continue; }
                double p = gave[o];
                if (air != null) { if (node[o] == -2) { gave[o] = 0; continue; } double g = air.over(node[o]); p = p == 0 ? g : Math.max(g, p); gave[o] = p; }
                if (p == 0) continue;
                top = Math.max(top, Math.abs(p));
                put(i, o % 6, p);
            }
        }
        // under a strong wind, and dying away: from the next round on nothing presses, as in laws-one
        if (t > ends && t > burns && top < House.CALM) { calm = true; air = null; }
    }

    private float moved(int a, int i) { return fast != null ? fast.q[a][fast.cell[i]] : (float) s.q[6 * i + a]; }

    private void put(int i, int k, double p) {
        int a = k >> 1;
        double v = (k & 1) == 0 ? -p : p;
        if (fast != null) fast.outer[a][fast.cell[i]] += (float) v; else slow.outer[3 * i + a] += v;
    }

    private final boolean one;
    private final double[] gave;
    private int shaped;
    private boolean eased;

    void run() { while (!done) step(); }

    double distance(double x, double z) { double a = Math.max(0, Math.max(house.x() - x, x - house.x() - house.wide())), b = Math.max(0, Math.max(house.z() - z, z - house.z() - house.deep())); return Math.hypot(a, b); }
}
