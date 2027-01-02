package ua.zentix.laws.keys;

import java.util.Arrays;

/**
 * Where a place stands among those that are kept: open addressing over numbers that lie close together in the order they came. So what is gone through is gone through in that order, the same on every machine, and a place of the world
 * ({@code long}) needs no object. What is kept for each lies in arrays beside {@link #keys}, which who extends this grows and moves along.
 */
abstract class Table {
    long[] keys;
    /** Numbers in use, those taken out among them; and how many of these. */
    int n, dead;
    private boolean[] gone = {};
    /** By hash: the number and one. */
    private int[] at;

    Table(int likely) {
        int size = 16;
        while (size * 3 < likely * 4) size *= 2;
        at = new int[size];
        keys = new long[size / 4 * 3 + 1];
    }

    private static int mix(long k) {
        long h = k * 0x9E3779B97F4A7C15L;
        return (int) (h ^ h >>> 32);
    }

    /** What is kept for the numbers has room for so many. */
    abstract void room(int many);

    /** What was kept for the one number is the other's now. */
    abstract void move(int from, int to);

    public final int size() {
        return n - dead;
    }

    public final boolean isEmpty() {
        return n == dead;
    }

    public final boolean containsKey(long k) {
        return find(k) >= 0;
    }

    /** Its number; below 0: it is not there. */
    final int find(long k) {
        int mask = at.length - 1;
        for (int h = mix(k) & mask; ; h = h + 1 & mask) {
            int i = at[h] - 1;
            if (i < 0) return -1;
            if (keys[i] == k) return i;
        }
    }

    /** Its number, a new one if it was not there: then below 0, and {@code ~} of that is the number. */
    final int add(long k) {
        int mask = at.length - 1, h = mix(k) & mask;
        for (; ; h = h + 1 & mask) {
            int i = at[h] - 1;
            if (i < 0) break;
            if (keys[i] == k) return i;
        }
        if (n == keys.length) {
            order();
            return add(k);
        }
        keys[n] = k;
        at[h] = ++n;
        return ~(n - 1);
    }

    /** Those taken out leave their numbers, or there is more room. */
    private void order() {
        int m = 0;
        if (dead > 0) {
            for (int i = 0; i < n; i++) {
                if (gone[i]) continue;
                if (m != i) {
                    keys[m] = keys[i];
                    move(i, m);
                }
                m++;
            }
            n = m;
            dead = 0;
            Arrays.fill(gone, false);
        }
        int size = at.length;
        if (n * 2 > size) size *= 2;
        at = new int[size];
        keys = Arrays.copyOf(keys, size / 4 * 3 + 1);
        room(keys.length);
        for (int i = 0; i < n; i++) {
            int h = mix(keys[i]) & size - 1;
            while (at[h] != 0) h = h + 1 & size - 1;
            at[h] = i + 1;
        }
    }

    final void drop(long k) {
        int mask = at.length - 1, h = mix(k) & mask;
        while (keys[at[h] - 1] != k) h = h + 1 & mask;
        int i = at[h] - 1;
        // those behind it in the same run close up
        for (int free = h; ; ) {
            h = h + 1 & mask;
            if (at[h] == 0) {
                at[free] = 0;
                break;
            }
            int own = mix(keys[at[h] - 1]) & mask;
            if ((h - own & mask) >= (h - free & mask)) {
                at[free] = at[h];
                free = h;
            }
        }
        if (gone.length < keys.length) gone = Arrays.copyOf(gone, keys.length);
        gone[i] = true;
        dead++;
        if (dead == n) {
            Arrays.fill(gone, 0, n, false);
            n = dead = 0;
        }
    }

    final boolean is(int i) {
        return dead == 0 || !gone[i];
    }

    public void clear() {
        if (n == 0) return;
        // one that was large once does not cost its size for ever
        if (at.length > 64 && n * 8 < at.length) {
            at = new int[at.length / 2];
            keys = new long[at.length / 4 * 3 + 1];
            gone = new boolean[0];
            room(keys.length);
        } else {
            Arrays.fill(at, 0);
            if (dead > 0) Arrays.fill(gone, 0, n, false);
        }
        n = dead = 0;
    }

    /** All that are kept, in the order they came. */
    public final long[] toArray() {
        long[] all = new long[size()];
        for (int i = 0, m = 0; i < n; i++) if (is(i)) all[m++] = keys[i];
        return all;
    }
}
