package ua.zentix.laws.core;

import java.io.*;
import java.util.*;

/**
 * A chunk as it was handed over and each change since with its moment, so that it can be asked how it stood before any of them. Never changes: a change makes another page, and a reader keeps the one he has.
 * A moment is twice the tick; the game's changes of a tick are even and come first, ours are odd.
 */
final class Page {
    static long game(long tick) { return 2 * tick; }
    static long ours(long tick) { return 2 * tick + 1; }

    /**
     * What the waiting asks of a chunk, of all that ever stood there: the rows of x and of z in which anything stands, and how far the farthest-reaching store in it can do anything, blocks.
     * Looking through a whole chunk takes a worker some tenths of a millisecond, so it is done once.
     */
    record Seen(int x, int z, double stores) {
        static Seen of(Ground g, Laws laws) {
            int x = 0, z = 0;
            double s = 0;
            int last = 0;
            boolean bare = true;
            for (int k = g.low(); k < g.high(); k++) if (!g.empty(k)) for (int i = 0; i < 4096; i++) {
                int c = g.at(i & 15, (k << 4) + (i >> 8), i >> 4 & 15);
                if (c != last) { last = c; bare = laws.bare(c); if (!bare) s = Math.max(s, laws.store(c)); }
                if (!bare) { x |= 1 << (i & 15); z |= 1 << (i >> 4 & 15); }
            }
            return new Seen(x, z, s);
        }
        Seen and(int in, int code, Laws laws) { return laws.bare(code) ? this : new Seen(x | 1 << (in & 15), z | 1 << (in >> 4 & 15), Math.max(stores, laws.store(code))); }
        /** Blocks of open ground that whatever crosses this chunk has to cross: none if anything stands at its edge, for that may go on beside it. */
        int open() { return (x & 0x8001) != 0 || (z & 0x8001) != 0 ? 0 : 16 - Math.max(Integer.bitCount(x), Integer.bitCount(z)); }
    }

    private final Ground base;
    final Seen seen;
    /** Changes whose moments are forgotten: each place once. */
    private final int[] oldWhere, oldWhat;
    /** Milligrams our changes of those had added. */
    private final long past;
    private final long[] when;
    private final int[] where, what;
    private View view;
    private long viewAt = Long.MIN_VALUE;

    private Page(Ground base, Seen seen, int[] oldWhere, int[] oldWhat, long past, long[] when, int[] where, int[] what) { this.base = base; this.seen = seen; this.oldWhere = oldWhere; this.oldWhat = oldWhat; this.past = past; this.when = when; this.where = where; this.what = what; }
    Page(Ground base, Seen seen) { this(base, seen, new int[0], new int[0], 0, new long[0], new int[0], new int[0]); }

    /** Blocks as they stood just before that moment. */
    synchronized View before(long moment) {
        int n = count(moment);
        // the same for every moment between two changes
        long at = n == 0 ? Long.MIN_VALUE + 1 : when[n - 1];
        if (viewAt == at) return view;
        viewAt = at;
        return view = over(n);
    }
    private int count(long moment) { int k = 0; while (k < when.length && when[k] < moment) k++; return k; }
    private View over(int n) {
        int o = oldWhere.length;
        int[] a = Arrays.copyOf(oldWhere, o + n), b = Arrays.copyOf(oldWhat, o + n);
        System.arraycopy(where, 0, a, o, n);
        System.arraycopy(what, 0, b, o, n);
        return new View(base, a, b, o + n);
    }

    /** Whether the game changed that block after the one moment and not after the other. */
    boolean changed(int in, long after, long to) {
        for (int k = when.length - 1; k >= 0 && when[k] > after; k--) if (when[k] <= to && where[k] == in && (when[k] & 1) == 0) return true;
        return false;
    }

    /** When the game last changed each place that it did; null: none that is remembered. */
    Map<Integer, Long> changed() { Map<Integer, Long> m = null; for (int k = 0; k < when.length; k++) if ((when[k] & 1) == 0) { if (m == null) m = new HashMap<>(); m.put(where[k], when[k]); } return m; }

    /** All the changes of one moment at once: code by place. */
    Page with(long moment, Map<Integer, Integer> to, Laws laws) {
        int a = count(moment), b = count(moment + 1);
        TreeMap<Integer, Integer> now = new TreeMap<>();
        for (int k = a; k < b; k++) now.put(where[k], what[k]);
        now.putAll(to);
        Seen s = seen;
        for (var e : to.entrySet()) s = s.and(e.getKey(), e.getValue(), laws);
        int m = now.size(), n = when.length - (b - a) + m, k = a;
        long[] w = new long[n];
        int[] p = new int[n], q = new int[n];
        System.arraycopy(when, 0, w, 0, a); System.arraycopy(where, 0, p, 0, a); System.arraycopy(what, 0, q, 0, a);
        for (var e : now.entrySet()) { w[k] = moment; p[k] = e.getKey(); q[k++] = e.getValue(); }
        System.arraycopy(when, b, w, k, when.length - b); System.arraycopy(where, b, p, k, when.length - b); System.arraycopy(what, b, q, k, when.length - b);
        return new Page(base, s, oldWhere, oldWhat, past, w, p, q);
    }

    /** Forgets the moments before that one. */
    Page since(long moment, Laws laws) {
        int n = count(moment);
        if (n == 0) return this;
        TreeMap<Integer, Integer> old = new TreeMap<>();
        for (int k = 0; k < oldWhere.length; k++) old.put(oldWhere[k], oldWhat[k]);
        for (int k = 0; k < n; k++) old.put(where[k], what[k]);
        int[] a = new int[old.size()], b = new int[old.size()];
        int k = 0;
        for (var e : old.entrySet()) { a[k] = e.getKey(); b[k++] = e.getValue(); }
        return new Page(base, seen, a, b, added(laws, n), Arrays.copyOfRange(when, n, when.length), Arrays.copyOfRange(where, n, when.length), Arrays.copyOfRange(what, n, when.length));
    }

    /** Whether any change is still remembered with its moment. */
    boolean told() { return when.length > 0; }

    /** Milligrams that our changes alone have added. */
    long added(Laws laws) { return added(laws, when.length); }
    private long added(Laws laws, int n) {
        if (n == 0) return past;
        long sum = past;
        View v = over(0);
        Map<Integer, Integer> now = new HashMap<>();
        for (int k = 0; k < n; k++) {
            Integer was = now.put(where[k], what[k]);
            if ((when[k] & 1) != 0) sum += laws.mg(what[k]) - laws.mg(was == null ? v.at(where[k]) : was);
        }
        return sum;
    }

    void write(DataOutput o) throws IOException {
        Ground.write(o, base);
        o.writeInt(seen.x);
        o.writeInt(seen.z);
        o.writeDouble(seen.stores);
        o.writeLong(past);
        o.writeInt(oldWhere.length);
        for (int k = 0; k < oldWhere.length; k++) { o.writeInt(oldWhere[k]); o.writeInt(oldWhat[k]); }
        o.writeInt(when.length);
        for (int k = 0; k < when.length; k++) { o.writeLong(when[k]); o.writeInt(where[k]); o.writeInt(what[k]); }
    }

    static Page read(DataInput i) throws IOException {
        Ground g = Ground.read(i);
        Seen s = new Seen(i.readInt(), i.readInt(), i.readDouble());
        long past = i.readLong();
        int[] a = new int[i.readInt()], b = new int[a.length];
        for (int k = 0; k < a.length; k++) { a[k] = i.readInt(); b[k] = i.readInt(); }
        int n = i.readInt();
        long[] w = new long[n];
        int[] p = new int[n], q = new int[n];
        for (int k = 0; k < n; k++) { w[k] = i.readLong(); p[k] = i.readInt(); q[k] = i.readInt(); }
        return new Page(g, s, a, b, past, w, p, q);
    }
}
