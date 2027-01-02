package ua.zentix.laws.keys;

import java.util.Arrays;

/** A row of them that grows. */
public final class Longs {
    private long[] all;
    private int n;

    public Longs() {
        this(10);
    }

    public Longs(int likely) {
        all = new long[Math.max(4, likely)];
    }

    public void add(long v) {
        if (n == all.length) all = Arrays.copyOf(all, n + (n >> 1) + 1);
        all[n++] = v;
    }

    public long get(int i) {
        return all[i];
    }

    public int size() {
        return n;
    }

    public void clear() {
        n = 0;
    }

    public long[] toArray() {
        return Arrays.copyOf(all, n);
    }
}
