package ua.zentix.laws.core;

import java.io.*;
import java.util.*;

/** What is to be written into the game and is not yet, among it the debts of land that is not in memory; what the writer holds in its hand meanwhile; and the pieces that were never to be had. */
final class Due {
    enum Has { WAITS, HAND, LOST }

    private final Map<Long, TreeSet<Write>> by = new HashMap<>();
    private final Map<Write.Key, Write> keys = new HashMap<>();
    /** What was taken, with its contents. */
    final Map<Write.Piece, Long> hand = new TreeMap<>();
    private final Map<Write.Piece, Long> lost = new TreeMap<>();
    /** When the log is played again: written before the step that asks for it has been worked again. */
    private final Map<Write.Key, Early> before = new HashMap<>();

    /** How a write went, and in which tick. */
    record Early(Write.How how, long tick) {}

    /** @return how it was written already, when the log is played again */
    Early add(Write w) {
        Early e = before.remove(w.key());
        if (e != null) return e;
        if (keys.put(w.key(), w) != null) throw new IllegalStateException("written twice: " + w);
        by.computeIfAbsent(At.chunk(w.at()), c -> new TreeSet<>()).add(w);
        return null;
    }

    /** @return the write, or null if nobody has asked for it yet */
    Write wrote(Line.Wrote l, long now) {
        Write.Key k = l.key();
        Write w = keys.remove(k);
        if (k.what() != Write.What.TAKE) hand.remove(l.piece());
        else if (l.how() == Write.How.DONE) hand.put(l.piece(), l.value());
        else lost.put(l.piece(), now);
        if (w == null) { before.put(k, new Early(l.how(), now)); return null; }
        by.computeIfPresent(At.chunk(w.at()), (c, t) -> { t.remove(w); return t.isEmpty() ? null : t; });
        return w;
    }

    Has has(Write.Piece p) { return hand.containsKey(p) ? Has.HAND : lost.containsKey(p) ? Has.LOST : Has.WAITS; }
    boolean lost(Write.Piece p, long tick) { return lost.getOrDefault(p, Long.MAX_VALUE) <= tick; }
    boolean isEmpty() { return keys.isEmpty(); }
    void forget() { lost.clear(); }
    long oldest(long chunk) { TreeSet<Write> l = by.get(chunk); return l == null ? Long.MAX_VALUE : l.first().tick(); }
    List<Write> all() { List<Write> l = new ArrayList<>(keys.values()); Collections.sort(l); return l; }

    void write(DataOutput o) throws IOException {
        o.writeInt(keys.size());
        for (Write w : all()) w.write(o);
        o.writeInt(hand.size());
        for (var e : hand.entrySet()) { e.getKey().write(o); o.writeLong(e.getValue()); }
        o.writeInt(lost.size());
        for (var e : lost.entrySet()) { e.getKey().write(o); o.writeLong(e.getValue()); }
        o.writeInt(before.size());
        for (var e : before.entrySet()) { Write.Key k = e.getKey(); o.writeLong(k.tick()); o.writeLong(k.at()); o.writeByte(k.what().ordinal()); o.writeByte(e.getValue().how.ordinal()); o.writeLong(e.getValue().tick); }
    }

    void read(DataInput i) throws IOException {
        for (int n = i.readInt(); n > 0; n--) add(Write.read(i));
        for (int n = i.readInt(); n > 0; n--) hand.put(Write.Piece.read(i), i.readLong());
        for (int n = i.readInt(); n > 0; n--) lost.put(Write.Piece.read(i), i.readLong());
        for (int n = i.readInt(); n > 0; n--) before.put(new Write.Key(i.readLong(), i.readLong(), Write.What.values()[i.readByte()]), new Early(Write.How.values()[i.readByte()], i.readLong()));
    }
}
