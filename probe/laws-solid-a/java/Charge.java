package ua.zentix.destruction.law;

import air.Room;
import front.OneFront;
import ua.zentix.base.api.Shock;
import java.util.*;

/**
 * One charge in one building: front and air of laws-one as they are (its House.java), this solid in place of theirs. The front is an advance of the gas (laws-lead, seam/Near): while it
 * presses, a face has the greater of the two, and what that was over the gas is taken back by the suction that follows. Given as a push summed up over the solid's step, so a pulse shorter than the step gives the whole of its N s. Panes go by the front's own rule, all else by the joints.
 */
final class Charge {
    static final double HEAT = 4.6e6, AFTER = 10.4e6, CALM = 300;
    static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    final Bear d;
    final Room air;
    final int n;
    final Map<Long, Integer> who = new HashMap<>();
    final TreeMap<Double, List<Integer>> due = new TreeMap<>();
    final int[] node;
    final double[] peak, lasts, comes, push, owed;
    final double kg, burns;
    final OneFront.Wave wave;
    double end, lastFront;
    long nsSolid, nsAll;

    Charge(Town t, List<int[]> at, int[] c, double kg, double step) { this(t, at, c, kg, step, null); }
    /** {@code take}: a box mined away just before. */
    Charge(Town was, List<int[]> at, int[] c, double kg, double step, int[] take) {
        this.kg = kg;
        d = new Bear(was, at, step);
        n = d.n;
        Town t = was;
        if (take != null) {
            t = new Town();
            t.ground = was.ground;
            for (int i = 0; i < n; i++) if (Door.in(d, i, take)) { d.take(i); d.fell.add(i); } else t.set(d.x[i], d.y[i], d.z[i], d.stuff[i]);
        }
        Town now = t;
        int[] lo = {999, 0, 999}, hi = {-999, 0, -999};
        int[] tops = new int[1 << 16];
        Arrays.fill(tops, -1);
        for (int i = 0; i < n; i++) {
            who.put(Town.key(d.x[i], d.y[i], d.z[i]), i);
            lo[0] = Math.min(lo[0], d.x[i]); lo[2] = Math.min(lo[2], d.z[i]); hi[0] = Math.max(hi[0], d.x[i]); hi[1] = Math.max(hi[1], d.y[i]); hi[2] = Math.max(hi[2], d.z[i]);
            int k = d.x[i] + 128 << 8 | d.z[i] + 128;
            tops[k] = Math.max(tops[k], d.y[i]);
        }
        air = new Room(this::solid, c, Math.min(lo[0], c[0]) - 3, -1, Math.min(lo[2], c[2]) - 3, Math.max(hi[0], c[0]) + 4, Math.max(hi[1], c[1]) + 4, Math.max(hi[2], c[2]) + 4);
        wave = OneFront.Wave.tnt(kg);
        OneFront.Land land = new OneFront.Land() {
            public Stuff at(int x, int y, int z) { Stuff s = now.at(x + c[0], y + c[1], z + c[2]); return s.form() == Stuff.Form.PANE && s.thickness() < .02 || !s.solid() ? s : Stuffs.FIRM; }
            public int top(int x, int z) { x += c[0]; z += c[2]; return -c[1] + (Math.abs(x) < 128 && Math.abs(z) < 128 ? tops[x + 128 << 8 | z + 128] : -1); }
            public int low() { return -4 - c[1]; }
            public int high() { return hi[1] + 1 - c[1]; }
        };
        OneFront front = new OneFront(land, 0, 0, 0, wave, 60);
        Map<Integer, Double> gone = new TreeMap<>();
        front.field((x, y, z, r) -> { Integer i = who.get(Town.key(x + c[0], y + c[1], z + c[2])); if (i != null) gone.merge(i, arrives(r), Math::min); });
        gone.forEach((i, s) -> due.computeIfAbsent(s, k -> new ArrayList<>()).add(i));
        node = new int[6 * n]; peak = new double[6 * n]; lasts = new double[6 * n]; comes = new double[6 * n]; push = new double[6 * n]; owed = new double[6 * n];
        for (int i = 0; i < n; i++) for (int k = 0; k < 6; k++) {
            int x = d.x[i] + D[k][0], y = d.y[i] + D[k][1], z = d.z[i] + D[k][2];
            if (t.at(x, y, z).solid() || y < 0) continue;
            double dx = x - c[0], dy = y - c[1], dz = z - c[2], r = Math.max(.5, Math.sqrt(dx * dx + dy * dy + dz * dz)), p = wave.peak(r) * front.share(x - c[0], y - c[1], z - c[2], false), im = wave.impulse(r) * front.share(x - c[0], y - c[1], z - c[2], true);
            if (p < 100 || im < p * 1e-6) continue;
            double cos = Math.max(0, -(dx * D[k][0] + dy * D[k][1] + dz * D[k][2]) / r);
            peak[6 * i + k] = Math.rint(Break.onFace(p, cos));
            lasts[6 * i + k] = Math.rint(im / p * 1e6) / 1e6;
            comes[6 * i + k] = Math.rint(arrives(r) * 1e6) / 1e6;
            lastFront = Math.max(lastFront, comes[6 * i + k]);
        }
        air.give(c[0] + .5, c[1] + .5, c[2] + .5, .6, kg * HEAT, kg);
        int wide = 1;
        for (int k = 0; k < 6; k += 2) { int l = 1; for (int q = k; q < k + 2; q++) for (int m = 1; m < 24 && !t.at(c[0] + m * D[q][0], c[1] + m * D[q][1], c[2] + m * D[q][2]).solid() && c[1] + m * D[q][1] >= 0; m++) l++; wide = Math.max(wide, l); }
        burns = 4.5 * wide / 450;
        faces();
    }

    private boolean solid(int x, int y, int z) { if (y < 0) return true; Integer i = who.get(Town.key(x, y, z)); return i != null && d.here[i] && d.stuff[i].solid(); }
    private double arrives(double r) { double s = 0; for (double x = .05; x < r; x += .1) s += .1 / Shock.front(wave.peak(x)); return s; }
    private void faces() { for (int i = 0; i < n; i++) for (int k = 0; k < 6; k++) { int x = d.x[i] + D[k][0], y = d.y[i] + D[k][1], z = d.z[i] + D[k][2]; node[6 * i + k] = !d.here[i] || solid(x, y, z) ? -2 : air.at(x, y, z); } }

    /** {@code fine}: steps of the air; the solid has its own. */
    Charge run(double most, double fine) {
        double t = 0, since = 0;
        boolean calm = false;
        long begun = System.nanoTime();
        double[] was = new double[6 * n];
        int known = 0;
        while (!calm && t < 1.5) {
            double h = fine * (t < .03 ? 2e-4 : t < .3 ? 1e-3 : 4e-3);
            boolean change = false;
            while (!due.isEmpty() && due.firstKey() <= t) for (int i : due.pollFirstEntry().getValue()) if (d.here[i]) { d.take(i); d.fell.add(i); }
            if (d.fell.size() > known) { known = d.fell.size(); change = true; }
            if (change) { air.anew(this::solid); faces(); }
            double top = 0;
            for (int i = 0; i < n; i++) if (d.here[i]) for (int k = 0; k < 6; k++) {
                int o = 6 * i + k;
                if (node[o] == -2) continue;
                double g = air.over(node[o]), p = g;
                if (peak[o] > 0 && t + h > comes[o] && t < comes[o] + 12 * lasts[o]) {
                    // p = P (1 - x) exp(-x): its pressing part has the push P l / e, its sucking part as much
                    double l = Math.E * lasts[o], from = Math.max(0, t - comes[o]) / l, to = (t + h - comes[o]) / l, till = Math.min(to, 1);
                    if (from < 1) { double on = (till - from) * l, mean = peak[o] * l * (till * Math.exp(-till) - from * Math.exp(-from)) / on, more = Math.max(0, mean - g) * on; owed[o] += more; p += more / h; }
                    if (to > 1) { double since1 = Math.max(1, from); p -= owed[o] * Math.E * (since1 * Math.exp(-since1) - to * Math.exp(-to)) / h; }
                    p = Math.max(p, -.9 * 101325);
                }
                push[o] += p * h;
                top = Math.max(top, Math.abs(p));
            }
            t += h; since += h;
            if (t > lastFront && t > burns && top < CALM) calm = true;
            int steps = (int) Math.floor((t - d.time) / d.dt + 1e-9);
            if (steps > 0) {
                long z = System.nanoTime();
                for (int i = 0; i < n; i++) for (int a = 0; a < 3; a++) { double s = 0; if (d.here[i]) s = (push[6 * i + 2 * a + 1] - push[6 * i + 2 * a]) / (steps * d.dt); d.outer[3 * i + a] = s; }
                System.arraycopy(d.q, 0, was, 0, 6 * n);
                for (int k = 0; k < steps; k++) d.turn();
                nsSolid += System.nanoTime() - z;
                for (int i = 0; i < n; i++) for (int k = 0; k < 6; k++) {
                    int o = 6 * i + k;
                    if (push[o] != 0 && node[o] != -2) { int a = k >> 1; air.pays(node[o], push[o] / (steps * d.dt) * (k % 2 == 0 ? -1 : 1) * (d.q[6 * i + a] - was[6 * i + a])); }
                    push[o] = 0;
                }
            }
            if (burns > 0 && t <= burns + h) air.burn(kg * AFTER * Math.min(h, Math.max(0, burns - t + h)) / burns);
            air.on(h);
        }
        Arrays.fill(d.outer, 0);
        long z = System.nanoTime();
        d.run(.4, most);
        nsSolid += System.nanoTime() - z;
        end = d.time;
        nsAll = System.nanoTime() - begun;
        return this;
    }
}
