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
        /** What is written first has the least; {@code tick}: at which the chunk's oldest was due, {@code count}: how much is. */
        default double first(long chunk, long tick, int count) { return tick; }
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
        private int[] many;
        private int n;
        Order(Game g) { this.g = g; }

        void take(long[] chunks, long[] since, int[] due, int count) { chunk = new long[count]; first = new double[count]; many = new int[count]; for (int i = 0; i < count; i++) if (since[i] != Long.MAX_VALUE) { chunk[n] = chunks[i]; many[n] = due[i]; first[n++] = since[i]; } }
        void heap() { for (int i = 0; i < n; i++) first[i] = g.first(chunk[i], (long) first[i], many[i]); for (int i = n / 2 - 1; i >= 0; i--) down(i); }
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
     * @param ahead   what of it goes at once, as a worker has found; null: nobody has
     * @param alone   nothing of it goes at once
     * @param found   up to that tick nothing is done there, for the land was found changed
     */
    record Open(long chunk, Write[] due, Held[] hand, boolean[] lost, Moments changed, long found, Together ahead, boolean alone) {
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
            rests(again);
            // a piece may be taken in one chunk and laid in another: whoever waited for it is gone to again
            for (int had = 0; !over && !again.isEmpty() && done > had; ) {
                had = done;
                heard();
                List<Long> todo = again;
                again = new ArrayList<>();
                for (Open o : e.open(todo)) { again(o, again); if (over) break; }
                rests(again);
            }
        } finally { heard(); }
        // also when there was no time for all: else they would be gone through again and again, and nobody came to the rest
        nothing.addAll(again);
        if (!nothing.isEmpty()) e.sleep(nothing);
    }
    private void again(Open o, List<Long> again) { waits = false; chunk(o); if (waits) again.add(o.chunk); }

    /** Chunks where nothing went at once, and what waits is waited for. */
    private final Set<Long> nothing = new HashSet<>();

    /** What is left of a chunk after the many: that costs as much for each, a chest with its things, as for a wall, and waits until nobody has walls to go. */
    private record Rest(Open of, int[] left, int count) {}
    private final List<Rest> rest = new ArrayList<>();
    private void rests(List<Long> again) {
        for (Rest v : rest) {
            if (over) break;
            waits = false;
            Set<Long> held = new HashSet<>();
            for (int k = 0; k < v.count && !over; k++) one(v.of, v.left[k], held);
            if (waits && !again.contains(v.of.chunk)) again.add(v.of.chunk);
        }
        rest.clear();
    }
    private void heard() { if (!lines.isEmpty()) j.hear(List.copyOf(lines)); lines.clear(); mine.clear(); }

    /** So many chunks are opened together at most, and twice as many each time: what there is no time for has been opened in vain. */
    private static final int AHEAD = 16;
    private int ahead = 1;

    /** The next chunks there are in memory; what goes one by one in them is asked about together. */
    private void ahead(Order l, ArrayDeque<Open> open) {
        List<Long> chunks = new ArrayList<>(AHEAD);
        while (l.n > 0 && chunks.size() < ahead) { long c = l.next(); if (g.loaded(c)) chunks.add(c); }
        ahead = Math.min(AHEAD, 2 * ahead);
        List<Write> next = new ArrayList<>();
        for (Open o : e.open(chunks)) { open.add(o); if ((o.alone || o.due.length < g.many()) && next.size() < NEXT) Collections.addAll(next, o.due); }
        if (!next.isEmpty()) g.next(next);
    }

    private void chunk(Open o) {
        if (o.alone || o.due.length < g.many()) { Set<Long> held = new HashSet<>(); for (int i = 0; i < o.due.length && !over; i++) one(o, i, held); return; }
        // to look through it and to ask the guards costs as much as the writing: there has to be time for that too
        if (!time.more(o.due.length, o.chunk)) { over = true; return; }
        together(o);
        if (last.all == 0) nothing.add(o.chunk);
        if (last.lefts > 0) rest.add(new Rest(o, last.left, last.lefts));
    }

    private void one(Open o, int i, Set<Long> held) {
        Write w = o.due[i];
        boolean lays = lays(w), block = block(w);
        Held hand = !lays ? null : o.hand[i] != null ? o.hand[i] : mine.get(w.piece());
        boolean lost = lays && hand == null && o.lost[i];
        // what was looked through ahead may have been taken since
        if (lays && hand == null && !lost && o.ahead != null) { hand = e.hand(w.piece()); lost = hand == null && e.never(w.piece()); }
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

    private void together(Open o) {
        // worked out ahead by a worker from what the laws know to stand there; else, or where the game has something else there, here and now
        // what it found to wait for may be there by now, and is looked for when there is nothing else
        Together t = o.ahead != null && !(o.ahead.waits && o.ahead.all == 0) && o.ahead.stands(g) ? o.ahead : new Together(o, g::plain, g::plain, null);
        boolean[] keeps = g.keep(t.ask);
        for (boolean k : keeps) if (k) { t = new Together(o, g::plain, g::plain, keeps); break; }
        waits |= t.waits;
        last = t;
        if (t.all == 0) return;
        lines.add(new Line.Wrotes(o.chunk, t.did, t.value));
        done += t.all;
        if (told != null) for (int i = 0; i < t.all; i++) told.accept(new Line.Wrote(t.did[i].key(), Write.How.DONE, t.value[i]));
        if (t.count > 0) g.put(o.chunk, t.count, t.at, t.to, t.whose);
        for (int i = 0; i < t.all; i++) g.did(t.did[i], t.value[i]);
    }
    private Together last;

    /**
     * What of a chunk's writes can be done at once, and what is then to be put where. Any thread. In small phases, each a method of its own: as one it was compiled anew seven times in the first five seconds of a city, for each new branch that a
     * wave met, on the cores the server needs then.
     */
    static final class Together {
        private final Open o;
        private final Places places = new Places();
        /** For each place: what stands there by now, and did at first; whether it is not for this way; whether what comes there waits; whose the last change was. */
        private final int[] now, was;
        private final boolean[] alone, waiting;
        private final long[] by;
        /** For each write its place, and whether the guards are to be asked about it. */
        private final int[] of;
        private final boolean[] asked;
        final List<Write> ask;
        /** By their numbers, what is left to be done one by one. */
        final int[] left;
        int lefts;
        /** What is done, and with which block. */
        Write[] did;
        Held[] value;
        int all;
        /** The places that are another block then, what stands there, and whose doing each is. */
        int count;
        int[] at, to;
        long[] whose;
        boolean waits;
        /** What is taken here and may be laid here too, from the first that asks on. */
        private Map<Write.Piece, Held> taken;
        private final Map<Integer, Held> plain = new HashMap<>();
        private Held same = Held.NOTHING;

        /**
         * @param stands the code of what is plain at a place, else below nought
         * @param may    whether a block is plain that is laid
         * @param keeps  what the guards have said to {@link #ask}; null: they have not been asked
         */
        Together(Open o, java.util.function.LongToIntFunction stands, java.util.function.IntPredicate may, boolean[] keeps) {
            int n = o.due.length;
            this.o = o;
            now = new int[n]; was = new int[n]; alone = new boolean[n]; waiting = new boolean[n]; by = new long[n]; of = new int[n]; asked = new boolean[n]; left = new int[n]; did = new Write[n]; value = new Held[n];
            ask = new ArrayList<>(n);
            for (int i = 0; i < n; i++) place(i, stands, may);
            if (keeps != null) for (int i = 0, k = 0; i < n; i++) if (asked[i] && keeps[k++]) alone[of[i]] = true;
            for (int i = 0; i < n; i++) if (!waiting[of[i]]) { if (alone[of[i]]) left[lefts++] = i; else if (lays(o.due[i])) laid(i); else gone(i); }
            ends();
        }

        private void place(int i, java.util.function.LongToIntFunction stands, java.util.function.IntPredicate may) {
            Write w = o.due[i];
            int had = places.count, p = of[i] = places.of(At.in(w.at()));
            if (p == had) { was[p] = now[p] = stands.applyAsInt(w.at()); alone[p] = now[p] < 0; }
            if (!alone[p]) alone[p] = !goes(w, i, may);
            if (asked[i] = !alone[p] && block(w)) ask.add(w);
        }

        /** Whether that write alone could go with the many. */
        private boolean goes(Write w, int i, java.util.function.IntPredicate may) {
            if (w.what() == Write.What.DROP) return false;
            boolean bare = o.hand[i] == null || o.hand[i].holds() == null;
            if (w.what() == Write.What.BITS) return bare && !o.lost[i];
            if (w.tick() <= o.found || o.gone(w)) return false;
            return w.what() != Write.What.LAY || bare && !o.lost[i] && may.test(w.code());
        }

        private void gone(int i) {
            Write w = o.due[i];
            int p = of[i];
            // the game has something else there and nobody said so: that is told one by one
            if (now[p] != w.code()) { alone[p] = true; left[lefts++] = i; return; }
            Held v = plain(now[p]);
            if (taken != null && w.what() == Write.What.TAKE) taken.put(w.piece(), v);
            now[p] = 0;
            by[p] = w.deed();
            did(w, v);
        }

        private void laid(int i) {
            Write w = o.due[i];
            int p = of[i];
            Held v = hand(i);
            if (v == null) { waiting[p] = waits = true; return; }
            if (w.what() == Write.What.LAY) {
                if (now[p] != 0) { alone[p] = true; left[lefts++] = i; return; }
                v = plain(w.code());
                now[p] = w.code();
                by[p] = w.deed();
            }
            did(w, v);
        }

        /** Null: it has not been taken yet. */
        private Held hand(int i) {
            if (o.hand[i] != null) return o.hand[i];
            Write.Piece p = o.due[i].piece();
            // it breaks as it goes
            if (all > 0 && did[all - 1].what() == Write.What.TAKE && did[all - 1].piece().equals(p)) return value[all - 1];
            if (At.chunk(p.at()) != o.chunk) return null;
            if (taken == null) { taken = new HashMap<>(); for (int q = 0; q < all; q++) if (did[q].what() == Write.What.TAKE) taken.put(did[q].piece(), value[q]); }
            return taken.get(p);
        }

        private Held plain(int code) { return same.code() == code ? same : (same = plain.computeIfAbsent(code, c -> new Held(c, null))); }
        private void did(Write w, Held v) { did[all] = w; value[all++] = v; }

        private void ends() {
            if (all < did.length) { did = Arrays.copyOf(did, all); value = Arrays.copyOf(value, all); }
            at = new int[places.count]; to = new int[places.count]; whose = new long[places.count];
            for (int p = 0; p < places.count; p++) if (now[p] != was[p]) { at[count] = places.in[p]; to[count] = now[p]; whose[count++] = by[p]; }
        }

        /** Whether there stands in the game what this was worked out from. */
        boolean stands(Game g) { for (int p = 0; p < places.count; p++) if (!alone[p] && g.plain(At.out(o.chunk, places.in[p])) != was[p]) return false; return true; }
    }
}
