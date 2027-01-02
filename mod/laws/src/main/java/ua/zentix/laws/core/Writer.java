package ua.zentix.laws.core;

import java.util.*;

/**
 * The one writer: does what is due to the blocks of chunks in memory, chunk by chunk, each in the order of the event, and tells how it went. What the game or a guard has kept meanwhile is a change of theirs, no fault.
 * <p>Where much of a chunk changes ({@link Game#many}) all that is plain there is put at once: where the block alone goes or comes, nobody keeps it and it is as the laws have it. Everything else goes one by one, by the same rule.
 * That is no other outcome, only a cheaper way to it.
 */
public final class Writer {
    /** The game's side of it. A value is a block with all it holds. */
    public interface Game {
        boolean loaded(long chunk);
        /** What is written first has the least; the tick at which the chunk's oldest was due. */
        default double first(long chunk, long tick) { return tick; }
        /** What comes next one by one, in order, as far as there is time: to ask the guards about many at once. */
        default void next(List<Write> due) {}
        /** Whether a guard keeps that block now from the deed, or keeps it from laying something there. */
        boolean keeps(long deed, long at, boolean lays);
        /** The time of the chunk's last save. */
        long saved(long chunk);
        /** What stands there. */
        Held at(long at);
        void set(long at, Held value);
        void item(long at, Held value);
        /** It broke to bits there: what a block leaves then, and all that was in it. */
        void bits(long at, Held value);
        /** That is done now, as it was meant; {@code value}: the block it was done with. Nothing may be written from here. */
        default void did(Write w, Held value) {}

        /** From so many writes due in a chunk what is plain there is put at once. */
        default int many() { return Integer.MAX_VALUE; }
        /** The code of what stands there, if it is a block and nothing beside it, whose going nobody notices but those beside it; else below nought. */
        default int plain(long at) { return -1; }
        /** The same of a block that is laid. */
        default boolean plain(int code) { return false; }
        /** {@link #keeps} for all of these, of one chunk, at once. */
        default boolean[] keep(List<Write> of) { boolean[] k = new boolean[of.size()]; for (int i = 0; i < k.length; i++) k[i] = keeps(of.get(i).deed(), of.get(i).at(), of.get(i).what() == Write.What.LAY); return k; }
        /** These stand there now, all plain: {@code places} by {@link At#in}, with whose deed each is. */
        default void put(long chunk, int count, int[] places, int[] codes, long[] deeds) { throw new UnsupportedOperationException(); }
    }

    /** Asked before each thing that is done: false, and the rest waits for the next time. {@code writes}: how many it is, in which chunk. */
    @FunctionalInterface
    public interface Time { boolean more(int writes, long chunk); }

    /** Chunks by who is first; only so many of them are put in order as there is time for. */
    static final class Order {
        private final Game g;
        private double[] first;
        private long[] chunk;
        private int n;
        Order(Game g) { this.g = g; }

        void take(long[] chunks, long[] since, int count) { n = count; chunk = Arrays.copyOf(chunks, n); first = new double[n]; for (int i = 0; i < n; i++) first[i] = since[i]; }
        void heap() { for (int i = 0; i < n; i++) first[i] = g.first(chunk[i], (long) first[i]); for (int i = n / 2 - 1; i >= 0; i--) down(i); }
        private boolean less(int a, int b) { return first[a] != first[b] ? first[a] < first[b] : chunk[a] < chunk[b]; }
        private void swap(int a, int b) { double f = first[a]; long c = chunk[a]; first[a] = first[b]; chunk[a] = chunk[b]; first[b] = f; chunk[b] = c; }
        private void down(int i) { for (int k; (k = 2 * i + 1) < n; i = k) { if (k + 1 < n && less(k + 1, k)) k++; if (!less(k, i)) return; swap(i, k); } }
        /** Takes the first away. */
        long next() { long c = chunk[0]; swap(0, --n); down(0); return c; }
    }

    /**
     * What is due in one chunk, and what is known of it at that moment.
     *
     * @param hand    for what comes out of the hand: what it is, or null
     * @param lost    for the same: it was never to be had
     * @param changed when the game last changed a place, null: nowhere
     * @param found   up to that tick nothing is done there, for the land was found changed
     */
    record Open(long chunk, Write[] due, Held[] hand, boolean[] lost, Moments changed, long found) {
        boolean gone(Write w) { return changed != null && changed.at(At.in(w.at())) > Page.ours(w.tick()); }
    }

    /** A moment for some places. */
    static final class Moments {
        private final Places places = new Places();
        private long[] when = new long[16];
        void put(int place, long moment) { int p = places.of(place); if (p >= when.length) when = Arrays.copyOf(when, 2 * when.length); when[p] = moment; }
        /** Before all others: none. */
        long at(int place) { int p = places.find(place); return p < 0 ? Long.MIN_VALUE : when[p]; }
    }

    /** Places one question to the guards is about at most, for those that go one by one. */
    private static final int NEXT = 1024;

    public static void write(Journal j, Game g, Time time) { write(j, g, time, null); }
    /** @param told each thing that was done; null: nobody asks */
    static void write(Journal j, Game g, Time time, java.util.function.Consumer<Line.Wrote> told) { new Writer(j, g, time, told).all(); }

    private final Journal j;
    private final Engine e;
    private final Game g;
    private final Time time;
    private final java.util.function.Consumer<Line.Wrote> told;
    private int done;
    /** There is no time left. */
    private boolean over;
    /** Something in this chunk waits for a piece that has not been taken. */
    private boolean waits;
    /**
     * Done and not heard yet, with what was taken out one by one meanwhile. All of it is heard at once at the end: at the engine's door the world's thread waits for whoever is inside, and for each chunk anew that was half of the time in the
     * first seconds of a city.
     */
    private final List<Line> lines = new ArrayList<>();
    private final Map<Write.Piece, Held> mine = new HashMap<>();
    private final Places places = new Places();

    private Writer(Journal j, Game g, Time time, java.util.function.Consumer<Line.Wrote> told) { this.j = j; this.e = j.engine; this.g = g; this.time = time; this.told = told; }

    private static boolean lays(Write w) { return w.what() == Write.What.LAY || w.what() == Write.What.DROP || w.what() == Write.What.BITS; }
    private static boolean block(Write w) { return w.what() != Write.What.DROP && w.what() != Write.What.BITS; }

    private void all() {
        Order l = new Order(g);
        e.owing(l);
        l.heap();
        ArrayDeque<Open> open = new ArrayDeque<>();
        List<Long> again = new ArrayList<>();
        try {
            while (!over) {
                if (open.isEmpty()) ahead(l, open);
                Open o = open.poll();
                if (o == null) break;
                again(o, again);
            }
            // a piece may be taken in one chunk and laid in another: whoever waited for it is gone to again
            for (int had = 0; !over && !again.isEmpty() && done > had; ) {
                had = done;
                heard();
                List<Long> todo = again;
                again = new ArrayList<>();
                for (Open o : e.open(todo)) { again(o, again); if (over) break; }
            }
        } finally { heard(); }
    }
    private void again(Open o, List<Long> again) { waits = false; chunk(o); if (waits) again.add(o.chunk); }
    private void heard() { if (!lines.isEmpty()) j.hear(List.copyOf(lines)); lines.clear(); mine.clear(); }

    /** So many chunks are looked at together: what there is no time for has been looked at in vain. */
    private static final int AHEAD = 8;

    /** The next chunks there are in memory; what goes one by one in them is asked about together. */
    private void ahead(Order l, ArrayDeque<Open> open) {
        List<Long> chunks = new ArrayList<>(AHEAD);
        while (l.n > 0 && chunks.size() < AHEAD) { long c = l.next(); if (g.loaded(c)) chunks.add(c); }
        List<Write> next = new ArrayList<>();
        for (Open o : e.open(chunks)) { open.add(o); if (o.due.length < g.many() && next.size() < NEXT) Collections.addAll(next, o.due); }
        if (!next.isEmpty()) g.next(next);
    }

    private void chunk(Open o) {
        Set<Long> held = new HashSet<>();
        if (o.due.length < g.many()) { for (int i = 0; i < o.due.length && !over; i++) one(o, i, held); return; }
        together(o);
        for (int k = 0; k < lefts && !over; k++) one(o, left[k], held);
    }

    private void one(Open o, int i, Set<Long> held) {
        Write w = o.due[i];
        boolean lays = lays(w), block = block(w);
        Held hand = !lays ? null : o.hand[i] != null ? o.hand[i] : mine.get(w.piece());
        boolean lost = lays && hand == null && o.lost[i];
        // a piece is laid down only after it was taken, and what comes later to that block only after that
        if (held.contains(w.at()) || lays && hand == null && !lost) { held.add(w.at()); waits = true; return; }
        if (!time.more(1, o.chunk)) { over = true; return; }
        Held value = lays ? hand != null ? hand : Held.NOTHING : g.at(w.at());
        // it lies as its fall has left it
        if (w.what() == Write.What.LAY && value.code() != 0 && value.code() != w.code()) value = new Held(w.code(), value.holds());
        Write.How how = lost ? Write.How.EMPTY : !block ? Write.How.DONE : o.gone(w) ? Write.How.GONE : w.tick() <= o.found || g.keeps(w.deed(), w.at(), lays) ? Write.How.KEPT : Write.How.DONE;
        // something else stands there and nobody said so: land the game has made since, or a mod that writes past the game. It is a change of the game's like any other, and told now
        if (how == Write.How.DONE && block) {
            Held there = lays ? g.at(w.at()) : value;
            int meant = lays ? 0 : w.code();
            if (there.code() != meant) { lines.add(new Line.Set(w.at(), meant, there, g.saved(o.chunk))); how = Write.How.GONE; }
        }
        Line.Wrote l = new Line.Wrote(w.key(), how, value);
        lines.add(l);
        if (w.what() == Write.What.TAKE && how == Write.How.DONE) mine.put(w.piece(), value);
        done++;
        if (told != null) told.accept(l);
        if (how == Write.How.DONE && block) g.set(w.at(), lays ? value : Held.NOTHING);
        else if (how == Write.How.DONE && w.what() == Write.What.BITS) g.bits(w.at(), value);
        else if (lays && how != Write.How.EMPTY) g.item(w.at(), value);
        if (how == Write.How.DONE) g.did(w, value);
    }

    // ---- many at once ----

    // In small phases, each a method of its own: as one it was compiled anew seven times in the first five seconds of a city, for each new branch that a wave met, on the cores the server needs then.

    /** For each place: what stands there by now, and did at first; whether it is not for this way; whether what comes there waits; whose the last change was. */
    private int[] now, was;
    private boolean[] alone, waiting;
    private long[] whose;
    /** For each write its place, and whether the guards were asked about it. */
    private int[] at;
    private boolean[] asked;
    private final List<Write> ask = new ArrayList<>();
    /** By their numbers, what is left to be done one by one. */
    private int[] left;
    private int lefts;
    /** What is done, and with which block. */
    private Write[] did;
    private Held[] value;
    private int all;
    /** What is taken here and may be laid here too, from the first that asks on. */
    private Map<Write.Piece, Held> taken;

    /** Puts what is plain at once. */
    private void together(Open o) {
        begins(o.due.length);
        for (int i = 0; i < o.due.length; i++) place(o, i);
        boolean[] keeps = g.keep(ask);
        for (int i = 0, k = 0; i < o.due.length; i++) if (asked[i] && keeps[k++]) alone[at[i]] = true;
        for (int i = 0; i < o.due.length; i++) if (!waiting[at[i]]) { if (alone[at[i]]) left[lefts++] = i; else if (lays(o.due[i])) laid(o, i); else gone(o, i); }
        if (all > 0) puts(o.chunk);
    }

    private void begins(int n) {
        places.clear();
        if (at == null || at.length < n) { int m = Math.max(n, 1024); at = new int[m]; now = new int[m]; was = new int[m]; alone = new boolean[m]; waiting = new boolean[m]; whose = new long[m]; asked = new boolean[m]; left = new int[m]; }
        Arrays.fill(waiting, 0, n, false);
        ask.clear();
        lefts = 0;
        did = new Write[n];
        value = new Held[n];
        all = 0;
        taken = null;
    }

    private void place(Open o, int i) {
        Write w = o.due[i];
        int had = places.count, p = at[i] = places.of(At.in(w.at()));
        if (p == had) { was[p] = now[p] = g.plain(w.at()); alone[p] = now[p] < 0; }
        if (!alone[p]) alone[p] = !together(o, w, i);
        if (asked[i] = !alone[p] && block(w)) ask.add(w);
    }

    /** Whether that write alone could go with the many. */
    private boolean together(Open o, Write w, int i) {
        if (w.what() == Write.What.DROP) return false;
        boolean bare = o.hand[i] == null || o.hand[i].holds() == null;
        if (w.what() == Write.What.BITS) return bare && !o.lost[i];
        if (w.tick() <= o.found || o.gone(w)) return false;
        return w.what() != Write.What.LAY || bare && !o.lost[i] && g.plain(w.code());
    }

    private void gone(Open o, int i) {
        Write w = o.due[i];
        int p = at[i];
        // the game has something else there and nobody said so: that is told one by one
        if (now[p] != w.code()) { alone[p] = true; left[lefts++] = i; return; }
        Held v = plain(now[p]);
        if (taken != null && w.what() == Write.What.TAKE) taken.put(w.piece(), v);
        now[p] = 0;
        whose[p] = w.deed();
        did(w, v);
    }

    private void laid(Open o, int i) {
        Write w = o.due[i];
        int p = at[i];
        Held v = hand(o, i);
        if (v == null) { waiting[p] = waits = true; return; }
        if (w.what() == Write.What.LAY) {
            if (now[p] != 0) { alone[p] = true; left[lefts++] = i; return; }
            v = plain(w.code());
            now[p] = w.code();
            whose[p] = w.deed();
        }
        did(w, v);
    }

    /** Null: it has not been taken yet. */
    private Held hand(Open o, int i) {
        if (o.hand[i] != null) return o.hand[i];
        Write.Piece p = o.due[i].piece();
        // it breaks as it goes
        if (all > 0 && did[all - 1].what() == Write.What.TAKE && did[all - 1].piece().equals(p)) return value[all - 1];
        if (At.chunk(p.at()) != o.chunk) return null;
        if (taken == null) { taken = new HashMap<>(); for (int q = 0; q < all; q++) if (did[q].what() == Write.What.TAKE) taken.put(did[q].piece(), value[q]); }
        return taken.get(p);
    }

    private final Map<Integer, Held> plain = new HashMap<>();
    private Held last = Held.NOTHING;
    private Held plain(int code) { return last.code() == code ? last : (last = plain.computeIfAbsent(code, c -> new Held(c, null))); }
    private void did(Write w, Held v) { did[all] = w; value[all++] = v; }

    private void puts(long chunk) {
        if (!time.more(all, chunk)) { over = true; return; }
        lines.add(new Line.Wrotes(chunk, all == did.length ? did : Arrays.copyOf(did, all), all == did.length ? value : Arrays.copyOf(value, all)));
        done += all;
        if (told != null) for (int i = 0; i < all; i++) told.accept(new Line.Wrote(did[i].key(), Write.How.DONE, value[i]));
        int c = 0;
        for (int p = 0; p < places.count; p++) if (now[p] != was[p]) { places.in[c] = places.in[p]; now[c] = now[p]; whose[c++] = whose[p]; }
        if (c > 0) g.put(chunk, c, places.in, now, whose);
        for (int i = 0; i < all; i++) g.did(did[i], value[i]);
    }
}
