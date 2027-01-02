package ua.zentix.laws.core;

import java.io.*;

/**
 * A block that has come loose and is flown outside: by whom, how fast and how long is not the account's. It is there, with all it holds, until it is told to have landed; what is told is an input like a guard's answer, and stands in the log.
 *
 * @param mg   what it weighs, which is less than a whole block if some of it has burnt
 * @param vx   blocks a tick, as the push sent it off; three noughts: it lost its hold
 * @param body those of one tick that say the same number here are one body and turn as one: their speeds are those of its parts; 0: what touches and has lost its hold is one, what was pushed is by itself
 */
public record Loose(long deed, Write.Piece piece, int code, long mg, double vx, double vy, double vz, long body) {
    public Loose(long deed, Write.Piece piece, int code, long mg, double vx, double vy, double vz) { this(deed, piece, code, mg, vx, vy, vz, 0); }
    public void write(DataOutput o) throws IOException { o.writeLong(deed); piece.write(o); o.writeInt(code); o.writeLong(mg); o.writeDouble(vx); o.writeDouble(vy); o.writeDouble(vz); o.writeLong(body); }
    public static Loose read(DataInput i) throws IOException { return new Loose(i.readLong(), Write.Piece.read(i), i.readInt(), i.readLong(), i.readDouble(), i.readDouble(), i.readDouble(), i.readLong()); }
}
