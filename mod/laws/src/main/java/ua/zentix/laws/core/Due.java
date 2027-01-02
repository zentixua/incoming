package ua.zentix.laws.core;

import java.io.*;
import java.util.*;

/** What is to be written into the game and is not yet, among it the debts of land that is not in memory; what the writer holds in its hand meanwhile; and the pieces that were never to be had. */
final class Due {
    enum Has { WAITS, HAND, LOST }

    private final Map<Long, TreeSet<Write>> by = new HashMap<>();
    private final Map<Write.Key, Write> keys = new HashMap<>();
    /** What was taken, with its contents. */
    final Map<Write.Piece, Held> hand = new TreeMap<>();
    private final Map<Write.Piece, Long> lost = new TreeMap<>();
    /** When the log is played again: written before the step that asks for it has been worked again. */
    private final Map<Write.Key, Early> before = new HashMap<>();

    /** How a write went, and in which tick. */
    record Early(Write.How how, long tick) {}

    /** Another step of the same tick has answered for one of these: the laws are at fault, and it is known before anything is in the account. */
    void fits(List<Write> l) { for (Write w : l) if (keys.containsKey(w.key())) throw new IllegalStateException("written twice: " + w); }

    /** @return how it was written already, when the log is played again */
    Early add(Write w) {
        Early e = before.remove(w.key());
        if (e != null) return e;
        if (keys.put(w.key(), w) != null) throw new IllegalStateException("written twice: " + w);
        by.computeIfAbsent(At.chunk(w.at()), c -> new TreeSet<>()).add(w);
        added++;
        return null;
    }

    /** @return the write, or null if nobody has asked for it yet */
    Write wrote(Line.Wrote l, long now) {
        Write.Key k = l.key();
        Write w = keys.remove(k);
        if (k.what() != Write.What.TAKE) hand.remove(k.piece());
        else if (l.how() == Write.How.DONE) hand.put(k.piece(), l.value());
        else lost.put(k.piece(), now);
        if (w == null) { before.put(k, new Early(l.how(), now)); return null; }
        by.computeIfPresent(At.chunk(w.at()), (c, t) -> { t.remove(w); return t.isEmpty() ? null : t; });
        return w;
    }

    Has has(Write.Piece p) { return hand.containsKey(p) ? Has.HAND : lost.containsKey(p) ? Has.LOST : Has.WAITS; }
    boolean lost(Write.Piece p, long tick) { return lost.getOrDefault(p, Long.MAX_VALUE) <= tick; }
    Set<Long> chunks() { return Set.copyOf(by.keySet()); }
    boolean isEmpty() { return keys.isEmpty(); }
    /** What is in the hand out of that chunk is not to be had any more. */
    List<Write.Piece> lose(long chunk, long now) { List<Write.Piece> l = hand.keySet().stream().filter(p -> At.chunk(p.at()) == chunk).toList(); for (Write.Piece p : l) { hand.remove(p); lost.put(p, now); } return l; }
    /** What was to be taken out of that chunk up to that tick, and is no more. */
    List<Write> spared(long chunk, long to) { List<Write> l = by.getOrDefault(chunk, new TreeSet<>()).stream().filter(w -> spares(w, to)).toList(); for (Write w : l) spare(w, to); return l; }
    static boolean spares(Write w, long to) { return w.tick() <= to && (w.what() == Write.What.TAKE || w.what() == Write.What.CLEAR); }
    void spare(Write w, long now) { keys.remove(w.key()); lost.put(w.piece(), now); by.computeIfPresent(At.chunk(w.at()), (c, t) -> { t.remove(w); return t.isEmpty() ? null : t; }); }
    /** What was never to be had and nobody waits for any more. */
    void forget() { Set<Write.Piece> of = new TreeSet<>(); for (Write w : keys.values()) of.add(w.piece()); lost.keySet().retainAll(of); }
    /** Whether something is to be written to each of them. */
    boolean holds(Set<Long> chunks) { return by.keySet().containsAll(chunks); }
    /** Whose writes wait for chunks of that kind. */
    Set<Long> deeds(java.util.function.LongPredicate chunk) { Set<Long> s = new HashSet<>(); by.forEach((c, l) -> { if (chunk.test(c)) for (Write w : l) s.add(w.deed()); }); return s; }
    Set<Long> deeds() { Set<Long> s = new HashSet<>(); for (Write w : keys.values()) s.add(w.deed()); return s; }
    long oldest(long chunk) { TreeSet<Write> l = by.get(chunk); return l == null ? Long.MAX_VALUE : l.first().tick(); }
    List<Write> all() { List<Write> l = new ArrayList<>(keys.values()); Collections.sort(l); return l; }

    /** Some of what is due, in order, and how much had ever been added by then. */
    record Portion(List<Write> of, long added) {}
    private long added;

    /**
     * The next so many for these chunks, in order, after that portion; null: from the first. What is due elsewhere costs nothing, and what there is no time for costs nothing either. If anything was added meanwhile it is from the first
     * again: it may belong before what comes next, and two writes to one place go in their order.
     */
    Portion next(Collection<Long> chunks, Portion before, int most) {
        Write after = before == null || before.added != added ? null : before.of.getLast();
        PriorityQueue<Map.Entry<Write, Iterator<Write>>> first = new PriorityQueue<>(Map.Entry.comparingByKey());
        for (long c : chunks) {
            TreeSet<Write> t = by.get(c);
            Iterator<Write> i = t == null ? Collections.emptyIterator() : (after == null ? t : t.tailSet(after, false)).iterator();
            if (i.hasNext()) first.add(Map.entry(i.next(), i));
        }
        List<Write> l = new ArrayList<>();
        while (l.size() < most && !first.isEmpty()) {
            var e = first.poll();
            l.add(e.getKey());
            if (e.getValue().hasNext()) first.add(Map.entry(e.getValue().next(), e.getValue()));
        }
        return new Portion(l, added);
    }

    Bytes.Writes write() {
        List<Write> l = all();
        Map<Write.Piece, Held> h = new TreeMap<>(hand);
        Map<Write.Piece, Long> g = new TreeMap<>(lost);
        Map<Write.Key, Early> b = new HashMap<>(before);
        return o -> {
            o.writeInt(l.size());
            for (Write w : l) w.write(o);
            o.writeInt(h.size());
            for (var e : h.entrySet()) { e.getKey().write(o); e.getValue().write(o); }
            o.writeInt(g.size());
            for (var e : g.entrySet()) { e.getKey().write(o); o.writeLong(e.getValue()); }
            o.writeInt(b.size());
            for (var e : b.entrySet()) { e.getKey().write(o); o.writeByte(e.getValue().how.ordinal()); o.writeLong(e.getValue().tick); }
        };
    }

    void read(DataInput i) throws IOException {
        for (int n = i.readInt(); n > 0; n--) add(Write.read(i));
        for (int n = i.readInt(); n > 0; n--) hand.put(Write.Piece.read(i), Held.read(i));
        for (int n = i.readInt(); n > 0; n--) lost.put(Write.Piece.read(i), i.readLong());
        for (int n = i.readInt(); n > 0; n--) before.put(Write.Key.read(i), new Early(Write.How.values()[i.readByte()], i.readLong()));
    }
}
