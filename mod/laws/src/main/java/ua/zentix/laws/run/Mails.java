package ua.zentix.laws.run;

import ua.zentix.laws.core.At;
import ua.zentix.laws.core.Loose;
import ua.zentix.laws.core.Laws.*;
import ua.zentix.laws.core.Bytes;
import ua.zentix.laws.core.Write.Piece;
import ua.zentix.laws.seam.Front;

import java.io.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** What is on its way from one step to the next, and what is kept of a place. Each is written as its number and then its parts in order. */
final class Mails {
    private Mails() {}
    /** Its middle lies in that ball; with no radius, the ball's in it. */
    static boolean in(long at, double x, double y, double z, double r) {
        if (r == 0) return At.x(at) == Math.floor(x) && At.y(at) == Math.floor(y) && At.z(at) == Math.floor(z);
        double a = At.x(at) + .5 - x, b = At.y(at) + .5 - y, c = At.z(at) + .5 - z;
        return a * a + b * b + c * c <= r * r;
    }
    private static long[] in(long at) { return new long[]{At.chunk(at)}; }
    static long[] chunks(long... at) { return Arrays.stream(at).map(At::chunk).distinct().sorted().toArray(); }

    /** So many kg of a substance go off. {@code given}: by a deed that said so; else it is a store of the world's. */
    record Burst(long deed, long at, String substance, double kg, boolean given) implements Mail {
        public long[] chunks() { return in(at); }
        public void write(DataOutput o) throws IOException { o.writeByte(0); o.writeLong(deed); o.writeLong(at); o.writeUTF(substance); o.writeDouble(kg); o.writeBoolean(given); }
    }
    /**
     * A charge lies there as it goes off, and takes what it touches ({@link Digs}): the tick before its {@link Burst}, whose front then finds the hole.
     *
     * @param way   the face it lies on is that of the block this way from it, in the order of the faces; -1: it lies on nothing but the ground under it
     * @param deep  m it has gone into that face; what of it comes out again is a {@link Burst} of its own
     * @param reach blocks within which it may take anything
     */
    record Lain(long deed, long at, String substance, double kg, byte way, double deep, int reach, boolean given) implements Mail {
        public long[] chunks() {
            List<Long> l = new ArrayList<>();
            for (int x = At.x(at) - reach >> 4; x <= At.x(at) + reach >> 4; x++) for (int z = At.z(at) - reach >> 4; z <= At.z(at) + reach >> 4; z++) l.add(At.chunk(x, z));
            return l.stream().sorted().mapToLong(c -> c).toArray();
        }
        public void write(DataOutput o) throws IOException { o.writeByte(17); o.writeLong(deed); o.writeLong(at); o.writeUTF(substance); o.writeDouble(kg); o.writeByte(way); o.writeDouble(deep); o.writeInt(reach); o.writeBoolean(given); }
    }
    /**
     * A burst comes to one building: what its front brings to each face that is open, at the tick at which it first gets there, and what the gas behind it is made of. {@code from}, {@code since}: where and in which tick it went off; {@code gas}: whether its gas is this building's affair ({@link ua.zentix.laws.seam.Struck#LINK}).
     * {@code peak} to {@code share}: {@link Front.Brings}, in this order, five numbers a face.
     */
    record Blow(long deed, long from, long since, String substance, double kg, boolean gas, long[] at, byte[] face, float[] brings, long[] chunks) implements Mail {
        static final int OF = 5;
        Blow(long deed, long from, long since, String substance, double kg, boolean gas, long[] at, byte[] face, float[] brings) { this(deed, from, since, substance, kg, gas, at, face, brings, Mails.chunks(at)); }
        public void write(DataOutput o) throws IOException { o.writeByte(1); o.writeLong(deed); o.writeLong(from); o.writeLong(since); o.writeUTF(substance); o.writeDouble(kg); o.writeBoolean(gas); o.writeInt(at.length); for (int k = 0; k < at.length; k++) { o.writeLong(at[k]); o.writeByte(face[k]); for (int q = 0; q < OF; q++) o.writeFloat(brings[OF * k + q]); } }
        static Blow read(DataInput i) throws IOException {
            long d = i.readLong(), from = i.readLong(), since = i.readLong();
            String s = i.readUTF();
            double kg = i.readDouble();
            boolean gas = i.readBoolean();
            int n = i.readInt();
            long[] at = new long[n]; byte[] f = new byte[n]; float[] b = new float[OF * n];
            for (int k = 0; k < n; k++) { at[k] = i.readLong(); f[k] = i.readByte(); for (int q = 0; q < OF; q++) b[OF * k + q] = i.readFloat(); }
            return new Blow(d, from, since, s, kg, gas, at, f, b);
        }
    }
    /** In this tick something goes of a building that was answered for before ({@link Awake#goes}). */
    record Goes(long deed, long[] chunks) implements Mail {
        public void write(DataOutput o) throws IOException { o.writeByte(7); o.writeLong(deed); Bytes.longs(o, chunks); }
    }
    /** A piece in flight: where it is, counted from the block it was, and how fast, blocks and blocks a tick. {@code hard}: it hits what it meets; what fell with its building has done that there already. */
    record Fly(long deed, Piece piece, int code, long mg, double x, double y, double z, double vx, double vy, double vz, boolean hard) implements Mail {
        public long[] chunks() { return in(cell()); }
        double speed() { return Math.sqrt(vx * vx + vy * vy + vz * vz); }
        long cell() { return At.of(At.x(piece.at()) + (int) Math.floor(x), At.y(piece.at()) + (int) Math.floor(y), At.z(piece.at()) + (int) Math.floor(z)); }
        public void write(DataOutput o) throws IOException { o.writeByte(2); o.writeLong(deed); piece.write(o); o.writeInt(code); o.writeLong(mg); o.writeDouble(x); o.writeDouble(y); o.writeDouble(z); o.writeDouble(vx); o.writeDouble(vy); o.writeDouble(vz); o.writeBoolean(hard); }
    }
    /** A piece has met something: it is at {@code f}'s place and would lie down at {@code place}, beside {@code hit}, whose face {@code face} it came to. */
    record Lies(Fly f, long place, long hit, byte face) implements Mail {
        public long deed() { return f.deed; }
        public long[] chunks() { return Mails.chunks(place, hit); }
        public void write(DataOutput o) throws IOException { o.writeByte(3); f.write(o); o.writeLong(place); o.writeLong(hit); o.writeByte(face); }
    }
    enum How { /** as a block, or beside or as an item if it cannot */ LIES, /** as an item */ ITEM, /** in bits */ BITS }
    /** A piece that was flown outside has come to its end there. {@code as}: the block it is now: turned, or what is left of it. */
    record Landed(Loose piece, long place, How how, int as) implements Mail {
        public long deed() { return piece.deed(); }
        public long[] chunks() { return in(place); }
        public void write(DataOutput o) throws IOException { o.writeByte(8); piece.write(o); o.writeLong(place); o.writeByte(how.ordinal()); o.writeInt(as); }
    }
    /** What is flown outside has struck that face, Pa and N·s, with that speed, blocks a tick. */
    record Knock(long deed, long at, byte face, double peak, double push, double speed) implements Mail {
        public long[] chunks() { return in(at); }
        public void write(DataOutput o) throws IOException { o.writeByte(9); o.writeLong(deed); o.writeLong(at); o.writeByte(face); o.writeDouble(peak); o.writeDouble(push); o.writeDouble(speed); }
    }
    /**
     * These blocks go whatever holds them: a charge that touches them has dug or crushed them, or a front has torn them off.
     *
     * @param code what stood there when that was worked out: if it is something else by now it stays; 0: whatever it is
     * @param way  how fast each leaves, blocks a tick, three numbers a block
     * @param bits nothing is left of it but bits
     * @param given somebody outside has said it
     * @param body  {@link Loose#body}
     */
    record Dug(long deed, long[] at, int[] code, float[] way, boolean[] bits, boolean given, long body) implements Mail {
        Dug(long deed, long[] at, int[] code, float[] way, boolean[] bits, boolean given) { this(deed, at, code, way, bits, given, 0); }
        public long[] chunks() { return Mails.chunks(at); }
        double speed() { double v = 0; for (int k = 0; k < at.length; k++) if (!bits[k]) v = Math.max(v, Math.sqrt(way[3 * k] * way[3 * k] + way[3 * k + 1] * way[3 * k + 1] + way[3 * k + 2] * way[3 * k + 2])); return v; }
        public void write(DataOutput o) throws IOException {
            o.writeByte(10); o.writeLong(deed); o.writeBoolean(given); o.writeLong(body); o.writeInt(at.length);
            for (int k = 0; k < at.length; k++) { o.writeLong(at[k]); o.writeInt(code[k]); o.writeBoolean(bits[k]); if (!bits[k]) for (int q = 0; q < 3; q++) o.writeFloat(way[3 * k + q]); }
        }
        static Dug read(DataInput i) throws IOException {
            long d = i.readLong();
            boolean given = i.readBoolean();
            long body = i.readLong();
            int n = i.readInt();
            long[] at = new long[n]; int[] c = new int[n]; float[] w = new float[3 * n]; boolean[] b = new boolean[n];
            for (int k = 0; k < n; k++) { at[k] = i.readLong(); c[k] = i.readInt(); b[k] = i.readBoolean(); if (!b[k]) for (int q = 0; q < 3; q++) w[3 * k + q] = i.readFloat(); }
            return new Dug(d, at, c, w, b, given, body);
        }
    }
    /** What of a charge in the ground does not come out where it went in, kg: {@code in} of it bursts at {@code at}, in a cave, and is told of; the ground takes the rest. In the tick of its burst, so that it is called off with it. */
    record Stays(long deed, long at, String substance, double left, double in) implements Mail {
        public long[] chunks() { return Mails.chunks(at); }
        public void write(DataOutput o) throws IOException { o.writeByte(18); o.writeLong(deed); o.writeLong(at); o.writeUTF(substance); o.writeDouble(left); o.writeDouble(in); }
    }
    /** Loose matter is looked at: round places that have opened, or the blocks there themselves; {@code wx}, {@code wz}: the way that has been cleared for one, to its foot; both 0: straight down. {@code back}: it has flown and lies no lower for it, so it is laid at its foot. */
    record Slips(long deed, long[] at, boolean opened, boolean back, boolean cleared, int wx, int wz) implements Mail {
        Slips(long deed, long[] at, boolean opened, boolean back) { this(deed, at, opened, back, false, 0, 0); }
        /** All it may write in: whatever else comes there in that tick is answered with it. */
        public long[] chunks() {
            Set<Long> l = new TreeSet<>();
            for (long a : at) for (int x = -Slides.WIDE; x <= Slides.WIDE; x += 2 * Slides.WIDE) for (int z = -Slides.WIDE; z <= Slides.WIDE; z += 2 * Slides.WIDE) l.add(At.chunk(At.of(At.x(a) + x, 0, At.z(a) + z)));
            return l.stream().mapToLong(c -> c).toArray();
        }
        public void write(DataOutput o) throws IOException { o.writeByte(16); o.writeLong(deed); Bytes.longs(o, at); o.writeBoolean(opened); o.writeBoolean(back); o.writeBoolean(cleared); o.writeByte(wx); o.writeByte(wz); }
    }
    /** So much push, N·s, on all that stands in a ball, shared by the faces that are turned to it; with no radius, on the block its middle is in. {@code lasts}: s over which it comes, 0: all at once. */
    record Shove(long deed, double x, double y, double z, double r, double px, double py, double pz, double lasts) implements Mail {
        public long[] chunks() {
            int a = (int) Math.floor(x - r) >> 4, b = (int) Math.floor(x + r) >> 4, c = (int) Math.floor(z - r) >> 4, d = (int) Math.floor(z + r) >> 4, n = 0;
            long[] l = new long[(b - a + 1) * (d - c + 1)];
            for (int i = a; i <= b; i++) for (int k = c; k <= d; k++) l[n++] = At.chunk(i, k);
            Arrays.sort(l);
            return l;
        }
        public void write(DataOutput o) throws IOException { o.writeByte(11); o.writeLong(deed); for (double v : new double[]{x, y, z, r, px, py, pz, lasts}) o.writeDouble(v); }
    }
    /** In this ball, or at the block its middle is in, every number named here is so many times what it is. */
    record Ruled(long deed, double x, double y, double z, double r, java.util.TreeMap<String, Double> times) implements Mail {
        public long[] chunks() { return new Shove(deed, x, y, z, r, 0, 0, 0, 0).chunks(); }
        boolean holds(long at) { return Mails.in(at, x, y, z, r); }
        public void write(DataOutput o) throws IOException { o.writeByte(13); o.writeLong(deed); for (double v : new double[]{x, y, z, r}) o.writeDouble(v); o.writeInt(times.size()); for (var e : times.entrySet()) { o.writeUTF(e.getKey()); o.writeDouble(e.getValue()); } }
        static Ruled read(DataInput i) throws IOException { long d = i.readLong(); double x = i.readDouble(), y = i.readDouble(), z = i.readDouble(), r = i.readDouble(); var t = new java.util.TreeMap<String, Double>(); for (int n = i.readInt(); n > 0; n--) t.put(i.readUTF(), i.readDouble()); return new Ruled(d, x, y, z, r, t); }
    }
    /** What holds in that ball has changed in this tick by that deed: who stands there in that chunk is asked whether he still bears what he has to. */
    record Judge(long deed, long chunk, double x, double y, double z, double r) implements Mail {
        public long[] chunks() { return new long[]{chunk}; }
        public void write(DataOutput o) throws IOException { o.writeByte(14); o.writeLong(deed); o.writeLong(chunk); for (double v : new double[]{x, y, z, r}) o.writeDouble(v); }
    }
    /** What lies loose in that ball and is made of that is taken away, at most so many mg. */
    record Sweep(long deed, double x, double y, double z, double r, String substance, long mg) implements Mail {
        public long[] chunks() { return new Shove(deed, x, y, z, r, 0, 0, 0, 0).chunks(); }
        public void write(DataOutput o) throws IOException { o.writeByte(15); o.writeLong(deed); for (double v : new double[]{x, y, z, r}) o.writeDouble(v); o.writeUTF(substance); o.writeLong(mg); }
    }
    /** Somebody has changed blocks in this box himself, in this very tick: what hung on those that are gone is judged in his name. Both corners are in it. */
    record Touched(long deed, long from, long to) implements Mail {
        public long[] chunks() {
            int n = 0, a = At.x(from) >> 4, b = At.x(to) >> 4, c = At.z(from) >> 4, d = At.z(to) >> 4;
            long[] l = new long[(b - a + 1) * (d - c + 1)];
            for (int i = a; i <= b; i++) for (int k = c; k <= d; k++) l[n++] = At.chunk(i, k);
            Arrays.sort(l);
            return l;
        }
        public void write(DataOutput o) throws IOException { o.writeByte(12); o.writeLong(deed); o.writeLong(from); o.writeLong(to); }
    }
    /** What lies there since the tick before: does it still lie on something? */
    record Rest(long deed, long at) implements Mail {
        public long[] chunks() { return Mails.chunks(at, At.of(At.x(at), At.y(at) - 1, At.z(at))); }
        public void write(DataOutput o) throws IOException { o.writeByte(4); o.writeLong(deed); o.writeLong(at); }
    }
    /** Something there is lit. */
    record Light(long deed, long at) implements Mail {
        public long[] chunks() { return in(at); }
        public void write(DataOutput o) throws IOException { o.writeByte(5); o.writeLong(deed); o.writeLong(at); }
    }
    /** A slow step of the fire there ends. */
    record Bell(long deed, long at) implements Mail {
        public long[] chunks() { return in(at); }
        public void write(DataOutput o) throws IOException { o.writeByte(6); o.writeLong(deed); o.writeLong(at); }
    }

    static Mail mail(DataInput i) throws IOException {
        return switch (i.readByte()) {
            case 0 -> new Burst(i.readLong(), i.readLong(), i.readUTF(), i.readDouble(), i.readBoolean());
            case 1 -> Blow.read(i);
            case 7 -> new Goes(i.readLong(), Bytes.longs(i));
            case 10 -> Dug.read(i);
            case 16 -> new Slips(i.readLong(), Bytes.longs(i), i.readBoolean(), i.readBoolean(), i.readBoolean(), i.readByte(), i.readByte());
            case 18 -> new Stays(i.readLong(), i.readLong(), i.readUTF(), i.readDouble(), i.readDouble());
            case 17 -> new Lain(i.readLong(), i.readLong(), i.readUTF(), i.readDouble(), i.readByte(), i.readDouble(), i.readInt(), i.readBoolean());
            case 13 -> Ruled.read(i);
            case 14 -> new Judge(i.readLong(), i.readLong(), i.readDouble(), i.readDouble(), i.readDouble(), i.readDouble());
            case 15 -> new Sweep(i.readLong(), i.readDouble(), i.readDouble(), i.readDouble(), i.readDouble(), i.readUTF(), i.readLong());
            case 12 -> new Touched(i.readLong(), i.readLong(), i.readLong());
            case 11 -> new Shove(i.readLong(), i.readDouble(), i.readDouble(), i.readDouble(), i.readDouble(), i.readDouble(), i.readDouble(), i.readDouble(), i.readDouble());
            case 8 -> new Landed(Loose.read(i), i.readLong(), How.values()[i.readByte()], i.readInt());
            case 9 -> new Knock(i.readLong(), i.readLong(), i.readByte(), i.readDouble(), i.readDouble(), i.readDouble());
            case 2 -> new Fly(i.readLong(), Piece.read(i), i.readInt(), i.readLong(), i.readDouble(), i.readDouble(), i.readDouble(), i.readDouble(), i.readDouble(), i.readDouble(), i.readBoolean());
            case 3 -> new Lies((Fly) mail(i), i.readLong(), i.readLong(), i.readByte());
            case 4 -> new Rest(i.readLong(), i.readLong());
            case 5 -> new Light(i.readLong(), i.readLong());
            case 6 -> new Bell(i.readLong(), i.readLong());
            default -> throw new IOException("mail of a later version");
        };
    }

    /**
     * A building that was shaken lately: how it was found, and when each block goes or has gone, as far as it is known: 0 if it stands. What an answer says for later ticks is kept here till then. Until it sleeps what it bore as found
     * counts as its strength.
     *
     * @param by  whose doing it is that a block goes
     * @param way how fast a block leaves, blocks a tick, three numbers a block
     * @param one it goes as a part of one body, which has the number of the first block ({@link Loose#body})
     */
    record Awake(long deed, long[] at, int[] code, long[] goes, long[] by, float[] way, boolean[] one, long until, long[] chunks) implements Kept {
        Awake(long deed, long[] at, int[] code, long[] goes, long[] by, float[] way, boolean[] one, long until) { this(deed, at, code, goes, by, way, one, until, Mails.chunks(at)); }
        boolean goes(long tick) { for (long g : goes) if (g == tick) return true; return false; }
        /** The next tick after that one in which something goes; 0: none. */
        long next(long tick) { long n = 0; for (long g : goes) if (g > tick && (n == 0 || g < n)) n = g; return n; }
        public void write(DataOutput o) throws IOException { o.writeByte(0); o.writeLong(deed); o.writeLong(until); o.writeInt(at.length); for (int k = 0; k < at.length; k++) { o.writeLong(at[k]); o.writeInt(code[k]); o.writeLong(goes[k]); if (goes[k] == 0) continue; o.writeLong(by[k]); for (int q = 0; q < 3; q++) o.writeFloat(way[3 * k + q]); o.writeBoolean(one[k]); } }
    }
    /** A block that burns: worked up to {@code since}, {@code burnt} mg of it gone; its step ends at {@code bell}. */
    record Fire(long deed, long at, long since, int age, long burnt, long bell) implements Kept {
        public long until() { return Long.MAX_VALUE; }
        public long[] chunks() { return in(at); }
        public void write(DataOutput o) throws IOException { o.writeByte(1); o.writeLong(deed); o.writeLong(at); o.writeLong(since); o.writeInt(age); o.writeLong(burnt); o.writeLong(bell); }
    }

    /** Loose matter is on its way down to the foot of that column, until then. */
    record Pours(long deed, long at, long until) implements Kept {
        public long[] chunks() { return in(at); }
        public void write(DataOutput o) throws IOException { o.writeByte(2); o.writeLong(deed); o.writeLong(at); o.writeLong(until); }
    }

    static Kept kept(DataInput i) throws IOException {
        byte of = i.readByte();
        if (of == 2) return new Pours(i.readLong(), i.readLong(), i.readLong());
        if (of == 1) return new Fire(i.readLong(), i.readLong(), i.readLong(), i.readInt(), i.readLong(), i.readLong());
        long d = i.readLong(), u = i.readLong();
        int n = i.readInt();
        long[] at = new long[n], g = new long[n], by = new long[n]; int[] c = new int[n]; float[] w = new float[3 * n]; boolean[] one = new boolean[n];
        for (int k = 0; k < n; k++) { at[k] = i.readLong(); c[k] = i.readInt(); g[k] = i.readLong(); if (g[k] == 0) continue; by[k] = i.readLong(); for (int q = 0; q < 3; q++) w[3 * k + q] = i.readFloat(); one[k] = i.readBoolean(); }
        return new Awake(d, at, c, g, by, w, one, u);
    }
}
