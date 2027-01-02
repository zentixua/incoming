package ua.zentix.laws.core;

/** A chunk as it stood before some moment: the land as it was handed over, and what has changed by then laid over it. Never changes. */
public final class View {
    private final Ground base;
    /** Open addressing by place; a place plus one, so that 0 is a free slot. */
    private final int[] keys, codes;
    private final int mask;
    /** Lowest section and the one after the highest in which anything stands or stood. */
    public final int low, high;

    /** @param in places, later ones win; the first {@code n} of them */
    View(Ground base, int[] in, int[] code, int n) {
        this.base = base;
        int size = n == 0 ? 0 : Integer.highestOneBit(Math.max(2, 2 * n)) * 2, lo = base.low(), hi = base.high();
        if (lo == hi && n > 0) { lo = Integer.MAX_VALUE; hi = Integer.MIN_VALUE; }
        keys = new int[size];
        codes = new int[size];
        mask = size - 1;
        for (int k = 0; k < n; k++) {
            int s = (in[k] >> 12) - 128;
            lo = Math.min(lo, s);
            hi = Math.max(hi, s + 1);
            int i = slot(in[k]);
            keys[i] = in[k] + 1;
            codes[i] = code[k];
        }
        low = lo;
        high = hi;
    }
    private int slot(int in) { int i = (in * 0x9E3779B9 >>> 7) & mask; while (keys[i] != 0 && keys[i] != in + 1) i = i + 1 & mask; return i; }

    /** x and z are taken within the chunk. */
    public int at(int x, int y, int z) {
        x &= 15;
        z &= 15;
        if (mask >= 0) { int in = x | z << 4 | y + 2048 << 8, i = slot(in); if (keys[i] != 0) return codes[i]; }
        int s = y >> 4;
        return s < base.low() || s >= base.high() || base.empty(s) ? 0 : base.at(x, y, z);
    }

    /** Nothing stands in that section for certain. */
    public boolean empty(int section) {
        if (section >= base.low() && section < base.high() && !base.empty(section)) return false;
        for (int k : keys) if (k != 0 && (k - 1 >> 12) - 128 == section) return false;
        return true;
    }
    int at(int in) { return at(in & 15, (in >> 8) - 2048, in >> 4 & 15); }
}
