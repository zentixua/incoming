package ua.zentix.laws.core;

import java.io.*;

/** A chunk's blocks as they stood at one moment. Never changes, and any thread may read it. Sections are 16 blocks high and numbered by {@code y >> 4}. */
public interface Ground {
    /** The lowest section, and the one after the highest. Outside them there is nothing. */
    int low();
    int high();
    /** Nothing but 0 in it. */
    boolean empty(int section);
    /** x and z from 0 to 15 within the chunk, y as in the world, within the sections. */
    int at(int x, int y, int z);

    /** What is in no memory and on no disk: nobody ever made it. */
    Ground NONE = new Sections(0, new int[0][]);

    /** Written by sections as runs of the same, whoever holds it; read back as {@link Sections}. */
    static void write(DataOutput o, Ground g) throws IOException {
        o.writeShort(g.low());
        o.writeShort(g.high());
        for (int s = g.low(); s < g.high(); s++) {
            o.writeBoolean(g.empty(s));
            if (g.empty(s)) continue;
            int n = 0, was = 0;
            for (int i = 0; i < 4096; i++) {
                int c = g.at(i & 15, (s << 4) + (i >> 8), i >> 4 & 15);
                if (n > 0 && c == was) { n++; continue; }
                if (n > 0) { o.writeShort(n); o.writeInt(was); }
                n = 1;
                was = c;
            }
            o.writeShort(n);
            o.writeInt(was);
        }
    }

    static Ground read(DataInput i) throws IOException {
        int low = i.readShort(), high = i.readShort();
        if (high < low || high - low > 256) throw new IOException("sections " + low + " to " + high);
        int[][] of = new int[high - low][];
        for (int s = 0; s < of.length; s++) {
            if (i.readBoolean()) continue;
            of[s] = new int[4096];
            for (int k = 0; k < 4096; ) { int n = i.readShort(), c = i.readInt(); if (n <= 0 || k + n > 4096) throw new IOException("a run of " + n); java.util.Arrays.fill(of[s], k, k += n, c); }
        }
        return new Sections(low, of);
    }
}
