package ua.zentix.laws.keys;

import java.util.Arrays;

/** A row of them that grows. */
public final class Ints {
    private int[] all;
    private int n;

    public Ints() {
        this(10);
    }

    public Ints(int likely) {
        all = new int[Math.max(4, likely)];
    }

    public void add(int v) {
        if (n == all.length) all = Arrays.copyOf(all, n + (n >> 1) + 1);
        all[n++] = v;
    }

    public int get(int i) {
        return all[i];
    }

    public int size() {
        return n;
    }

    public void clear() {
        n = 0;
    }

    public int[] toArray() {
        return Arrays.copyOf(all, n);
    }
}
