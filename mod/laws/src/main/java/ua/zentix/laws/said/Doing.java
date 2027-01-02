package ua.zentix.laws.said;

import ua.zentix.laws.core.Bytes;
import ua.zentix.laws.v1.*;

import java.io.*;
import java.util.*;

/** One deed that was given and may still be spoken of. What is in it changes on the world's thread alone. */
final class Doing implements Deed {
    private final Voice of;
    final UUID id;
    final long number;
    final Cause cause;
    volatile Values.G gift;
    /** The tick in which it comes; 0: the world has not heard of it yet. Below 0 it waits for the body that carries it, which is not in memory: so many ticks are left, and one more. */
    volatile long due;
    volatile boolean over;
    /** A force at work whose body has gone out of memory: so many ticks of its time are over. */
    volatile long spent;
    /** Blocks that stand where it pushes, as they were last counted. */
    int stand;
    /** Endless, and the world has been closed since: it is there, and does nothing until it is said again. */
    volatile boolean asleep;
    boolean pushes() { double[] q = gift.push(); return q[0] != 0 || q[1] != 0 || q[2] != 0; }
    boolean lasts() { return gift.over() != 0; }
    /** The first tick in which nothing more is given. */
    long until() { return Double.isInfinite(gift.over()) ? Long.MAX_VALUE : due + Math.max(1, Math.round(gift.over() * 20)); }
    /** It came, and was not called off before. */
    volatile boolean came;
    /** The block its middle was in when the engine last heard of it. */
    long at;
    /** Blocks it has gone through or crushes where it touches them: they go a tick before it. */
    volatile long[] bored = {};
    /** The face it lies on as it bursts ({@link ua.zentix.laws.run.Run#lies}), and m it has gone into that. */
    volatile int way = -1;
    volatile double deep;

    Doing(Voice of, UUID id, Values.G gift, long due) { if (gift.at().frame() == null) at = Voice.block(gift.at().x(), gift.at().y(), gift.at().z()); this.of = of; this.id = id; this.number = number(id); this.cause = gift.by(); this.gift = gift; this.due = due; }

    /** The engine knows a deed by this. Nought is nobody's. */
    static long number(UUID id) {
        long v = (id.getMostSignificantBits() ^ Long.rotateLeft(id.getLeastSignificantBits(), 32)) * 0x9E3779B97F4A7C15L;
        return (v ^ v >>> 31) == 0 ? 1 : v ^ v >>> 31;
    }

    @Override public UUID id() { return id; }
    @Override public Cause cause() { return cause; }
    @Override public double moved(String what) { return !came ? 0 : what.equals("heat") ? gift.heat() : gift.put().getOrDefault(what, 0.); }
    @Override public void change(Gift to) { of.change(this, to); }
    @Override public void change(Rule to) { throw new IllegalArgumentException("a gift cannot become a rule"); }
    @Override public void end() { of.end(this); }
    @Override public String toString() { return "deed " + id + " of " + cause.mod(); }

    // ---- as it is kept ----

    byte[] bytes() { return bytes(id, due, spent, gift, way, deep, bored); }
    static byte[] bytes(UUID id, long due, long spent, Values.G g) { return bytes(id, due, spent, g, -1, 0); }
    private static byte[] bytes(UUID id, long due, long spent, Values.G g, int way, double deep, long... bored) {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (DataOutputStream o = new DataOutputStream(b)) {
            o.writeByte(1);
            id(o, id);
            o.writeLong(due);
            cause(o, g.by());
            Place p = g.at();
            o.writeUTF(p.world());
            o.writeBoolean(p.frame() != null);
            if (p.frame() != null) id(o, p.frame());
            for (double v : new double[]{p.x(), p.y(), p.z(), g.radius(), g.heat(), g.light(), g.push()[0], g.push()[1], g.push()[2], g.over()}) o.writeDouble(v);
            o.writeShort(g.put().size());
            for (var e : g.put().entrySet()) { o.writeUTF(e.getKey()); o.writeDouble(e.getValue()); }
            Bytes.longs(o, bored);
            o.writeLong(spent);
            o.writeByte(way);
            o.writeDouble(deep);
        } catch (IOException e) { throw new UncheckedIOException(e); }
        return b.toByteArray();
    }

    /** Null: a later version wrote it. */
    static Doing read(Voice of, byte[] said) {
        try (DataInputStream i = new DataInputStream(new ByteArrayInputStream(said))) {
            if (i.readByte() != 1) return null;
            UUID id = id(i);
            long due = i.readLong();
            Cause c = cause(i);
            String world = i.readUTF();
            UUID frame = i.readBoolean() ? id(i) : null;
            Place p = Place.of(world, frame, i.readDouble(), i.readDouble(), i.readDouble());
            double r = i.readDouble(), heat = i.readDouble(), light = i.readDouble();
            double[] push = {i.readDouble(), i.readDouble(), i.readDouble()};
            double over = i.readDouble();
            Map<String, Double> put = new TreeMap<>();
            for (int n = i.readShort(); n > 0; n--) put.put(i.readUTF(), i.readDouble());
            Doing d = new Doing(of, id, new Values.G(p, r, c, put, heat, light, push, over), due);
            d.bored = Bytes.longs(i);
            d.spent = i.readLong();
            if (i.available() > 0) { d.way = i.readByte(); d.deep = i.readDouble(); }
            return d;
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }
    static void cause(DataOutput o, Cause c) throws IOException {
        o.writeUTF(c.mod());
        id(o, c.id());
        o.writeBoolean(c.player() != null);
        if (c.player() != null) id(o, c.player());
        Set<String> spared = ((Values.C) c).spared();
        o.writeShort(spared.size());
        for (String s : spared) o.writeUTF(s);
    }
    static Cause cause(DataInput i) throws IOException {
        String mod = i.readUTF();
        Cause c = Cause.of(mod, id(i), i.readBoolean() ? id(i) : null);
        for (int n = i.readShort(); n > 0; n--) c = c.spares(i.readUTF());
        return c;
    }
    static void id(DataOutput o, UUID u) throws IOException { o.writeLong(u.getMostSignificantBits()); o.writeLong(u.getLeastSignificantBits()); }
    static UUID id(DataInput i) throws IOException { return new UUID(i.readLong(), i.readLong()); }
}
