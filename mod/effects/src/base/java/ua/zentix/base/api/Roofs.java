package ua.zentix.base.api;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;

/** How far up the roof over a place is, up to {@link Indoors#HIGH}. Places of a column are asked for one after another, and what was looked through for one is not looked through for the next. */
public final class Roofs {
    /** What a place is seen through to the sky by. */
    @FunctionalInterface
    public interface Sky {
        /** 1: it keeps the sky off, 0: it does not, -1: not known. */
        int at(int x, int y, int z);

        /** Nothing stands over this height, as far as is known without looking. */
        default int top(int x, int z) {
            return Integer.MAX_VALUE;
        }
    }

    private final Sky sky;
    /** By column a run of places found to have a roof: from the low half on, below the high one, where it is. */
    private final Long2LongOpenHashMap under = new Long2LongOpenHashMap();
    /** By column a run of places that keep nothing off: over the low half, up to the high one. */
    private final Long2LongOpenHashMap clear = new Long2LongOpenHashMap();

    public Roofs(Sky sky) {
        this.sky = sky;
    }

    /** Blocks up to the first that keeps the sky off; 0: none does, -1: not known. */
    public int over(int x, int y, int z) {
        long column = (long) x << 32 | z & 0xFFFFFFFFL, run = under.get(column);
        if (y >= (int) run && y < (int) (run >> 32)) return (int) (run >> 32) - y;
        long none = clear.get(column);
        int low = (int) none, high = (int) (none >> 32), end = y + Indoors.HIGH, last = Math.min(end, sky.top(x, z)), k = y + 1;
        for (; k <= last; k++) {
            if (k > low && k <= high) {
                k = high;
                continue;
            }
            int is = sky.at(x, k, z);
            if (is < 0) return -1;
            if (is == 0) continue;
            under.put(column, (long) k << 32 | y & 0xFFFFFFFFL);
            return k - y;
        }
        if (y < low || y > high) clear.put(column, (long) Math.max(last, y) << 32 | y & 0xFFFFFFFFL);
        else if (last > high) clear.put(column, (long) last << 32 | low & 0xFFFFFFFFL);
        return 0;
    }

    /** A block of the column is another. */
    public void changed(int x, int z) {
        long column = (long) x << 32 | z & 0xFFFFFFFFL;
        under.remove(column);
        clear.remove(column);
    }

    public void clear() {
        under.clear();
        clear.clear();
    }
}
