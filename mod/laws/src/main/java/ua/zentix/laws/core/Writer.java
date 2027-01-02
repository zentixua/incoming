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

    /** Asked before each thing that is done: false, and the rest waits for the next time. {@code writes}: how many it is. */
    @FunctionalInterface
    public interface Time { boolean more(int writes); }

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
     * @param changed when the game last changed a place, by {@link At#in}; null: nowhere
     * @param found   up to that tick nothing is done there, for the land was found changed
     */
    record Open(long chunk, List<Write> due, Held[] hand, boolean[] lost, Map<Integer, Long> changed, long found) {
        boolean gone(Write w) { Long m = changed == null ? null : changed.get(At.in(w.at())); return m != null && m > Page.ours(w.tick()); }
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
        while (!over) {
            if (open.isEmpty()) ahead(l, open);
            Open o = open.poll();
            if (o == null) break;
            waits = false;
            chunk(o);
            if (waits) again.add(o.chunk);
        }
        // a piece may be taken in one chunk and laid in another: whoever waited for it is gone to again
        for (int had = 0; !over && !again.isEmpty() && done > had; ) {
            had = done;
            List<Long> todo = again;
            again = new ArrayList<>();
            for (long c : todo) { waits = false; chunk(e.open(c)); if (over) break; if (waits) again.add(c); }
        }
    }

    /** The next chunks there are in memory, up to one that is put at once; what goes one by one in them is asked about together. */
    private void ahead(Order l, ArrayDeque<Open> open) {
        List<Write> next = new ArrayList<>();
        while (l.n > 0 && next.size() < NEXT) {
            long c = l.next();
            if (!g.loaded(c)) continue;
            Open o = e.open(c);
            open.add(o);
            if (o.due.size() >= g.many()) break;
            next.addAll(o.due);
        }
        if (!next.isEmpty()) g.next(next);
    }

    private void chunk(Open o) {
        List<Write> one = o.due.size() >= g.many() ? together(o) : o.due;
        Set<Long> held = new HashSet<>();
        for (Write w : one) {
            if (over) return;
            one(o, w, held);
        }
    }

    private void one(Open o, Write w, Set<Long> held) {
        boolean lays = lays(w), block = block(w);
        Due.Has has = lays ? e.has(w) : null;
        // a piece is laid down only after it was taken, and what comes later to that block only after that
        if (held.contains(w.at()) || has == Due.Has.WAITS) { held.add(w.at()); waits = true; return; }
        if (!time.more(1)) { over = true; return; }
        Held value = lays ? has == Due.Has.HAND ? e.hand(w.piece()) : Held.NOTHING : g.at(w.at());
        // it lies as its fall has left it
        if (w.what() == Write.What.LAY && value.code() != 0 && value.code() != w.code()) value = new Held(w.code(), value.holds());
        Write.How how = has == Due.Has.LOST ? Write.How.EMPTY : !block ? Write.How.DONE : e.gameChanged(w) ? Write.How.GONE : w.tick() <= o.found || g.keeps(w.deed(), w.at(), lays) ? Write.How.KEPT : Write.How.DONE;
        // something else stands there and nobody said so: land the game has made since, or a mod that writes past the game. It is a change of the game's like any other, and told now
        if (how == Write.How.DONE && block) {
            Held there = lays ? g.at(w.at()) : value;
            int meant = lays ? 0 : w.code();
            if (there.code() != meant) { j.hear(new Line.Set(w.at(), meant, there, g.saved(o.chunk))); how = Write.How.GONE; }
        }
        Line.Wrote l = new Line.Wrote(w.key(), how, value);
        j.hear(l);
        done++;
        if (told != null) told.accept(l);
        if (how == Write.How.DONE && block) g.set(w.at(), lays ? value : Held.NOTHING);
        else if (how == Write.How.DONE && w.what() == Write.What.BITS) g.bits(w.at(), value);
        else if (lays && how != Write.How.EMPTY) g.item(w.at(), value);
        if (how == Write.How.DONE) g.did(w, value);
    }

    // ---- many at once ----

    /** For each place: what stands there by now, and did at first; whether it is not for this way; whether what comes there waits. */
    private int[] now, was;
    private boolean[] alone, waiting;
    private long[] whose;

    /** Puts what is plain at once. @return what is left to be done one by one */
    private List<Write> together(Open o) {
        int n = o.due.size();
        int[] at = new int[n];
        places.clear();
        now = new int[n]; was = new int[n]; alone = new boolean[n]; waiting = new boolean[n]; whose = new long[n];
        List<Write> ask = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            Write w = o.due.get(i);
            int had = places.count, p = at[i] = places.of(At.in(w.at()));
            if (p == had) { was[p] = now[p] = g.plain(w.at()); alone[p] = now[p] < 0; }
            alone[p] |= switch (w.what()) {
                case TAKE, CLEAR -> o.gone(w) || w.tick() <= o.found;
                case LAY -> o.gone(w) || w.tick() <= o.found || o.lost[i] || !g.plain(w.code()) || o.hand[i] != null && o.hand[i].holds() != null;
                case BITS -> o.lost[i] || o.hand[i] != null && o.hand[i].holds() != null;
                case DROP -> true;
            };
            if (!alone[p] && block(w)) ask.add(w);
        }
        boolean[] keeps = g.keep(ask);
        List<Write> one = new ArrayList<>();
        Write[] did = new Write[n];
        Held[] value = new Held[n];
        int all = 0;
        Map<Integer, Held> plain = new HashMap<>();
        Map<Write.Piece, Held> taken = null;
        for (int i = 0, k = 0; i < n; i++) {
            Write w = o.due.get(i);
            int p = at[i];
            // by identity: what was asked about before its place turned out to be for the other way is passed over
            boolean asked = k < ask.size() && ask.get(k) == w, keep = asked && keeps[k];
            if (asked) k++;
            if (waiting[p]) continue;
            if (!alone[p] && keep) alone[p] = true;
            if (!alone[p] && block(w) && now[p] != (w.what() == Write.What.LAY ? 0 : w.code())) alone[p] = true;
            if (alone[p]) { one.add(w); continue; }
            Held v;
            if (lays(w)) {
                v = o.hand[i];
                // it breaks as it goes
                if (v == null && all > 0 && did[all - 1].what() == Write.What.TAKE && did[all - 1].piece().equals(w.piece())) v = value[all - 1];
                if (v == null && At.chunk(w.piece().at()) == o.chunk) {
                    if (taken == null) { taken = new HashMap<>(); for (int q = 0; q < all; q++) if (did[q].what() == Write.What.TAKE) taken.put(did[q].piece(), value[q]); }
                    v = taken.get(w.piece());
                }
                if (v == null) { waiting[p] = waits = true; continue; }
                if (w.what() == Write.What.LAY && v.code() != w.code()) v = plain.computeIfAbsent(w.code(), c -> new Held(c, null));
                if (w.what() == Write.What.LAY) { now[p] = w.code(); whose[p] = w.deed(); }
            } else {
                v = plain.computeIfAbsent(now[p], c -> new Held(c, null));
                if (taken != null && w.what() == Write.What.TAKE) taken.put(w.piece(), v);
                now[p] = 0;
                whose[p] = w.deed();
            }
            did[all] = w;
            value[all++] = v;
        }
        if (all == 0) return one;
        if (!time.more(all)) { over = true; return one; }
        j.hear(new Line.Wrotes(o.chunk, all == n ? did : Arrays.copyOf(did, all), all == n ? value : Arrays.copyOf(value, all)));
        done += all;
        if (told != null) for (int i = 0; i < all; i++) told.accept(new Line.Wrote(did[i].key(), Write.How.DONE, value[i]));
        int c = 0;
        for (int p = 0; p < places.count; p++) if (now[p] != was[p]) { places.in[c] = places.in[p]; now[c] = now[p]; whose[c++] = whose[p]; }
        if (c > 0) g.put(o.chunk, c, places.in, now, whose);
        for (int i = 0; i < all; i++) g.did(did[i], value[i]);
        return one;
    }
}
