package ua.zentix.laws.core;

import java.io.*;
import java.util.*;

/**
 * What was done to chunks that concern us since they were last saved, so that an older copy of one can be brought forward. Each save begins a new span; which span the copy on the disk belongs to is told by its own time of saving.
 * A time nobody here knows means that somebody changed it without us. The game saves a chunk's blocks and what lies about there apart, each in its own time, so each has spans of its own. Any thread: the game reads chunks beside its own.
 */
public final class Unsaved {
    /** A block that stands there since, or one that broke there and dropped what it drops; and where it stood before it was taken, and whether only what was in it is left. */
    public record Op(long at, Held value, long from, boolean bits) {
        public Op(long at, Held value) { this(at, value, at, false); }
    }
    /** How to bring a chunk forward: from this, or if null from what is on the disk. */
    public record Forward(Line.Whole whole, List<Op> ops) {}
    private record Span(long time, Line.Whole whole, List<Op> ops) {}

    private static final class Spans {
        final Map<Long, List<Span>> of = new HashMap<>();

        /** What an older copy needs stays until a newer one is known to be on the disk: the game may still be writing it. */
        void land(long chunk, long saved, Line.Whole whole) { List<Span> l = of.computeIfAbsent(chunk, x -> new ArrayList<>()); if (whole != null || l.isEmpty() || l.getLast().time != saved) l.add(new Span(saved, whole, new ArrayList<>())); }
        /** What we knew of it is of no use: it begins with that save. */
        void found(long chunk, long saved) { of.put(chunk, new ArrayList<>(List.of(new Span(saved, null, new ArrayList<>())))); }
        void next(long chunk, long time) { List<Span> l = of.computeIfAbsent(chunk, x -> new ArrayList<>()); if (l.isEmpty() || l.getLast().time != time) l.add(new Span(time, null, new ArrayList<>())); }
        void op(long saved, Op o) { of.computeIfAbsent(At.chunk(o.at), c -> new ArrayList<>(List.of(new Span(saved, null, new ArrayList<>())))).getLast().ops.add(o); }
        void saved(long chunk, long time) { List<Span> l = of.get(chunk); if (l != null && l.stream().anyMatch(s -> s.time == time)) while (l.getFirst().time != time) l.removeFirst(); }
        /** Of land that was only saved there is nothing to bring forward, whichever of its copies is on the disk. */
        void tidy(Set<Long> but) { of.entrySet().removeIf(e -> !but.contains(e.getKey()) && e.getValue().stream().allMatch(s -> s.whole == null && s.ops.isEmpty())); }

        Forward forward(long chunk, long time) {
            List<Span> l = of.get(chunk);
            if (l == null) return null;
            for (int k = l.size() - 1; k >= 0; k--) if (l.get(k).time == time) {
                // the last time all of it was written down is the nearest to now
                Line.Whole whole = null;
                List<Op> ops = new ArrayList<>();
                for (Span s : l.subList(k, l.size())) { if (s.whole != null) { whole = s.whole; ops.clear(); } ops.addAll(s.ops); }
                return new Forward(whole, ops);
            }
            return null;
        }

        /** As it is at this moment; the bytes may be made later and by another thread. */
        Bytes.Writes write() {
            Map<Long, List<Span>> now = new HashMap<>();
            of.forEach((c, l) -> now.put(c, l.stream().map(s -> new Span(s.time, s.whole, List.copyOf(s.ops))).toList()));
            return o -> {
                o.writeInt(now.size());
                for (var e : now.entrySet()) {
                    o.writeLong(e.getKey());
                    o.writeInt(e.getValue().size());
                    for (Span s : e.getValue()) {
                        o.writeLong(s.time);
                        byte[] b = s.whole == null ? null : s.whole.bytes();
                        o.writeInt(b == null ? -1 : b.length);
                        if (b != null) o.write(b);
                        o.writeInt(s.ops.size());
                        for (Op p : s.ops) { o.writeLong(p.at); p.value.write(o); o.writeLong(p.from); o.writeBoolean(p.bits); }
                    }
                }
            };
        }

        void read(DataInput i) throws IOException {
            for (int n = i.readInt(); n > 0; n--) {
                List<Span> l = new ArrayList<>();
                of.put(i.readLong(), l);
                for (int k = i.readInt(); k > 0; k--) {
                    long t = i.readLong();
                    int w = i.readInt();
                    byte[] whole = w < 0 ? null : new byte[w];
                    if (w > 0) i.readFully(whole);
                    List<Op> ops = new ArrayList<>();
                    for (int m = i.readInt(); m > 0; m--) ops.add(new Op(i.readLong(), Held.read(i), i.readLong(), i.readBoolean()));
                    l.add(new Span(t, whole == null ? null : () -> whole, ops));
                }
            }
        }
    }
    private final Spans blocks = new Spans(), things = new Spans();
    /** Of land that was there while something was under way, and that we may never have touched: which saves of it are the game's with us. */
    private final Map<Long, Set<Long>> with = new HashMap<>();

    synchronized void hear(Line line) {
        switch (line) {
            case Line.Land(long c, long saved, Line.Whole whole, Ground g) -> { if (g != null) blocks.land(c, saved, whole); }
            case Line.Set(long at, int was, Held now, long saved) -> blocks.op(saved, new Op(at, now));
            case Line.Wrote(Write.Key k, Write.How how, Held v) -> {
                boolean bits = k.what() == Write.What.BITS, lays = k.what() == Write.What.LAY || k.what() == Write.What.DROP || bits;
                // a block in bits leaves nothing that is counted, but what was in it lies there
                if (bits && v.holds() == null) return;
                if (how == Write.How.DONE && k.what() != Write.What.DROP && !bits) blocks.op(0, new Op(k.at(), lays ? v : Held.NOTHING));
                else if (how != Write.How.EMPTY && lays) things.op(0, new Op(k.at(), v, k.piece().at(), bits));
            }
            case Line.Found(long c, long saved, long opened) -> {
                blocks.found(c, saved);
                with.remove(c);
                // what broke out of it may stand there again with all it held
                things.of.values().forEach(l -> l.forEach(s -> s.ops.removeIf(o -> At.chunk(o.from) == c)));
            }
            case Line.Rests r -> with.clear();
            case Line.Present(long c, boolean is, long saved) -> { if (is) with.computeIfAbsent(c, x -> new HashSet<>()).add(saved); }
            case Line.Saving(long c, long time, boolean t) -> (t ? things : blocks).next(c, time);
            default -> {}
        }
    }

    /** The game has that save on the disk: what was before it is not needed any more. */
    public synchronized void saved(long chunk, long time, boolean things) { (things ? this.things : blocks).saved(chunk, time); }

    /** With nothing under way: lets go of what is saved and has not been touched since. */
    synchronized void tidy(Set<Long> owed) { blocks.tidy(owed); things.tidy(owed); with.keySet().retainAll(owed); }

    public synchronized boolean concerns(long chunk) { return blocks.of.containsKey(chunk); }
    /** Whether that save was made without us: of land we have something to say about, or that was there when something began. */
    public synchronized boolean strange(long chunk, long time) {
        if (concerns(chunk)) return blocks.forward(chunk, time) == null;
        Set<Long> s = with.get(chunk);
        return s != null && !s.contains(time);
    }
    /** Whether anything of ours may lie about there that the save does not know of. */
    public synchronized boolean lies(long chunk) { return things.of.containsKey(chunk); }

    /** Null: nothing is known of a copy saved at that time. */
    public synchronized Forward forward(long chunk, long time) { return blocks.forward(chunk, time); }
    /** What has dropped there since that copy of what lies about was saved; null: nothing is known of it. */
    public synchronized List<Op> dropped(long chunk, long time) { Forward f = things.forward(chunk, time); return f == null ? null : f.ops; }

    /** What is remembered of a chunk, in words: each copy and how much came after it, blocks and then things. */
    public synchronized String of(long chunk) {
        StringBuilder b = new StringBuilder();
        for (Spans s : List.of(blocks, things)) { b.append(s == blocks ? "blocks" : " things"); for (Span p : s.of.getOrDefault(chunk, List.of())) b.append(' ').append(p.time).append(p.whole == null ? "+" : "w+").append(p.ops.size()); }
        return b.toString();
    }

    public synchronized Set<Long> chunks() { Set<Long> s = new HashSet<>(blocks.of.keySet()); s.addAll(things.of.keySet()); return s; }

    synchronized Bytes.Writes write() { 
        Bytes.Writes b = blocks.write(), t = things.write();
        Map<Long, Set<Long>> w = new HashMap<>();
        with.forEach((c, s) -> w.put(c, Set.copyOf(s)));
        return o -> {
            b.to(o);
            t.to(o);
            o.writeInt(w.size());
            for (var e : w.entrySet()) { o.writeLong(e.getKey()); o.writeInt(e.getValue().size()); for (long s : e.getValue()) o.writeLong(s); }
        };
    }
    synchronized void read(DataInput i) throws IOException {
        blocks.read(i);
        things.read(i);
        for (int n = i.readInt(); n > 0; n--) { Set<Long> s = new HashSet<>(); with.put(i.readLong(), s); for (int k = i.readInt(); k > 0; k--) s.add(i.readLong()); }
    }
}
