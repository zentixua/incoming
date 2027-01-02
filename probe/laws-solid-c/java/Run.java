package ua.zentix.destruction.law;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** The expectations, one by one, and how long each took. {@code v}: draws what is lost. */
final class Run {
    record Result(Set<Long> taken, Set<Long> lost, double ms, Stand stand) {}

    static int[][] blocks(Town t) {
        List<int[]> l = new ArrayList<>();
        for (int x = -12; x < 90; x++) for (int z = -12; z < 90; z++) for (int y = 0; y < 90; y++) if (t.at(x, y, z).form() != Stuff.Form.VOID) l.add(new int[]{x, y, z});
        return columns(l);
    }

    static int[][] columns(List<int[]> l) {
        int[][] c = new int[3][l.size()];
        for (int i = 0; i < l.size(); i++) for (int k = 0; k < 3; k++) c[k][i] = l.get(i)[k];
        return c;
    }

    static Result of(Cells t, int[][] at, Cases.Event e) {
        long t0 = System.nanoTime();
        Stand s = new Stand(t, at[0], at[1], at[2]);
        Set<Long> taken = new HashSet<>();
        long blast = 0;
        switch (e) {
            case Cases.Take k -> {
                for (int[] b : k.boxes()) for (int x = b[0]; x <= b[3]; x++) for (int y = b[1]; y <= b[4]; y++) for (int z = b[2]; z <= b[5]; z++) if (s.lose(x, y, z)) taken.add(Town.key(x, y, z));
                s.settle();
            }
            case Cases.Charge k -> {
                long b0 = System.nanoTime();
                Blast b = new Blast(s, t, k.kg(), k.x(), k.y(), k.z());
                blast = System.nanoTime() - b0;
                s.blow(b.broken, b.px, b.pz);
            }
            case Cases.Wind k -> s.wind(k.pa(), k.way());
            case Cases.Shake k -> s.shake(k.g(), k.way());
            case Cases.Push k -> push(s, t, k);
        }
        double ms = (System.nanoTime() - t0 - blast) / 1e6;
        Set<Long> lost = new HashSet<>();
        for (int i = 0; i < s.n; i++) if (!s.here[i]) lost.add(Town.key(s.x[i], s.y[i], s.z[i]));
        return new Result(taken, lost, ms, s);
    }

    private static void push(Stand s, Cells t, Cases.Push k) {
        Stand.Push p = new Stand.Push(s.n, k.way() < 2, true);
        int[] b = k.box();
        boolean[] broken = new boolean[s.n];
        for (int i = 0; i < s.n; i++) {
            if (s.x[i] < b[0] || s.y[i] < b[1] || s.z[i] < b[2] || s.x[i] > b[3] || s.y[i] > b[4] || s.z[i] > b[5]) continue;
            double im = k.pa() * k.seconds() / 2;
            broken[i] = Break.breaks(Break.press(t, s.x[i], s.y[i], s.z[i], k.pa(), im, k.way()));
            double passes = (broken[i] ? Blast.bore(t, s.x[i], s.y[i], s.z[i], k.pa(), im, k.way()) : 1) * ((k.way() & 1) == 0 ? 1 : -1);
            p.force[i] = Math.round(k.pa() * passes);
            p.blow[i] = Math.round(im * passes);
        }
        s.blow(broken, p);
    }

    public static void main(String[] a) {
        int held = 0, wants = 0;
        // the machine is warm before it is timed
        for (int k = 0; k < 3; k++) for (Cases.Case c : Cases.LIST) of(c.town(), blocks(c.town()), c.event());
        for (Cases.Case c : Cases.LIST) {
            int[][] at = blocks(c.town());
            Result r = of(c.town(), at, c.event());
            StringBuilder s = new StringBuilder();
            boolean ok = true;
            for (Cases.Want w : c.wants()) {
                int of = 0, gone = 0;
                int[] b = w.box();
                for (int i = 0; i < at[0].length; i++) {
                    long k = Town.key(at[0][i], at[1][i], at[2][i]);
                    if (r.taken.contains(k) || at[0][i] < b[0] || at[1][i] < b[1] || at[2][i] < b[2] || at[0][i] > b[3] || at[1][i] > b[4] || at[2][i] > b[5]) continue;
                    of++;
                    if (r.lost.contains(k)) gone++;
                }
                double share = (double) gone / of;
                boolean is = share >= w.lo() - 1e-9 && share <= w.hi() + 1e-9;
                ok &= is;
                wants++;
                if (is) held++;
                s.append(String.format(Locale.ROOT, "  %s %.1f %% (%.1f to %.0f)%s", w.of(), 100 * share, 100 * w.lo(), 100 * w.hi(), is ? "" : " NO"));
            }
            System.out.printf(Locale.ROOT, "%2d %s %s: %d blocks, lost %d;%s; %.1f ms%n", c.id(), ok ? "ok" : "NO", c.name(), at[0].length, r.lost.size(), s, r.ms);
            if (a.length > 0 && (a[0].equals("v") && (a.length == 1 && !ok || a.length > 1 && Integer.parseInt(a[1]) == c.id()))) draw(c.town(), at, r);
        }
        System.out.printf("held %d of %d%n", held, wants);
    }

    /** Slices along z: # stands, x gone. */
    static void draw(Cells t, int[][] at, Result r) {
        int[] lo = {999, 999, 999}, hi = {-999, -999, -999};
        for (int k = 0; k < 3; k++) for (int v : at[k]) { lo[k] = Math.min(lo[k], v); hi[k] = Math.max(hi[k], v); }
        for (int y = hi[1]; y >= lo[1]; y--) {
            StringBuilder s = new StringBuilder();
            for (int z : new int[]{lo[2], (lo[2] + hi[2]) / 2, hi[2]}) {
                for (int x = lo[0]; x <= hi[0]; x++) s.append(t.at(x, y, z).form() == Stuff.Form.VOID ? '.' : r.lost.contains(Town.key(x, y, z)) ? 'x' : '#');
                s.append("   ");
            }
            System.out.println(s);
        }
    }
}
