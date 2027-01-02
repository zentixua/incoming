package ua.zentix.laws.core;

import java.io.*;
import java.util.*;

/**
 * What is to be written into the game and is not yet, among it the debts of land that is not in memory; what the writer holds in its hand meanwhile; and the pieces that were never to be had.
 * It lies by chunk, for so it is written: a city has millions of writes due at once, and nothing here may go through all of them in a tick.
 */
final class Due {
    enum Has { WAITS, HAND, LOST }

    /** What is due in one chunk, in order. What is done goes from the front as a rule, and what comes comes at the end. */
    private static final class Pile {
        private Write[] of = new Write[4];
        private int from, to;
        /** Its place among all. */
        private int slot;
        /** Is another one whenever anything came or went, and for what it was then it was looked through ahead. */
        private int state;
        private Writer.Open ahead;
        /** All that is due there waits for pieces that are not taken yet: nobody need look at it before one of them is. */
        private boolean sleeps;
        /** However much is due there, none of it goes at once. */
        private boolean alone;

        int size() { return to - from; }
        Write get(int i) { return of[from + i]; }
        Write[] list() { return Arrays.copyOfRange(of, from, to); }

        /** @return its number, or below nought */
        int find(Write.Key k) {
            int a = from, b = to - 1;
            while (a <= b) { int m = a + b >>> 1, c = of[m].compareTo(k); if (c == 0) return m - from; if (c < 0) a = m + 1; else b = m - 1; }
            return -1 - (a - from);
        }
        /** False: it is there already. */
        boolean add(Write w) {
            int i = size() == 0 || of[to - 1].compareTo(w) < 0 ? size() : -1 - find(w.key());
            if (i < 0) return false;
            if (to == of.length) { Write[] n = size() > of.length / 2 ? new Write[2 * of.length] : of; System.arraycopy(of, from, n, 0, size()); to -= from; from = 0; Arrays.fill(n, to, n.length, null); of = n; }
            System.arraycopy(of, from + i, of, from + i + 1, size() - i);
            of[from + i] = w;
            to++;
            return true;
        }
        Write remove(int i) {
            Write w = of[from + i];
            if (i == 0) of[from++] = null; else { System.arraycopy(of, from + i + 1, of, from + i, size() - i - 1); of[--to] = null; }
            return w;
        }
        /** Keeps those alone. */
        void only(java.util.function.Predicate<Write> stays) { int n = from; for (int i = from; i < to; i++) if (stays.test(of[i])) of[n++] = of[i]; Arrays.fill(of, n, to, null); to = n; }
    }

    private final Map<Long, Pile> by = new HashMap<>();
    /** How much is due of each deed. */
    private final Map<Long, Integer> of = new HashMap<>();
    private void counts(long deed, int n) { writes += n; of.merge(deed, n, (a, b) -> a + b == 0 ? null : a + b); }
    /** All of them side by side: the writer goes through these in each tick, and from pile to pile that is a way through all of memory. */
    private long[] chunk = new long[16], since = new long[16];
    private int[] count = new int[16];
    private Pile[] pile = new Pile[16];
    private int piles, writes;

    private Pile pile(long c) {
        return by.computeIfAbsent(c, k -> {
            if (piles == pile.length) { chunk = Arrays.copyOf(chunk, 2 * piles); since = Arrays.copyOf(since, 2 * piles); count = Arrays.copyOf(count, 2 * piles); pile = Arrays.copyOf(pile, 2 * piles); }
            Pile p = new Pile();
            chunk[piles] = c;
            pile[p.slot = piles++] = p;
            return p;
        });
    }
    /** After anything was put into it or taken away. */
    private void changed(long c, Pile p) {
        p.state++;
        p.ahead = null;
        p.sleeps = p.alone = false;
        if (p.size() > 0) { since[p.slot] = p.get(0).tick(); count[p.slot] = p.size(); return; }
        by.remove(c);
        int last = --piles;
        chunk[p.slot] = chunk[last]; since[p.slot] = since[last]; count[p.slot] = count[last]; (pile[p.slot] = pile[last]).slot = p.slot;
        pile[last] = null;
    }

    /** By the chunk a piece is to be taken out of, those that sleep until then. */
    private final Map<Long, Set<Long>> wait = new HashMap<>();
    private void wakes(long taken) { Set<Long> l = wait.remove(taken); if (l != null) for (long c : l) { Pile p = by.get(c); if (p != null && (p.sleeps || p.alone)) changed(c, p); } }

    /** Nothing of it goes at once: either all of it waits, or there is something to be done one by one. Until anything changes there, or one of the pieces it waits for is taken. */
    void sleep(long c) {
        Pile p = by.get(c);
        if (p == null) return;
        Set<Long> on = new HashSet<>(), held = new HashSet<>();
        boolean waits = true;
        for (int i = 0; i < p.size(); i++) {
            Write w = p.get(i);
            if (held.contains(w.at())) continue;
            if (w.what() == Write.What.TAKE || w.what() == Write.What.CLEAR || hand(w.piece()) != null || never(w.piece())) { waits = false; continue; }
            held.add(w.at());
            on.add(At.chunk(w.piece().at()));
        }
        p.sleeps = waits;
        p.alone = !waits;
        if (waits) since[p.slot] = Long.MAX_VALUE; else count[p.slot] = 0;
        for (long o : on) wait.computeIfAbsent(o, k -> new HashSet<>()).add(c);
    }
    boolean alone(long c) { Pile p = by.get(c); return p != null && p.alone; }

    /** What was taken, with its contents, by the chunk it was taken out of. */
    private final Map<Long, Map<Write.Piece, Held>> hands = new HashMap<>();
    private final Map<Write.Piece, Long> lost = new HashMap<>();
    /** When the log is played again: written before the step that asks for it has been worked again. */
    private final Map<Write.Key, Early> before = new HashMap<>();

    /** How a write went, and in which tick. */
    record Early(Write.How how, long tick) {}

    /** Another step of the same tick has answered for one of these: the laws are at fault, and it is known before anything is in the account. */
    void fits(Map<Long, List<Write>> by) {
        by.forEach((c, l) -> {
            for (int i = 1; i < l.size(); i++) if (l.get(i - 1).compareTo(l.get(i)) == 0) throw new IllegalStateException("written twice: " + l.get(i));
            Pile p = this.by.get(c);
            // as a rule all that is there is of ticks before
            if (p != null && p.of[p.to - 1].compareTo(l.getFirst()) >= 0) for (Write w : l) if (p.find(w.key()) >= 0) throw new IllegalStateException("written twice: " + w);
        });
    }

    /** All of one chunk, in order, where nothing is known of them yet. False: they are to be added one by one. */
    boolean add(List<Write> l) {
        if (!before.isEmpty()) return false;
        Pile p = pile(At.chunk(l.getFirst().at()));
        if (p.size() > 0 && p.of[p.to - 1].compareTo(l.getFirst()) >= 0) return false;
        int n = 0;
        for (int i = 0; i < l.size(); i++) { p.add(l.get(i)); n++; if (i + 1 == l.size() || l.get(i + 1).deed() != l.get(i).deed()) { counts(l.get(i).deed(), n); n = 0; } }
        changed(At.chunk(l.getFirst().at()), p);
        return true;
    }

    /** @return how it was written already, when the log is played again */
    Early add(Write w) {
        Early e = before.isEmpty() ? null : before.remove(w.key());
        if (e != null) return e;
        Pile p = pile(At.chunk(w.at()));
        if (!p.add(w)) throw new IllegalStateException("written twice: " + w);
        changed(At.chunk(w.at()), p);
        counts(w.deed(), 1);
        return null;
    }

    private void takes(Write.Piece p, Held v) { long c = At.chunk(p.at()); hands.computeIfAbsent(c, k -> new HashMap<>()).put(p, v); wakes(c); }
    private void loses(Write.Piece p, long now) { lost.put(p, now); wakes(At.chunk(p.at())); }
    private void gives(Write.Piece p) { long c = At.chunk(p.at()); Map<Write.Piece, Held> h = hands.get(c); if (h != null && h.remove(p) != null && h.isEmpty()) hands.remove(c); }

    /** @return the write, or null if nobody has asked for it yet */
    Write wrote(Line.Wrote l, long now) {
        if (l.key().what() != Write.What.TAKE) gives(l.key().piece());
        else if (l.how() == Write.How.DONE) takes(l.key().piece(), l.value());
        else loses(l.key().piece(), now);
        long c = At.chunk(l.key().at());
        Pile p = by.get(c);
        int i = p == null ? -1 : p.find(l.key());
        if (i < 0) { before.put(l.key(), new Early(l.how(), now)); return null; }
        Write w = p.remove(i);
        counts(w.deed(), -1);
        changed(c, p);
        return w;
    }

    /** All of them done, in the order in which they are due. */
    void wrote(Line.Wrotes l, long now) {
        Write[] of = l.of();
        Map<Write.Piece, Held> here = hands.getOrDefault(l.chunk(), new HashMap<>());
        for (int i = 0; i < of.length; i++) {
            Write w = of[i];
            if (w.what() == Write.What.CLEAR) continue;
            if (w.what() == Write.What.TAKE) {
                // it breaks as it goes: it never comes into the hand
                if (i + 1 < of.length && of[i + 1].what() == Write.What.BITS && of[i + 1].piece().equals(w.piece())) i++; else here.put(w.piece(), l.value()[i]);
            } else if (At.chunk(w.piece().at()) == l.chunk()) here.remove(w.piece()); else gives(w.piece());
        }
        if (here.isEmpty()) hands.remove(l.chunk()); else { hands.put(l.chunk(), here); wakes(l.chunk()); }
        Pile p = by.get(l.chunk());
        int k = 0, n = of.length;
        if (p != null) {
            int to = p.from, run = 0;
            long deed = 0;
            for (int i = p.from; i < p.to; i++) {
                Write w = p.of[i];
                int c = 1;
                while (k < n && (c = w == of[k] ? 0 : w.compareTo(of[k])) > 0) before.put(of[k++].key(), new Early(Write.How.DONE, now));
                if (k == n || c != 0) { p.of[to++] = w; continue; }
                k++;
                if (run > 0 && w.deed() != deed) { counts(deed, -run); run = 0; }
                deed = w.deed();
                run++;
            }
            if (run > 0) counts(deed, -run);
            Arrays.fill(p.of, to, p.to, null);
            p.to = to;
            changed(l.chunk(), p);
        }
        while (k < n) before.put(of[k++].key(), new Early(Write.How.DONE, now));
    }

    Has has(Write.Piece p) { return hand(p) != null ? Has.HAND : lost.containsKey(p) ? Has.LOST : Has.WAITS; }
    /** Null: it is not in the hand. */
    Held hand(Write.Piece p) { Map<Write.Piece, Held> h = hands.get(At.chunk(p.at())); return h == null ? null : h.get(p); }
    boolean never(Write.Piece p) { return !lost.isEmpty() && lost.containsKey(p); }
    boolean lost(Write.Piece p, long tick) { return lost.getOrDefault(p, Long.MAX_VALUE) <= tick; }
    boolean any(java.util.function.LongPredicate land) { for (long c : by.keySet()) if (land.test(c)) return true; return false; }
    Set<Long> chunks() { return Set.copyOf(by.keySet()); }
    /** Chunks with something due: since when, and how much. */
    void owed(Writer.Order to) { to.take(chunk, since, count, piles); }
    /** Below nought: there is nothing. */
    int state(long chunk) { Pile p = by.get(chunk); return p == null ? -1 : p.state; }
    int size(long chunk) { Pile p = by.get(chunk); return p == null ? 0 : p.size(); }
    Writer.Open ahead(long chunk) { Pile p = by.get(chunk); return p == null ? null : p.ahead; }
    /** The game has changed something there. */
    void stale(long chunk) { Pile p = by.get(chunk); if (p != null) { p.state++; p.ahead = null; } }
    void ahead(long chunk, int state, Writer.Open o) { Pile p = by.get(chunk); if (p != null && p.state == state) p.ahead = o; }
    /** In order. */
    List<Write> of(long chunk) { return Arrays.asList(all(chunk)); }
    Write[] all(long chunk) { Pile p = by.get(chunk); return p == null ? new Write[0] : p.list(); }
    boolean isEmpty() { return by.isEmpty(); }
    /** What is in the hand out of that chunk is not to be had any more. */
    List<Write.Piece> lose(long chunk, long now) {
        // somewhere one of them is thought to be at hand
        for (int i = 0; i < piles; i++) { pile[i].state++; pile[i].ahead = null; }
        Map<Write.Piece, Held> h = hands.remove(chunk); if (h == null) return List.of(); List<Write.Piece> l = h.keySet().stream().sorted().toList(); for (Write.Piece p : l) loses(p, now); return l;
    }
    /** What was to be taken out of that chunk up to that tick, and is no more. */
    List<Write> spared(long chunk, long to) { List<Write> l = of(chunk).stream().filter(w -> spares(w, to)).toList(); for (Write w : l) spare(w, to); return l; }
    static boolean spares(Write w, long to) { return w.tick() <= to && (w.what() == Write.What.TAKE || w.what() == Write.What.CLEAR); }
    void spare(Write w, long now) { loses(w.piece(), now); long c = At.chunk(w.at()); Pile p = by.get(c); int i = p == null ? -1 : p.find(w.key()); if (i >= 0) { p.remove(i); counts(w.deed(), -1); changed(c, p); } }
    /** What was never to be had and nobody waits for any more. */
    void forget() {
        // a few are no burden, and to know them for sure takes a way through all that is due
        if (lost.isEmpty() || writes > 1 << 16) return;
        Set<Write.Piece> of = new HashSet<>(); for (Pile p : by.values()) for (int i = 0; i < p.size(); i++) of.add(p.get(i).piece()); lost.keySet().retainAll(of);
    }
    /** Whether something is to be written to each of them. */
    boolean holds(Set<Long> chunks) { return by.keySet().containsAll(chunks); }
    Set<Long> deeds() { return new HashSet<>(of.keySet()); }
    long oldest(long chunk) { Pile p = by.get(chunk); return p == null ? Long.MAX_VALUE : p.get(0).tick(); }

    /** As it is at this moment; it is put in order by whoever makes the bytes. */
    Bytes.Writes write() {
        List<Write[]> due = new ArrayList<>(by.size());
        for (Pile p : by.values()) due.add(p.list());
        List<Map<Write.Piece, Held>> h = new ArrayList<>(hands.size());
        for (var m : hands.values()) h.add(new HashMap<>(m));
        Map<Write.Piece, Long> g = new HashMap<>(lost);
        Map<Write.Key, Early> b = new HashMap<>(before);
        return o -> {
            List<Write> l = new ArrayList<>();
            for (Write[] p : due) Collections.addAll(l, p);
            Collections.sort(l);
            o.writeInt(l.size());
            for (Write w : l) w.write(o);
            TreeMap<Write.Piece, Held> had = new TreeMap<>();
            h.forEach(had::putAll);
            o.writeInt(had.size());
            for (var e : had.entrySet()) { e.getKey().write(o); e.getValue().write(o); }
            o.writeInt(g.size());
            for (var e : new TreeMap<>(g).entrySet()) { e.getKey().write(o); o.writeLong(e.getValue()); }
            o.writeInt(b.size());
            for (var e : b.entrySet()) { e.getKey().write(o); o.writeByte(e.getValue().how.ordinal()); o.writeLong(e.getValue().tick); }
        };
    }

    void read(DataInput i) throws IOException {
        for (int n = i.readInt(); n > 0; n--) add(Write.read(i));
        for (int n = i.readInt(); n > 0; n--) takes(Write.Piece.read(i), Held.read(i));
        for (int n = i.readInt(); n > 0; n--) lost.put(Write.Piece.read(i), i.readLong());
        for (int n = i.readInt(); n > 0; n--) before.put(Write.Key.read(i), new Early(Write.How.values()[i.readByte()], i.readLong()));
    }
}
