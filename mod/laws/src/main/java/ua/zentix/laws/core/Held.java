package ua.zentix.laws.core;

import java.io.*;

/** A block with what it holds, in the game's own saved form with its data version; null: nothing but what the block itself says. The engine never looks into it. */
public record Held(int code, byte[] holds) {
    public static final Held NOTHING = new Held(0, null);

    void write(DataOutput o) throws IOException { o.writeInt(code); o.writeInt(holds == null ? -1 : holds.length); if (holds != null) o.write(holds); }
    static Held read(DataInput i) throws IOException { int c = i.readInt(), n = i.readInt(); byte[] b = n < 0 ? null : new byte[n]; if (n > 0) i.readFully(b); return n < 0 && c == 0 ? NOTHING : new Held(c, b); }
}
