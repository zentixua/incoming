package ua.zentix.laws.core;

import ua.zentix.destruction.law.Stuff;

import java.util.*;
import java.util.function.LongFunction;

/** What hangs together: all that is built and touches by a face or an edge, a fence and a chain as well as a wall. Land is not part of it, it is what it stands on; nor is what grows on it, or a house would be one with its lawn and the wood behind. */
public final class Hangs {
    private Hangs() {}
    /** By height, then x, then z, whoever listed them. */
    public static final Comparator<Long> ORDER = Comparator.<Long>comparingInt(At::y).thenComparingInt(At::x).thenComparingInt(At::z);

    public static boolean built(Stuff s) { return s.form() != Stuff.Form.VOID && s.form() != Stuff.Form.FIRM && !s.natural() && !grows(s); }
    /** Leaves, grass, flowers: they tie nothing together. */
    private static boolean grows(Stuff s) { return s.form() == Stuff.Form.CROWN || s.name().equals("plant"); }
    /** What makes a building of all that hangs together with it: a tree is none, nor is a torch on a rock or a fence by itself. */
    public static boolean house(Stuff s) { return s.solid() && built(s) && !s.name().equals("log"); }

    /** @param land asked once for each place that is in it or beside it */
    public static List<Long> together(LongFunction<Stuff> land, Collection<Long> from) {
        Found f = new Found();
        for (long a : from) f.look(a, land);
        for (int k = 0; k < f.n; k++) {
            int x = At.x(f.in[k]), y = At.y(f.in[k]), z = At.z(f.in[k]);
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) if (dx * dx + dy * dy + dz * dz <= 2) f.look(At.of(x + dx, y + dy, z + dz), land);
        }
        // the numbers of ORDER in one: 12 bits of height, 26 of x, 26 of z, each from its least up
        long[] l = new long[f.n];
        for (int k = 0; k < l.length; k++) { long a = f.in[k]; l[k] = ((long) At.y(a) << 52 | (At.x(a) + 0x2000000L) << 26 | At.z(a) + 0x2000000L); }
        Arrays.sort(l);
        List<Long> all = new ArrayList<>(l.length);
        for (long v : l) all.add(At.of((int) (v >> 26 & 0x3FFFFFF) - 0x2000000, (int) (v >> 52), (int) (v & 0x3FFFFFF) - 0x2000000));
        return all;
    }

    /** Places looked at, and of them those that are built, in the order they were found. */
    private static final class Found {
        private long[] seen = new long[1024], in = new long[256];
        private boolean[] full = new boolean[1024];
        private int looked, n;
        void look(long a, LongFunction<Stuff> land) {
            int i = slot(a);
            if (full[i]) return;
            boolean built = built(land.apply(a));
            full[i] = true;
            seen[i] = a;
            if (2 * ++looked > seen.length) grow();
            if (!built) return;
            if (n == in.length) in = Arrays.copyOf(in, 2 * n);
            in[n++] = a;
        }
        private int slot(long a) {
            long h = a * 0x9E3779B97F4A7C15L;
            int m = seen.length - 1, i = (int) (h ^ h >>> 32) & m;
            while (full[i] && seen[i] != a) i = i + 1 & m;
            return i;
        }
        private void grow() {
            long[] was = seen;
            boolean[] had = full;
            seen = new long[2 * was.length];
            full = new boolean[seen.length];
            for (int k = 0; k < was.length; k++) if (had[k]) { int i = slot(was[k]); full[i] = true; seen[i] = was[k]; }
        }
    }
}
