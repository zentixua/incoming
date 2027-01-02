package ua.zentix.laws.core;

import java.io.*;
import java.util.*;

/**
 * What was done to chunks that concern us since they were last saved, so that an older copy of one can be brought forward. Each save begins a new span; which span the copy on the disk belongs to is told by its own time of saving.
 * A time nobody here knows means that somebody changed it without us.
 */
public final class Unsaved {
    /** A block that stands there since, or an item that lies there. */
    public record Op(long at, Held value, boolean item) {}
    /** How to bring a chunk forward: from this, or if null from what is on the disk. */
    public record Forward(byte[] whole, List<Op> ops) {}
    private record Span(long time, byte[] whole, List<Op> ops) {}

    private final Map<Long, List<Span>> of = new HashMap<>();

    void hear(Line line) {
        switch (line) {
            case Line.Land(long c, long saved, byte[] whole, Ground blocks) -> {
                if (blocks == null) return;
                // what an older copy needs stays until a newer one is known to be on the disk: the game may still be writing it
                List<Span> l = of.computeIfAbsent(c, x -> new ArrayList<>());
                if (whole != null || l.isEmpty() || l.getLast().time != saved) l.add(new Span(saved, whole, new ArrayList<>()));
            }
            case Line.Set(long at, int was, Held now, long saved) -> op(saved, new Op(at, now, false));
            case Line.Wrote(Write.Key k, Write.How how, Held v) -> {
                // what bits leave is the game's own doing, and told like all it does
                if (k.what() == Write.What.BITS) return;
                boolean lays = k.what() == Write.What.LAY || k.what() == Write.What.DROP;
                if (how == Write.How.DONE) op(0, new Op(k.at(), lays ? v : Held.NOTHING, k.what() == Write.What.DROP));
                else if (how != Write.How.EMPTY && lays) op(0, new Op(k.at(), v, true));
            }
            case Line.Saving(long c, long time) -> of.computeIfAbsent(c, x -> new ArrayList<>()).add(new Span(time, null, new ArrayList<>()));
            default -> {}
        }
    }

    private void op(long saved, Op o) { of.computeIfAbsent(At.chunk(o.at), c -> new ArrayList<>(List.of(new Span(saved, null, new ArrayList<>())))).getLast().ops.add(o); }

    /** The game has that save on the disk: what was before it is not needed any more. */
    public void saved(long chunk, long time) { List<Span> l = of.get(chunk); if (l != null && l.stream().anyMatch(s -> s.time == time)) while (l.getFirst().time != time) l.removeFirst(); }

    /** With nothing under way: lets go of what is saved and has not been touched since. */
    void tidy() { of.values().removeIf(l -> l.size() == 1 && l.getFirst().whole == null && l.getFirst().ops.isEmpty()); }

    public boolean concerns(long chunk) { return of.containsKey(chunk); }

    /** Null: nothing is known of a copy saved at that time. */
    public Forward forward(long chunk, long time) {
        List<Span> l = of.get(chunk);
        if (l == null) return null;
        for (int k = l.size() - 1; k >= 0; k--) if (l.get(k).time == time) {
            // the last time all of it was written down is the nearest to now
            byte[] whole = null;
            List<Op> ops = new ArrayList<>();
            for (Span s : l.subList(k, l.size())) { if (s.whole != null) { whole = s.whole; ops.clear(); } ops.addAll(s.ops); }
            return new Forward(whole, ops);
        }
        return null;
    }

    public Set<Long> chunks() { return of.keySet(); }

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
                    o.writeInt(s.whole == null ? -1 : s.whole.length);
                    if (s.whole != null) o.write(s.whole);
                    o.writeInt(s.ops.size());
                    for (Op p : s.ops) { o.writeLong(p.at); p.value.write(o); o.writeBoolean(p.item); }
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
                for (int m = i.readInt(); m > 0; m--) ops.add(new Op(i.readLong(), Held.read(i), i.readBoolean()));
                l.add(new Span(t, whole, ops));
            }
        }
    }
}
