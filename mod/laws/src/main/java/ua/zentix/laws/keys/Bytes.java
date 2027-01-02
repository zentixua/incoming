package ua.zentix.laws.keys;

import java.util.Arrays;

/** A row of them that grows. */
public final class Bytes {
    private byte[] all;
    private int n;

    public Bytes() {
        this(10);
    }

    public Bytes(int likely) {
        all = new byte[Math.max(4, likely)];
    }

    public void add(byte v) {
        if (n == all.length) all = Arrays.copyOf(all, n + (n >> 1) + 1);
        all[n++] = v;
    }

    public byte get(int i) {
        return all[i];
    }

    public int size() {
        return n;
    }

    public void clear() {
        n = 0;
    }

    public byte[] toArray() {
        return Arrays.copyOf(all, n);
    }
}
