package ua.zentix.laws.core;

import java.io.*;
import java.util.*;

/** The account: what each holder has got by each deed. Whole numbers, so that order cannot matter; what one gives another gets in the same call. Not for two threads at once. */
public final class Books {
    private static final int SIZE = Holder.values().length * Holder.KINDS;
    private final Map<Long, long[]> of = new TreeMap<>();

    void move(long deed, Holder from, Holder to, int kind, long amount) {
        if (amount == 0) return;
        long[] b = of.computeIfAbsent(deed, d -> new long[SIZE]);
        int f = from.ordinal() * Holder.KINDS + kind, t = to.ordinal() * Holder.KINDS + kind;
        b[f] = Math.subtractExact(b[f], amount);
        b[t] = Math.addExact(b[t], amount);
    }

    /** What a holder has got by all deeds together. */
    public long has(Holder h, int kind) { return of.values().stream().mapToLong(b -> b[h.ordinal() * Holder.KINDS + kind]).reduce(0, Math::addExact); }

    public long has(long deed, Holder h, int kind) { long[] b = of.get(deed); return b == null ? 0 : b[h.ordinal() * Holder.KINDS + kind]; }

    /** What is over goes into one sum under nought. */
    void close(Set<Long> but) {
        long[] past = of.computeIfAbsent(0L, d -> new long[SIZE]);
        of.entrySet().removeIf(e -> { if (e.getKey() == 0 || but.contains(e.getKey())) return false; for (int k = 0; k < SIZE; k++) past[k] = Math.addExact(past[k], e.getValue()[k]); return true; });
    }

    public int deeds() { return of.size(); }

    Bytes.Writes write() {
        Map<Long, long[]> now = new TreeMap<>();
        of.forEach((d, b) -> now.put(d, b.clone()));
        return o -> {
            o.writeInt(now.size());
            for (var e : now.entrySet()) { o.writeLong(e.getKey()); for (long v : e.getValue()) o.writeLong(v); }
        };
    }

    void read(DataInput i) throws IOException {
        for (int n = i.readInt(); n > 0; n--) { long[] b = new long[SIZE]; of.put(i.readLong(), b); for (int k = 0; k < SIZE; k++) b[k] = i.readLong(); }
    }

    @Override public String toString() {
        StringBuilder s = new StringBuilder();
        for (Holder h : Holder.values()) { s.append(h); for (int k = 0; k < Holder.KINDS; k++) s.append(' ').append(has(h, k)); s.append("; "); }
        return s.toString();
    }
}
