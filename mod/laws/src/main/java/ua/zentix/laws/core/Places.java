package ua.zentix.laws.core;

import java.util.*;

/**
 * The blocks of one building, by {@link Hangs#ORDER}, and what follows from where they are alone: which place each has in the list, which touch, what of them hangs together. Never changes, so it is worked out once and goes on with the building
 * from step to step, whatever of it goes: a tower has sixteen thousand, and a fire asks about it twice a second. As a list and as a set of numbers it is what it holds.
 */
public final class Places extends AbstractList<Long> implements RandomAccess {
    /** The eighteen ways to what touches: the six by a face first, then those along an edge. */
    private static final int[][] BESIDE = ways();
    private final long[] at;
    private volatile int[] slots, beside;
    private volatile List<int[]> parts;
    private int hash;

    /** @param at each once, in {@link Hangs#ORDER}; not to be changed any more */
    public Places(long[] at) { this.at = at; }
    public static Places of(Collection<Long> c) { return c instanceof Places p ? p : new Places(c.stream().distinct().sorted(Hangs.ORDER).mapToLong(a -> a).toArray()); }

    private static int[][] ways() {
        List<int[]> l = new ArrayList<>();
        for (int r = 1; r <= 2; r++) for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) if (dx * dx + dy * dy + dz * dz == r) l.add(new int[]{dx, dy, dz});
        return l.toArray(int[][]::new);
    }

    /** The {@code o}th of them, as {@link #beside} has them. */
    public static int[] way(int o) { return BESIDE[o].clone(); }

    /** Not to be changed. */
    public long[] at() { return at; }
    @Override public int size() { return at.length; }
    @Override public Long get(int i) { return at[i]; }

    /** Which of them it is, or -1. */
    public int of(long a) {
        int[] s = slots;
        if (s == null) slots = s = slots();
        int m = s.length - 1;
        for (int i = slot(a) & m; s[i] != 0; i = i + 1 & m) if (at[s[i] - 1] == a) return s[i] - 1;
        return -1;
    }
    private static int slot(long a) { long h = a * 0x9E3779B97F4A7C15L; return (int) (h ^ h >>> 32); }
    /** Each a place plus one, so that 0 is a free one. */
    private int[] slots() {
        int[] s = new int[Integer.highestOneBit(Math.max(2, 2 * at.length)) * 2];
        int m = s.length - 1;
        for (int k = 0; k < at.length; k++) { int i = slot(at[k]) & m; while (s[i] != 0) i = i + 1 & m; s[i] = k + 1; }
        return s;
    }
    public boolean has(long a) { return of(a) >= 0; }
    @Override public boolean contains(Object o) { return o instanceof Long a && has(a); }
    @Override public int indexOf(Object o) { return o instanceof Long a ? of(a) : -1; }

    /** Of each of them the eighteen that touch it by a face or an edge, one after the other, -1 where none of them is. Not to be changed. */
    public int[] beside() {
        int[] b = beside;
        if (b != null) return b;
        b = new int[18 * at.length];
        for (int i = 0; i < at.length; i++) { int x = At.x(at[i]), y = At.y(at[i]), z = At.z(at[i]); for (int o = 0; o < 18; o++) { int[] d = BESIDE[o]; b[18 * i + o] = of(At.of(x + d[0], y + d[1], z + d[2])); } }
        return beside = b;
    }

    /** What of them hangs together with all of them there, each part in the order of the whole. */
    public List<int[]> parts() {
        List<int[]> l = parts;
        if (l != null) return l;
        int n = at.length, many = 0;
        int[] by = beside(), of = new int[n], q = new int[n];
        for (int s = 0; s < n; s++) {
            if (of[s] != 0) continue;
            int t = 1;
            of[q[0] = s] = ++many;
            for (int k = 0; k < t; k++) for (int o = 18 * q[k], end = o + 18; o < end; o++) if (by[o] >= 0 && of[by[o]] == 0) of[q[t++] = by[o]] = many;
        }
        int[] size = new int[many];
        for (int i = 0; i < n; i++) size[of[i] - 1]++;
        int[][] p = new int[many][];
        for (int k = 0; k < many; k++) { p[k] = new int[size[k]]; size[k] = 0; }
        for (int i = 0; i < n; i++) p[of[i] - 1][size[of[i] - 1]++] = i;
        return parts = List.of(p);
    }

    @Override public boolean equals(Object o) { return o == this || (o instanceof Places p ? Arrays.equals(at, p.at) : super.equals(o)); }
    /** As of any list. */
    @Override public int hashCode() { int h = hash; if (h == 0) { h = Arrays.hashCode(at); hash = h; } return h; }
}
