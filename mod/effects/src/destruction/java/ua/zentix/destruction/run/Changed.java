package ua.zentix.destruction.run;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.Arrays;

/** Cells of the world a fall has changed, each with a number: asked for every block near every piece in every step, so by sections and not by a map of cells. One thread. */
final class Changed {
    static final int NONE = -2;

    private final Long2ObjectOpenHashMap<int[]> sections = new Long2ObjectOpenHashMap<>();
    /** The section asked for last. */
    private long last = Long.MIN_VALUE;
    private int[] lastOf;

    /** What came of the cell; the answer is the cell's number from now on, {@link #NONE} to forget it. */
    interface Each {
        int now(int x, int y, int z, int was);
    }

    private static long section(int x, int y, int z) {
        return (long) (x >> 4 & 0x3FFFFF) << 42 | (long) (z >> 4 & 0x3FFFFF) << 20 | y >> 4 & 0xFFFFF;
    }

    private static int cell(int x, int y, int z) {
        return (y & 15) << 8 | (z & 15) << 4 | x & 15;
    }

    int get(int x, int y, int z) {
        long k = section(x, y, z);
        if (k != last) {
            last = k;
            lastOf = sections.get(k);
        }
        return lastOf == null ? NONE : lastOf[cell(x, y, z)];
    }

    /** Returns what it was. */
    int put(int x, int y, int z, int now) {
        int was = get(x, y, z);
        if (lastOf == null) {
            Arrays.fill(lastOf = new int[4096], NONE);
            sections.put(last, lastOf);
        }
        lastOf[cell(x, y, z)] = now;
        return was;
    }

    void each(Each to) {
        for (var e : sections.long2ObjectEntrySet()) {
            long k = e.getLongKey();
            int x = (int) (k >> 42) << 4, z = (int) (k << 22 >> 42) << 4, y = (int) (k << 44 >> 44) << 4;
            int[] all = e.getValue();
            for (int i = 0; i < all.length; i++) if (all[i] != NONE) all[i] = to.now(x + (i & 15), y + (i >> 8), z + (i >> 4 & 15), all[i]);
        }
    }
}
