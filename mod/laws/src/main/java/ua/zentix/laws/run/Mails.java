package ua.zentix.laws.run;

import ua.zentix.laws.core.At;
import ua.zentix.laws.core.Laws.*;
import ua.zentix.laws.core.Write.Piece;

import java.io.*;
import java.util.Arrays;

/** What is on its way from one step to the next, and what is kept of a place. Each is written as its number and then its parts in order. */
final class Mails {
    private Mails() {}
    private static long[] in(long at) { return new long[]{At.chunk(at)}; }
    static long[] chunks(long... at) { return Arrays.stream(at).map(At::chunk).distinct().sorted().toArray(); }

    /** So many kg of a substance go off. {@code given}: by a deed that said so; else it is a store of the world's. */
    record Burst(long deed, long at, String substance, double kg, boolean given) implements Mail {
        public long[] chunks() { return in(at); }
        public void write(DataOutput o) throws IOException { o.writeByte(0); o.writeLong(deed); o.writeLong(at); o.writeUTF(substance); o.writeDouble(kg); o.writeBoolean(given); }
    }
    /** What a front brings to the faces of one building, all of it at the moment it first gets there. {@code throwsAt}: no piece of it gets faster, blocks a tick. */
    record Blow(long deed, long[] at, byte[] face, float[] peak, float[] push, double throwsAt) implements Mail {
        public long[] chunks() { return Mails.chunks(at); }
        public void write(DataOutput o) throws IOException { o.writeByte(1); o.writeLong(deed); o.writeDouble(throwsAt); o.writeInt(at.length); for (int k = 0; k < at.length; k++) { o.writeLong(at[k]); o.writeByte(face[k]); o.writeFloat(peak[k]); o.writeFloat(push[k]); } }
    }
    /** A piece in flight: where it is, counted from the block it was, and how fast, blocks and blocks a tick. {@code hard}: it hits what it meets; what fell with its building has done that there already. */
    record Fly(long deed, Piece piece, int code, long mg, double x, double y, double z, double vx, double vy, double vz, boolean hard) implements Mail {
        public long[] chunks() { return in(cell()); }
        long cell() { return At.of(At.x(piece.at()) + (int) Math.floor(x), At.y(piece.at()) + (int) Math.floor(y), At.z(piece.at()) + (int) Math.floor(z)); }
        public void write(DataOutput o) throws IOException { o.writeByte(2); o.writeLong(deed); piece.write(o); o.writeInt(code); o.writeLong(mg); o.writeDouble(x); o.writeDouble(y); o.writeDouble(z); o.writeDouble(vx); o.writeDouble(vy); o.writeDouble(vz); o.writeBoolean(hard); }
    }
    /** A piece has met something: it is at {@code f}'s place and would lie down at {@code place}, beside {@code hit}, whose face {@code face} it came to. */
    record Lies(Fly f, long place, long hit, byte face) implements Mail {
        public long deed() { return f.deed; }
        public long[] chunks() { return Mails.chunks(place, hit); }
        public void write(DataOutput o) throws IOException { o.writeByte(3); f.write(o); o.writeLong(place); o.writeLong(hit); o.writeByte(face); }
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
            case 1 -> { long d = i.readLong(); double t = i.readDouble(); int n = i.readInt(); long[] at = new long[n]; byte[] f = new byte[n]; float[] p = new float[n], q = new float[n]; for (int k = 0; k < n; k++) { at[k] = i.readLong(); f[k] = i.readByte(); p[k] = i.readFloat(); q[k] = i.readFloat(); } yield new Blow(d, at, f, p, q, t); }
            case 2 -> new Fly(i.readLong(), Piece.read(i), i.readInt(), i.readLong(), i.readDouble(), i.readDouble(), i.readDouble(), i.readDouble(), i.readDouble(), i.readDouble(), i.readBoolean());
            case 3 -> new Lies((Fly) mail(i), i.readLong(), i.readLong(), i.readByte());
            case 4 -> new Rest(i.readLong(), i.readLong());
            case 5 -> new Light(i.readLong(), i.readLong());
            case 6 -> new Bell(i.readLong(), i.readLong());
            default -> throw new IOException("mail of a later version");
        };
    }

    /** A building that was shaken lately: how it was found, and what has gone since. Until it sleeps what it bore as found counts as its strength. */
    record Awake(long deed, long[] at, int[] code, boolean[] gone, long until) implements Kept {
        public long[] chunks() { return Mails.chunks(at); }
        public void write(DataOutput o) throws IOException { o.writeByte(0); o.writeLong(deed); o.writeLong(until); o.writeInt(at.length); for (int k = 0; k < at.length; k++) { o.writeLong(at[k]); o.writeInt(code[k]); o.writeBoolean(gone[k]); } }
    }
    /** A block that burns: worked up to {@code since}, {@code burnt} mg of it gone; its step ends at {@code bell}. */
    record Fire(long deed, long at, long since, int age, long burnt, long bell) implements Kept {
        public long until() { return Long.MAX_VALUE; }
        public long[] chunks() { return in(at); }
        public void write(DataOutput o) throws IOException { o.writeByte(1); o.writeLong(deed); o.writeLong(at); o.writeLong(since); o.writeInt(age); o.writeLong(burnt); o.writeLong(bell); }
    }

    static Kept kept(DataInput i) throws IOException {
        if (i.readByte() == 1) return new Fire(i.readLong(), i.readLong(), i.readLong(), i.readInt(), i.readLong(), i.readLong());
        long d = i.readLong(), u = i.readLong();
        int n = i.readInt();
        long[] at = new long[n]; int[] c = new int[n]; boolean[] g = new boolean[n];
        for (int k = 0; k < n; k++) { at[k] = i.readLong(); c[k] = i.readInt(); g[k] = i.readBoolean(); }
        return new Awake(d, at, c, g, u);
    }
}
