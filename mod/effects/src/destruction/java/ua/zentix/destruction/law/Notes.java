package ua.zentix.destruction.law;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.Arrays;
import java.util.List;
import org.jetbrains.annotations.Nullable;

/**
 * What a question has found out of cells, and which of them its present way has come by: sections in arrays, those asked for last at hand. {@link Frame.Ground} goes over the rock round a cave
 * hundreds of thousands of cells at a time, and in tables of single cells that was most of a look.
 */
final class Notes {
    /** Kept at most of those nobody uses, 24 KB each. */
    private static final int KEPT = 256;

    /** A section of 16 cells each way; of columns, those with {@code y} 0. */
    static final class Page {
        /** What is known of each cell, 0: nothing. */
        final short[] is = new short[4096];
        /** Its place on the way that came by it last: those of a way are numbered on from the last one of the way before. */
        final int[] way = new int[4096];
        /** Of columns: the run of one asked for last. */
        int @Nullable [][] run;
    }

    private final Long2ObjectOpenHashMap<Page> pages = new Long2ObjectOpenHashMap<>();
    private final long[] keys = new long[8];
    private final Page[] last = new Page[8];
    @Nullable private List<Page> spare;

    /** The number the next way begins at; what is below it belongs to ways that are over. */
    int next = 1;

    Page page(int x, int y, int z) {
        int sx = x >> 4, sy = y >> 4, sz = z >> 4, slot = (sx & 1) << 2 | (sz & 1) << 1 | sy & 1;
        long k = (long) (sx & 0x3FFFFF) << 42 | (long) (sz & 0x3FFFFF) << 20 | sy & 0xFFFFF;
        Page p = last[slot];
        if (p != null && keys[slot] == k) return p;
        p = pages.get(k);
        if (p == null) pages.put(k, p = spare == null || spare.isEmpty() ? new Page() : spare.remove(spare.size() - 1));
        keys[slot] = k;
        return last[slot] = p;
    }

    static int cell(int x, int y, int z) {
        return (y & 15) << 8 | (z & 15) << 4 | x & 15;
    }

    /** Borrows its pages from {@code spare}, until {@link #done}. */
    Notes from(List<Page> spare) {
        this.spare = spare;
        return this;
    }

    void done() {
        if (spare == null) return;
        for (Page p : pages.values()) {
            if (spare.size() >= KEPT) break;
            Arrays.fill(p.is, (short) 0);
            Arrays.fill(p.way, 0);
            if (p.run != null) Arrays.fill(p.run, null);
            spare.add(p);
        }
        pages.clear();
        Arrays.fill(last, null);
        next = 1;
    }
}
