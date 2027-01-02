package ua.zentix.laws.core;

import java.io.*;
import java.util.*;

/**
 * A chunk as it stood at some moment and each change since with its moment, so that it can be asked how it stood before any of them. Never changes: a change makes another page, and a reader keeps the one he has.
 * A moment is twice the tick; the game's changes of a tick are even and come first, ours are odd.
 */
public final class Page {
    static long game(long tick) { return 2 * tick; }
    static long ours(long tick) { return 2 * tick + 1; }

    private final short[] base;
    private final long[] when;
    private final int[] where;
    private final short[] what;
    private short[] seen;
    private long seenAt = Long.MIN_VALUE;
    private int open = -1;

    /** Milligrams our changes had added before the base. */
    private final long past;

    private Page(short[] base, long past, long[] when, int[] where, short[] what) { this.base = base; this.past = past; this.when = when; this.where = where; this.what = what; }
    Page(short[] base) { this(base, 0, new long[0], new int[0], new short[0]); }

    /** Blocks as they stood just before that moment. To be read only. */
    synchronized short[] before(long moment) {
        if (when.length == 0 || when[0] >= moment) return base;
        if (seenAt == moment) return seen;
        short[] b = room();
        for (int k = 0; k < when.length && when[k] < moment; k++) b[where[k]] = what[k];
        seenAt = moment;
        return seen = b;
    }

    /** Land the game never made has no blocks of its own, and may get some. */
    private short[] room() { int n = base.length; for (int w : where) n = Math.max(n, w + 256 & ~255); return Arrays.copyOf(base, n); }

    /** Whether the game changed that block after that moment. */
    boolean changed(int in, long after) {
        for (int k = when.length - 1; k >= 0 && when[k] > after; k--) if (where[k] == in && (when[k] & 1) == 0) return true;
        return false;
    }

    Page with(long moment, int in, short code) {
        int k = when.length, n = k + 1;
        while (k > 0 && (when[k - 1] > moment || when[k - 1] == moment && where[k - 1] > in)) k--;
        if (k > 0 && when[k - 1] == moment && where[k - 1] == in) { short[] w = what.clone(); w[k - 1] = code; return new Page(base, past, when, where, w); }
        long[] a = new long[n]; int[] b = new int[n]; short[] c = new short[n];
        System.arraycopy(when, 0, a, 0, k); System.arraycopy(where, 0, b, 0, k); System.arraycopy(what, 0, c, 0, k);
        a[k] = moment; b[k] = in; c[k] = code;
        System.arraycopy(when, k, a, k + 1, n - k - 1); System.arraycopy(where, k, b, k + 1, n - k - 1); System.arraycopy(what, k, c, k + 1, n - k - 1);
        return new Page(base, past, a, b, c);
    }

    /** Forgets what stood before that moment. */
    Page since(long moment, Laws laws) {
        int k = 0;
        while (k < when.length && when[k] < moment) k++;
        return k == 0 ? this : new Page(before(moment), added(laws, k), Arrays.copyOfRange(when, k, when.length), Arrays.copyOfRange(where, k, when.length), Arrays.copyOfRange(what, k, when.length));
    }

    /** Whether anything has changed here since its first moment. */
    boolean told() { return when.length > 0; }

    /** Blocks of open ground that whatever crosses this chunk has to cross: none if anything stands at its edge, for that may go on beside it. Asked of all that ever stood there. */
    synchronized int open(Laws laws) {
        if (open >= 0) return open;
        int x = 0, z = 0;
        for (int i = 0; i < base.length; i++) if (!laws.bare(base[i])) { x |= 1 << (i & 15); z |= 1 << (i >> 4 & 15); }
        for (int k = 0; k < when.length; k++) if (!laws.bare(what[k])) { x |= 1 << (where[k] & 15); z |= 1 << (where[k] >> 4 & 15); }
        return open = (x & 0x8001) != 0 || (z & 0x8001) != 0 ? 0 : 16 - Math.max(Integer.bitCount(x), Integer.bitCount(z));
    }

    /** What the farthest-reaching store that ever stood here can do from where it is, blocks. */
    synchronized double stores(Laws laws) {
        if (stores >= 0) return stores;
        double s = 0;
        for (short b : base) s = Math.max(s, laws.store(b));
        for (short b : what) s = Math.max(s, laws.store(b));
        return stores = s;
    }
    private double stores = -1;

    /** Milligrams that our changes alone have added. */
    long added(Laws laws) { return added(laws, when.length); }
    private long added(Laws laws, int first) {
        short[] b = room();
        long sum = past;
        for (int k = 0; k < first; k++) { if ((when[k] & 1) != 0) sum += laws.mg(what[k]) - laws.mg(b[where[k]]); b[where[k]] = what[k]; }
        return sum;
    }

    void write(DataOutput o) throws IOException {
        Bytes.blocks(o, base);
        o.writeLong(past);
        o.writeInt(when.length);
        for (int k = 0; k < when.length; k++) { o.writeLong(when[k]); o.writeInt(where[k]); o.writeShort(what[k]); }
    }

    static Page read(DataInput i) throws IOException {
        short[] base = Bytes.blocks(i);
        long past = i.readLong();
        int n = i.readInt();
        long[] a = new long[n]; int[] b = new int[n]; short[] c = new short[n];
        for (int k = 0; k < n; k++) { a[k] = i.readLong(); b[k] = i.readInt(); c[k] = i.readShort(); }
        return new Page(base, past, a, b, c);
    }
}
