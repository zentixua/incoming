package ua.zentix.destruction.run;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;

/** Cells in which something lies loose, a bit for each: what falls leave is hundreds of thousands of blocks, and every fall is told of its neighbours' again and again. */
public final class Lying {
    /** By section, 64 words of 64 cells. */
    private final Long2ObjectOpenHashMap<long[]> sections = new Long2ObjectOpenHashMap<>();

    public interface Cell {
        void at(int x, int y, int z);
    }

    private static long section(int x, int y, int z) {
        return (long) (x >> 4 & 0x3FFFFF) << 42 | (long) (z >> 4 & 0x3FFFFF) << 20 | y >> 4 & 0xFFFFF;
    }

    private static int cell(int x, int y, int z) {
        return (y & 15) << 8 | (z & 15) << 4 | x & 15;
    }

    public boolean at(int x, int y, int z) {
        if (sections.isEmpty()) return false;
        long[] s = sections.get(section(x, y, z));
        int c = cell(x, y, z);
        return s != null && (s[c >> 6] >> c & 1) != 0;
    }

    public void add(int x, int y, int z) {
        int c = cell(x, y, z);
        sections.computeIfAbsent(section(x, y, z), k -> new long[64])[c >> 6] |= 1L << c;
    }

    public void remove(int x, int y, int z) {
        long[] s = sections.get(section(x, y, z));
        int c = cell(x, y, z);
        if (s != null) s[c >> 6] &= ~(1L << c);
    }

    public void addAll(Lying other) {
        for (var e : other.sections.long2ObjectEntrySet()) {
            long[] to = sections.computeIfAbsent(e.getLongKey(), k -> new long[64]), from = e.getValue();
            for (int i = 0; i < to.length; i++) to[i] |= from[i];
        }
    }

    public void each(Cell to) {
        for (var e : sections.long2ObjectEntrySet()) {
            long k = e.getLongKey();
            int x = (int) (k >> 42) << 4, z = (int) (k << 22 >> 42) << 4, y = (int) (k << 44 >> 44) << 4;
            long[] s = e.getValue();
            for (int i = 0; i < s.length; i++) for (long w = s[i]; w != 0; w &= w - 1) {
                int c = i << 6 | Long.numberOfTrailingZeros(w);
                to.at(x | c & 15, y | c >> 8, z | c >> 4 & 15);
            }
        }
    }
}
