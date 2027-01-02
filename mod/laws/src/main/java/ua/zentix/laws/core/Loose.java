package ua.zentix.laws.core;

import java.io.*;

/**
 * A block that has come loose and is flown outside: by whom, how fast and how long is not the account's. It is there, with all it holds, until it is told to have landed; what is told is an input like a guard's answer, and stands in the log.
 *
 * @param mg   what it weighs, which is less than a whole block if some of it has burnt
 * @param vx   blocks a tick, as the push sent it off; three noughts: it lost its hold
 */
public record Loose(long deed, Write.Piece piece, int code, long mg, double vx, double vy, double vz) {
    public void write(DataOutput o) throws IOException { o.writeLong(deed); piece.write(o); o.writeInt(code); o.writeLong(mg); o.writeDouble(vx); o.writeDouble(vy); o.writeDouble(vz); }
    public static Loose read(DataInput i) throws IOException { return new Loose(i.readLong(), Write.Piece.read(i), i.readInt(), i.readLong(), i.readDouble(), i.readDouble(), i.readDouble()); }
}
