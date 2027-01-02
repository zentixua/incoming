package ua.zentix.fire.law;

import java.util.Arrays;

/** A quick no to the question whether a place is among some: a bit for the hash of each. A yes has to be looked up. */
public final class Marks {
    private final long[] bits;

    /** @param size bits, a power of two, some ten for each place that is expected */
    public Marks(int size) {
        bits = new long[size >> 6];
    }

    private static long mix(long k) {
        long h = k * 0x9E3779B97F4A7C15L;
        h ^= h >>> 32;
        return h ^ h >>> 16;
    }

    public void clear() {
        Arrays.fill(bits, 0);
    }

    public void add(long key) {
        long h = mix(key);
        bits[(int) (h >>> 6) & bits.length - 1] |= 1L << h;
    }

    public boolean may(long key) {
        long h = mix(key);
        return (bits[(int) (h >>> 6) & bits.length - 1] >>> h & 1) != 0;
    }
}
