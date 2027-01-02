package ua.zentix.laws.said;

import ua.zentix.laws.v1.*;

import java.io.*;
import java.util.*;

/** One rule that holds. What is in it changes on the world's thread alone. */
final class Ruling implements Deed {
    private final Voice of;
    final UUID id;
    final long number;
    final Cause cause;
    volatile Values.R rule;
    /** The tick from which its seconds count; 0: the world has not heard of it yet. */
    volatile long since;
    volatile boolean over;
    /** Chunks whose blocks have been asked since it holds so. */
    final Set<Long> judged = new HashSet<>();

    Ruling(Voice of, UUID id, Values.R rule, long since) { this.of = of; this.id = id; number = Doing.number(id); cause = rule.by(); this.rule = rule; this.since = since; }

    /** The first tick in which it does not hold any more. */
    long until() { return Double.isInfinite(rule.over()) ? Long.MAX_VALUE : since + Math.max(1, Math.round(rule.over() * 20)); }

    @Override public UUID id() { return id; }
    @Override public Cause cause() { return cause; }
    @Override public double moved(String what) { return 0; }
    @Override public void change(Gift to) { throw new IllegalArgumentException("a rule cannot become a gift"); }
    @Override public void change(Rule to) { of.change(this, to); }
    @Override public void end() { of.end(this); }
    @Override public String toString() { return "rule " + id + " of " + cause.mod(); }

    byte[] bytes() { return bytes(id, since, rule); }
    static byte[] bytes(UUID id, long since, Values.R r) {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (DataOutputStream o = new DataOutputStream(b)) {
            o.writeByte(2);
            Doing.id(o, id);
            o.writeLong(since);
            Doing.cause(o, r.by());
            o.writeUTF(r.at().world());
            for (double v : new double[]{r.at().x(), r.at().y(), r.at().z(), r.radius(), r.over()}) o.writeDouble(v);
            o.writeShort(r.times().size());
            for (var e : r.times().entrySet()) { o.writeUTF(e.getKey()); o.writeDouble(e.getValue()); }
            if (!r.plus().isEmpty()) o.writeShort(r.plus().size());
            for (var e : r.plus().entrySet()) { o.writeUTF(e.getKey()); for (double v : e.getValue()) o.writeDouble(v); }
        } catch (IOException e) { throw new UncheckedIOException(e); }
        return b.toByteArray();
    }
    /** Null: it is none. */
    static Ruling read(Voice of, byte[] said) {
        if (said.length == 0 || said[0] != 2) return null;
        try (DataInputStream i = new DataInputStream(new ByteArrayInputStream(said))) {
            i.readByte();
            UUID id = Doing.id(i);
            long since = i.readLong();
            Cause c = Doing.cause(i);
            Place p = Place.of(i.readUTF(), null, i.readDouble(), i.readDouble(), i.readDouble());
            double r = i.readDouble(), over = i.readDouble();
            Map<String, Double> times = new TreeMap<>();
            for (int n = i.readShort(); n > 0; n--) times.put(i.readUTF(), i.readDouble());
            Map<String, double[]> plus = new TreeMap<>();
            for (int n = i.available() > 0 ? i.readShort() : 0; n > 0; n--) plus.put(i.readUTF(), new double[]{i.readDouble(), i.readDouble(), i.readDouble()});
            return new Ruling(of, id, new Values.R(p, r, c, times, plus, false, over), since);
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }
}
