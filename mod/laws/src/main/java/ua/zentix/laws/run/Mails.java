package ua.zentix.laws.run;

import ua.zentix.laws.core.At;
import ua.zentix.laws.core.Places;
import ua.zentix.laws.core.Loose;
import ua.zentix.laws.core.Laws.*;
import ua.zentix.laws.core.Bytes;
import ua.zentix.laws.core.Write.Piece;
import ua.zentix.laws.seam.Front;

import java.io.*;
import java.util.Arrays;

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
    static long[] chunks(long... at) {
        // one after the other they mostly lie in the same
        long[] l = new long[at.length];
        int n = 0;
        for (long a : at) { long c = At.chunk(a); if (n == 0 || l[n - 1] != c) l[n++] = c; }
        return Arrays.stream(l, 0, n).distinct().sorted().toArray();
    }

    /** So many kg of a substance go off. {@code given}: by a deed that said so; else it is a store of the world's. */
    record Burst(long deed, long at, String substance, double kg, boolean given) implements Mail {
        public long[] chunks() { return in(at); }
        public void write(DataOutput o) throws IOException { o.writeByte(0); o.writeLong(deed); o.writeLong(at); o.writeUTF(substance); o.writeDouble(kg); o.writeBoolean(given); }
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
    /** These blocks are crushed where they are by a charge that touches them. */
    record Bored(long deed, long[] at) implements Mail {
        public long[] chunks() { return Mails.chunks(at); }
        public void write(DataOutput o) throws IOException { o.writeByte(10); o.writeLong(deed); Bytes.longs(o, at); }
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
    /**
     * In this ball, or at the block its middle is in, every number named here is so many times what it is. {@code plus}: and there is so much more of that, along three ways: "wind" m/s, "ground" m/s2, in this name since {@code since}, a tick, for {@code seconds}.
     */
    record Ruled(long deed, double x, double y, double z, double r, java.util.TreeMap<String, Double> times, java.util.TreeMap<String, double[]> plus, long since, double seconds) implements Mail {
        public long[] chunks() { return new Shove(deed, x, y, z, r, 0, 0, 0, 0).chunks(); }
        boolean holds(long at) { return Mails.in(at, x, y, z, r); }
        public void write(DataOutput o) throws IOException { o.writeByte(13); o.writeLong(deed); for (double v : new double[]{x, y, z, r}) o.writeDouble(v); o.writeInt(times.size()); for (var e : times.entrySet()) { o.writeUTF(e.getKey()); o.writeDouble(e.getValue()); } o.writeInt(plus.size()); for (var e : plus.entrySet()) { o.writeUTF(e.getKey()); for (double v : e.getValue()) o.writeDouble(v); } o.writeLong(since); o.writeDouble(seconds); }
        static Ruled read(DataInput i) throws IOException { long d = i.readLong(); double x = i.readDouble(), y = i.readDouble(), z = i.readDouble(), r = i.readDouble(); var t = new java.util.TreeMap<String, Double>(); for (int n = i.readInt(); n > 0; n--) t.put(i.readUTF(), i.readDouble()); var p = new java.util.TreeMap<String, double[]>(); for (int n = i.readInt(); n > 0; n--) p.put(i.readUTF(), new double[]{i.readDouble(), i.readDouble(), i.readDouble()}); return new Ruled(d, x, y, z, r, t, p, i.readLong(), i.readDouble()); }
    }
    /** The ground under that building goes to and fro: its strongest push as a share of weight along x (0) or z (4), how often a second, for how long. {@code at}: the blocks it stands on the ground with. */
    record Tremor(long deed, long[] at, double g, int way, double beat, double seconds) implements Mail {
        public long[] chunks() { return Mails.chunks(at); }
        public void write(DataOutput o) throws IOException { o.writeByte(20); o.writeLong(deed); Bytes.longs(o, at); o.writeDouble(g); o.writeByte(way); o.writeDouble(beat); o.writeDouble(seconds); }
    }
    /** A charge goes off shut in so deep in that ground and sends its shake through it, and nothing else: whoever gives it does the rest. TNT, kg; m. */
    record Heave(long deed, long at, double kg, double depth, ua.zentix.destruction.law.GroundShock.Medium in) implements Mail {
        public long[] chunks() { return in(at); }
        private static long[] in(long at) { return new long[]{At.chunk(at)}; }
        public void write(DataOutput o) throws IOException { o.writeByte(22); o.writeLong(deed); o.writeLong(at); o.writeDouble(kg); o.writeDouble(depth); o.writeByte(in.ordinal()); }
        ua.zentix.destruction.law.GroundShock.Source source() { return new ua.zentix.destruction.law.GroundShock.Source(kg, depth, in); }
    }
    /** These blocks of the land come off and fall. */
    record Shed(long deed, long[] at) implements Mail {
        public long[] chunks() { return Mails.chunks(at); }
        public void write(DataOutput o) throws IOException { o.writeByte(21); o.writeLong(deed); Bytes.longs(o, at); }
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
    /** These blocks have bent so far already by what came earlier, and hold the less for it ({@link ua.zentix.destruction.law.Cells#strain}). Of one chunk. */
    record Worn(long deed, long[] at, float[] share) implements Mail {
        public long[] chunks() { return in(at[0]); }
        public void write(DataOutput o) throws IOException { o.writeByte(23); o.writeLong(deed); Bytes.longs(o, at); for (float v : share) o.writeFloat(v); }
    }
    /** These blocks went without a burst: another law or somebody's hands took them. What hung on them is judged in that name. {@code slow}: they go one after another for minutes, as by a fire: a building that is awake knows what it has lost, and is asked for all of half a second together. */
    record Took(long deed, long[] at, boolean slow, long[] chunks) implements Mail {
        Took(long deed, long[] at, boolean slow) { this(deed, at, slow, Mails.chunks(at)); }
        public void write(DataOutput o) throws IOException { o.writeByte(16); o.writeLong(deed); Bytes.longs(o, at); o.writeBoolean(slow); }
    }
    /** These blocks have more to bear than before, or bear less: do they still? {@code fresh}: what has come to lie on them since anybody looked. */
    record Asks(long deed, long[] at, long[] fresh, long[] chunks) implements Mail {
        Asks(long deed, long[] at, long[] fresh) { this(deed, at, fresh, Mails.chunks(at)); }
        public void write(DataOutput o) throws IOException { o.writeByte(17); o.writeLong(deed); Bytes.longs(o, at); Bytes.longs(o, fresh); }
    }
    /** The building whose first block that is, awake until then, looks whether all of it that should stand does. Nobody's deed: nothing goes on for it. */
    record Look(long at, long until, long[] chunks) implements Mail {
        public long deed() { return 0; }
        public void write(DataOutput o) throws IOException { o.writeByte(19); o.writeLong(at); o.writeLong(until); Bytes.longs(o, chunks); }
    }
    /** So much of its strength each of these blocks has left, as long as it is that block. A rule ({@link ua.zentix.laws.core.Line.Rule}): one for all of a chunk. */
    record Weak(long deed, long[] at, int[] code, float[] left) implements Mail {
        public long[] chunks() { return Mails.chunks(at); }
        public void write(DataOutput o) throws IOException { o.writeByte(18); o.writeLong(deed); Bytes.longs(o, at); for (int k = 0; k < at.length; k++) { o.writeInt(code[k]); o.writeFloat(left[k]); } }
        static Weak read(DataInput i) throws IOException { long d = i.readLong(); long[] at = Bytes.longs(i); int[] c = new int[at.length]; float[] l = new float[at.length]; for (int k = 0; k < at.length; k++) { c[k] = i.readInt(); l[k] = i.readFloat(); } return new Weak(d, at, c, l); }
    }
    /** Does it still lie on something? {@code fresh}: it has come there in the tick before. */
    record Rest(long deed, long at, boolean fresh) implements Mail {
        public long[] chunks() { return Mails.chunks(at, At.of(At.x(at), At.y(at) - 1, At.z(at))); }
        public void write(DataOutput o) throws IOException { o.writeByte(4); o.writeLong(deed); o.writeLong(at); o.writeBoolean(fresh); }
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
            case 13 -> Ruled.read(i);
            case 14 -> new Judge(i.readLong(), i.readLong(), i.readDouble(), i.readDouble(), i.readDouble(), i.readDouble());
            case 22 -> new Heave(i.readLong(), i.readLong(), i.readDouble(), i.readDouble(), ua.zentix.destruction.law.GroundShock.Medium.values()[i.readByte()]);
            case 21 -> new Shed(i.readLong(), Bytes.longs(i));
            case 20 -> new Tremor(i.readLong(), Bytes.longs(i), i.readDouble(), i.readByte(), i.readDouble(), i.readDouble());
            case 15 -> new Sweep(i.readLong(), i.readDouble(), i.readDouble(), i.readDouble(), i.readDouble(), i.readUTF(), i.readLong());
            case 23 -> { long d = i.readLong(); long[] at = Bytes.longs(i); yield new Worn(d, at, floats(i, at.length)); }
            case 16 -> new Took(i.readLong(), Bytes.longs(i), i.readBoolean());
            case 17 -> new Asks(i.readLong(), Bytes.longs(i), Bytes.longs(i));
            case 18 -> Weak.read(i);
            case 19 -> new Look(i.readLong(), i.readLong(), Bytes.longs(i));
            case 12 -> new Touched(i.readLong(), i.readLong(), i.readLong());
            case 11 -> new Shove(i.readLong(), i.readDouble(), i.readDouble(), i.readDouble(), i.readDouble(), i.readDouble(), i.readDouble(), i.readDouble(), i.readDouble());
            case 10 -> new Bored(i.readLong(), Bytes.longs(i));
            case 8 -> new Landed(Loose.read(i), i.readLong(), How.values()[i.readByte()], i.readInt());
            case 9 -> new Knock(i.readLong(), i.readLong(), i.readByte(), i.readDouble(), i.readDouble(), i.readDouble());
            case 2 -> new Fly(i.readLong(), Piece.read(i), i.readInt(), i.readLong(), i.readDouble(), i.readDouble(), i.readDouble(), i.readDouble(), i.readDouble(), i.readDouble(), i.readBoolean());
            case 3 -> new Lies((Fly) mail(i), i.readLong(), i.readLong(), i.readByte());
            case 4 -> new Rest(i.readLong(), i.readLong(), i.readBoolean());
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
     * @param shaken something has come to it since it was found: a push, a load, a fire. Who takes a block out of it then takes a hold of it; out of one that was only looked at he takes what the game lets him
     * @param on  what lay on it as it was found, two numbers a block ({@link Loads})
     */
    record Awake(long deed, Places places, int[] code, long[] goes, long[] by, float[] way, float[] on, boolean shaken, long until, long[] chunks) implements Kept {
        Awake(long deed, Places places, int[] code, long[] goes, long[] by, float[] way, float[] on, boolean shaken, long until) { this(deed, places, code, goes, by, way, on, shaken, until, Mails.chunks(places.at())); }
        long[] at() { return places.at(); }
        @Override public void goes(Goes to) { for (int k = 0; k < goes.length; k++) if (goes[k] != 0) to.goes(by[k], places.at()[k], goes[k]); }
        boolean stands(int k, long tick) { return goes[k] == 0 || goes[k] >= tick; }
        boolean goes(long tick) { for (long g : goes) if (g == tick) return true; return false; }
        /** The next tick after that one in which something goes; 0: none. */
        long next(long tick) { long n = 0; for (long g : goes) if (g > tick && (n == 0 || g < n)) n = g; return n; }
        public void write(DataOutput o) throws IOException { o.writeByte(0); o.writeLong(deed); o.writeBoolean(shaken); o.writeLong(until); long[] at = at(); o.writeInt(at.length); for (int k = 0; k < at.length; k++) { o.writeLong(at[k]); o.writeInt(code[k]); o.writeLong(goes[k]); if (goes[k] == 0) continue; o.writeLong(by[k]); for (int q = 0; q < 3; q++) o.writeFloat(way[3 * k + q]); } int n = 0; for (int k = 0; k < at.length; k++) if (on[2 * k] != 0) n++; o.writeInt(n); for (int k = 0; k < at.length; k++) if (on[2 * k] != 0) { o.writeInt(k); o.writeFloat(on[2 * k]); o.writeFloat(on[2 * k + 1]); } }
    }
    /** A block that burns: worked up to {@code since}, {@code burnt} mg of it gone; its step ends at {@code bell}. */
    record Fire(long deed, long at, long since, int age, long burnt, long bell) implements Kept {
        public long until() { return Long.MAX_VALUE; }
        public long[] chunks() { return in(at); }
        public void write(DataOutput o) throws IOException { o.writeByte(1); o.writeLong(deed); o.writeLong(at); o.writeLong(since); o.writeInt(age); o.writeLong(burnt); o.writeLong(bell); }
    }

    /** What is known of {@link Worn} blocks of a chunk, for as long as the blow they are told for may be on its way. */
    record Bowed(long deed, long[] at, float[] share, long until) implements Kept {
        public long[] chunks() { return in(at[0]); }
        public void write(DataOutput o) throws IOException { o.writeByte(2); o.writeLong(deed); Bytes.longs(o, at); for (float v : share) o.writeFloat(v); o.writeLong(until); }
    }
    private static float[] floats(DataInput i, int n) throws IOException { float[] v = new float[n]; for (int k = 0; k < n; k++) v[k] = i.readFloat(); return v; }

    static Kept kept(DataInput i) throws IOException {
        int what = i.readByte();
        if (what == 2) { long d = i.readLong(); long[] at = Bytes.longs(i); return new Bowed(d, at, floats(i, at.length), i.readLong()); }
        if (what == 1) return new Fire(i.readLong(), i.readLong(), i.readLong(), i.readInt(), i.readLong(), i.readLong());
        long d = i.readLong();
        boolean shaken = i.readBoolean();
        long u = i.readLong();
        int n = i.readInt();
        long[] at = new long[n], g = new long[n], by = new long[n]; int[] c = new int[n]; float[] w = new float[3 * n];
        for (int k = 0; k < n; k++) { at[k] = i.readLong(); c[k] = i.readInt(); g[k] = i.readLong(); if (g[k] == 0) continue; by[k] = i.readLong(); for (int q = 0; q < 3; q++) w[3 * k + q] = i.readFloat(); }
        float[] on = new float[2 * n];
        for (int m = i.readInt(); m > 0; m--) { int k = i.readInt(); on[2 * k] = i.readFloat(); on[2 * k + 1] = i.readFloat(); }
        return new Awake(d, new Places(at), c, g, by, w, on, shaken, u);
    }
}
