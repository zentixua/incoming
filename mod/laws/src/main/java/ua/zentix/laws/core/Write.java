package ua.zentix.laws.core;

import java.io.*;

/**
 * One thing to be done to the game's blocks. What is taken goes into the writer's hand under the number of its piece, and a piece is laid down or dropped only out of that hand: so nothing can be had twice, whatever the game did meanwhile.
 */
public record Write(long tick, long at, What what, Piece piece, long deed, int code, long mg) implements Comparable<Write> {
    public enum What { /** into the hand */ TAKE, /** out of the hand, as a block */ LAY, /** out of the hand, as an item */ DROP, /** it is no more */ CLEAR, /** out of the hand, broken to bits */ BITS }

    /** How it went. GONE: the game had changed that block since. KEPT: a guard keeps it as it is. EMPTY: the piece was never taken. A piece that cannot be laid for the first two lies there as an item. */
    public enum How { DONE, GONE, KEPT, EMPTY }

    /** A piece is named by the block it was and the tick at which it came loose. */
    public record Piece(long at, long tick) implements Comparable<Piece> {
        public void write(DataOutput o) throws IOException { o.writeLong(at); o.writeLong(tick); }
        public static Piece read(DataInput i) throws IOException { return new Piece(i.readLong(), i.readLong()); }
        /** Millions lie in a table at once, and the plain one of a record puts many of those of a house into one bin. */
        @Override public int hashCode() { long v = (at ^ tick * 0x94D049BB133111EBL) * 0x9E3779B97F4A7C15L; return (int) (v >>> 32); }
        @Override public int compareTo(Piece p) { return tick != p.tick ? Long.compare(tick, p.tick) : Long.compare(at, p.at); }
    }

    /** What tells it from every other: many pieces can be dropped at one place in one tick. */
    public record Key(long tick, long at, What what, Piece piece) {
        void write(DataOutput o) throws IOException { o.writeLong(tick); o.writeLong(at); o.writeByte(what.ordinal()); piece.write(o); }
        static Key read(DataInput i) throws IOException { return new Key(i.readLong(), i.readLong(), What.values()[i.readByte()], Piece.read(i)); }
    }
    public Key key() { return new Key(tick, at, what, piece); }

    int compareTo(Key k) { return tick != k.tick ? Long.compare(tick, k.tick) : at != k.at ? Long.compare(at, k.at) : what != k.what ? what.compareTo(k.what) : piece.compareTo(k.piece); }
    @Override public int compareTo(Write w) { return tick != w.tick ? Long.compare(tick, w.tick) : at != w.at ? Long.compare(at, w.at) : what != w.what ? what.compareTo(w.what) : piece.compareTo(w.piece); }

    void write(DataOutput o) throws IOException { o.writeLong(tick); o.writeLong(at); o.writeByte(what.ordinal()); piece.write(o); o.writeLong(deed); o.writeInt(code); o.writeLong(mg); }
    static Write read(DataInput i) throws IOException { return new Write(i.readLong(), i.readLong(), What.values()[i.readByte()], Piece.read(i), i.readLong(), i.readInt(), i.readLong()); }
}
