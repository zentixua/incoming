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

    Plot(Ward w, Ward.House h, Solid proven, Sweep f, Sweep.Wave wave, float[] arrives, double ox, double oy, double oz, boolean quick) {
        house = h;
        Quick q = Rest.of(h);
        s = q.s;
        n = s.n;
        slow = quick ? null : q;
        fast = quick ? new Light(q, LONG == 0 ? Rest.step(h, q) : LONG < 0 ? -LONG * Rest.step(h, q) : LONG * q.dt) : null;
        int[] fc = new int[6 * n], sd = new int[6 * n];
        double[] pk = new double[6 * n], ls = new double[6 * n], cm = new double[6 * n];
        int m = 0;
        Map<Long, Integer> who = new HashMap<>();
        for (int i = 0; i < n; i++) who.put(Town.key(s.x[i], s.y[i], s.z[i]), i);
        Map<Integer, Double> gone = new TreeMap<>();
        Sweep.Box b = f.box(h.x(), h.z(), h.x() + h.wide() - 1, h.z() + h.deep() - 1, (x, y, z, r) -> {
            Integer i = who.get(Town.key(x - h.x(), y, z - h.z()));
            // panes and what has no joint to speak of go by the front's own rule, all else by its joints
            if (i != null && (s.stuff[i] == Stuffs.GLASS || !s.stuff[i].solid())) gone.merge(i, (double) at(arrives, r), Math::min);
        });
        for (int i = 0; i < n; i++) for (int k = 0; k < 6; k++) {
            int[] d = House.D[k];
            int x = s.x[i] + d[0], y = s.y[i] + d[1], z = s.z[i] + d[2];
            if (y < 0 || h.town().at(x, y, z).solid()) continue;
            double dx = x + h.x() - ox, dy = y - oy, dz = z + h.z() - oz, r = Math.max(.5, Math.sqrt(dx * dx + dy * dy + dz * dz));
            double p = wave.peak(r) * b.share(x + h.x(), y, z + h.z(), false), im = wave.impulse(r) * b.share(x + h.x(), y, z + h.z(), true);
            if (p < 100) continue;
            double cos = Math.max(0, -(dx * d[0] + dy * d[1] + dz * d[2]) / r);
            fc[m] = i;
            sd[m] = k;
            pk[m] = Math.rint(Break.onFace(p, cos));
            ls[m] = Math.rint(im / p * 1e6) / 1e6;
            cm[m] = Math.rint(at(arrives, r) * 1e6) / 1e6;
            begins = Math.min(begins, cm[m++]);
        }
        face = Arrays.copyOf(fc, m); side = Arrays.copyOf(sd, m); peak = Arrays.copyOf(pk, m); lasts = Arrays.copyOf(ls, m); comes = Arrays.copyOf(cm, m);
        for (int k = 0; k < m; k++) { comes[k] = Math.max(0, comes[k] - begins); ends = Math.max(ends, comes[k]); }
        gone.forEach((i, at) -> due.computeIfAbsent(Math.max(0, at - begins), k -> new ArrayList<>()).add(i));
        until = null;
        order = null;
        if (m == 0) done = true;
        if (slow != null) slow.outer = new double[3 * n];
    }

    static float at(float[] a, double r) { double k = Math.min(a.length - 1.001, r * 2); int i = (int) k; return (float) (a[i] + (k - i) * (a[i + 1] - a[i])); }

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
        if (!calm) press();
        if (fast != null) { while (fast.time < t + h) fast.step(); last = fast.last; }
        else { while (slow.time < t + h) slow.step(); last = slow.last; }
        t += h;
        if (t > .5 && t - last > .5 || t > 12) { end(z0); return; }
        ns += System.nanoTime() - z0;
    }

    private void end(long z0) { done = true; ns += System.nanoTime() - z0; }

    private void press() {
        if (fast != null) { for (float[] o : fast.outer) Arrays.fill(o, 0); fast.pressed = true; } else Arrays.fill(slow.outer, 0);
        double top = 0;
        for (int k = 0; k < face.length; k++) {
            int i = face[k];
            if (t < comes[k] || !s.here[i]) continue;
            double p = peak[k] * Math.exp(-(t - comes[k]) / lasts[k]);
            top = Math.max(top, p);
            int a = side[k] >> 1;
            double v = (side[k] & 1) == 0 ? -p : p;
            if (fast != null) fast.outer[a][fast.cell[i]] += (float) v; else slow.outer[3 * i + a] += v;
        }
        // what was pressed last stays as it is, as in laws-one: under a strong wind, and dying away
        if (t > ends && top < House.CALM) calm = true;
    }

    void run() { while (!done) step(); }

    double distance(double x, double z) { double a = Math.max(0, Math.max(house.x() - x, x - house.x() - house.wide())), b = Math.max(0, Math.max(house.z() - z, z - house.z() - house.deep())); return Math.hypot(a, b); }
}
