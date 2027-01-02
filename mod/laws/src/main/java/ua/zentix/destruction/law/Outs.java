package ua.zentix.destruction.law;

import ua.zentix.base.api.Inside;
import ua.zentix.laws.seam.Struck;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * What leaves a building by its openings while {@link Blown} works it: looked at, never touched, so no answer hangs on it. An opening is a face between the air that was inside as the building was found and any other, whether it was
 * open then or a wall has gone since. Told by ticks.
 */
final class Outs {
    /** s between two looks: a pulse in a room takes some hundredths to leave, a step of the law a few thousandths at most. */
    static final double LOOKS = .005;
    private static final double TICK = .05;
    /** kg of soot a kg of TNT leaves in its gas: what of its free carbon, .185 of it, outlives the burning (EPA/600/R-98/103). */
    private static final double SOOT = .185 * .03;

    private final Blown w;
    private final int[] at, x, y, z, face, rooms;
    /** By opening, of this tick: kg, J, kg of soot. */
    private final double[][] sum;
    private final List<Struck.Out> told = new ArrayList<>();
    private final double when;
    private int ticks;
    /** kg of soot that is still inside; none of a charge that went off out of doors. The gas is taken as mixed there (est.): the law carries it along only while it burns. */
    private double soot;

    Outs(Cells found, int[] bx, int[] by, int[] bz, Blown w, Struck.Burst u) {
        this.w = w;
        when = u.when();
        Air air = w.air();
        int n = 0;
        int[] a = new int[16], x = a.clone(), y = a.clone(), z = a.clone(), f = a.clone(), in = new int[16];
        int m = 0;
        if (air != null && bx.length > 0) {
            int[] lo = {min(bx), 0, min(bz)}, hi = {max(bx), max(by), max(bz)};
            Inside inside = new Inside((p, q, r) -> { Stuff s = found.at(p, q, r); return q < 0 || s.solid() && s.cover() >= .5; }, lo[0] - 1, lo[1], lo[2] - 1, hi[0] + 1, hi[1] + 1, hi[2] + 1);
            for (int k = -1; k < 6; k++) if (inside.at(u.x() + (k == 0 ? 1 : k == 1 ? -1 : 0), u.y() + (k == 2 ? 1 : k == 3 ? -1 : 0), u.z() + (k == 4 ? 1 : k == 5 ? -1 : 0))) soot = u.kg() * SOOT;
            for (int q = lo[1]; q <= hi[1]; q++) for (int p = lo[0]; p <= hi[0]; p++) for (int r = lo[2]; r <= hi[2]; r++) {
                int i = inside.at(p, q, r) ? air.at(p, q, r) : -1;
                if (i < 0) continue;
                if (m == in.length) in = Arrays.copyOf(in, 2 * m);
                in[m++] = i;
                for (int k = 0; k < 6; k++) if (inside.opens(p, q, r, k)) {
                    if (n == a.length) { a = Arrays.copyOf(a, 2 * n); x = Arrays.copyOf(x, 2 * n); y = Arrays.copyOf(y, 2 * n); z = Arrays.copyOf(z, 2 * n); f = Arrays.copyOf(f, 2 * n); }
                    a[n] = i; x[n] = p; y[n] = q; z[n] = r; f[n++] = k;
                }
            }
        }
        at = Arrays.copyOf(a, n); this.x = x; this.y = y; this.z = z; face = f;
        rooms = Arrays.copyOf(in, m);
        sum = new double[n][3];
    }

    private static int min(int[] v) { return Arrays.stream(v).min().orElseThrow(); }
    private static int max(int[] v) { return Arrays.stream(v).max().orElseThrow(); }

    /** The law has come to that moment, {@link #LOOKS} after the last look. */
    void look(double now) {
        if (at.length == 0) return;
        Air air = w.air();
        double room = 0, left = 0;
        for (int i : rooms) room += air.kg(i);
        for (int o = 0; o < at.length; o++) {
            double[] t = air.through(at[o], face[o]);
            double kg = t[0] * LOOKS, s = kg > 0 ? soot * Math.min(1, kg / Math.max(room, 1e-9)) : 0;
            sum[o][0] += kg;
            sum[o][1] += t[1] * LOOKS;
            sum[o][2] += s;
            left += s;
        }
        soot = Math.max(0, soot - left);
        if (Math.round(now / LOOKS) % Math.round(TICK / LOOKS) == 0) tick();
    }

    private void tick() {
        for (int o = 0; o < at.length; o++) {
            double[] s = sum[o];
            // a gram is nothing anybody sees or hears
            if (Math.abs(s[0]) > .001) told.add(new Struck.Out(x[o], y[o], z[o], face[o], when + ticks * TICK, when + (ticks + 1) * TICK, s[1], s[0], s[2]));
            Arrays.fill(s, 0);
        }
        ticks++;
    }

    void all(List<Struck.Out> to) {
        tick();
        to.addAll(told);
    }
}
