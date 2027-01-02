package ua.zentix.laws.core;

import java.io.*;
import java.util.*;
import java.util.zip.CRC32;

/**
 * One record of all that runs and one log of all that was heard since. After a cut the record is read and the log heard again; what was worked out meanwhile is worked out again, for it follows from what was heard.
 * For the world's thread alone.
 */
public final class Journal {
    /** The few things a disk does. A file is replaced whole or not at all; what was added is sure only after {@link #sure()}. */
    public interface Disk {
        byte[] read(String file);
        void replace(String file, byte[] b);
        void add(byte[] b);
        void sure();
    }

    static final int VERSION = 1;
    private final Disk disk;
    private final Laws laws;
    public final Engine engine;
    public final Unsaved unsaved = new Unsaved();
    private long line;
    /** Gifts, changes and comings heard since the last tick was over: what the world has said of the tick it was in when it stopped, and need not say again. */
    public int open;
    /** Bytes written to the log, and the last record's. */
    public long logged, recorded;

    public Journal(Disk disk, Laws laws, Engine engine) {
        this.disk = disk;
        this.laws = laws;
        this.engine = engine;
        byte[] r = disk.read("record");
        if (r != null) Bytes.from(Bytes.unpacked(r), i -> {
            if (i.readInt() != VERSION) throw new IOException("a record of a later version: it stays as it is, and nothing of it runs");
            line = i.readLong();
            open = i.readInt();
            unsaved.read(i);
            engine.read(i);
            return null;
        });
        byte[] log = disk.read("log");
        if (log == null) return;
        int whole = again(log);
        // what a cut left half written goes, or nothing after it would ever be read
        if (whole < log.length) disk.replace("log", Arrays.copyOf(log, whole));
    }

    /** Hears again every whole line that is later than the record; what a cut left half written at the end is no line. */
    private int again(byte[] log) {
        int at = 0;
        while (at + 16 <= log.length) {
            DataInputStream i = new DataInputStream(new ByteArrayInputStream(log, at, log.length - at));
            try {
                int n = i.readInt(), sum = i.readInt();
                long number = i.readLong();
                if (n < 0 || at + 16 + n > log.length || sum(log, at + 8, n + 8) != sum) return at;
                byte[] b = Arrays.copyOfRange(log, at + 16, at + 16 + n);
                at += 16 + n;
                if (number <= line) continue;
                line = number;
                Line l = Bytes.from(b, d -> Line.read(laws, d));
                take(l);
            } catch (IOException e) { throw new UncheckedIOException(e); }
        }
        return at;
    }
    private static int sum(byte[] b, int from, int n) { CRC32 c = new CRC32(); c.update(b, from, n); return (int) c.getValue(); }

    /** CONTROL: land as it was first read is not written down. */
    public boolean bare;

    public void hear(Line l) {
        if (bare && l instanceof Line.Land) { engine.hear(l); return; }
        byte[] b = Bytes.of(o -> l.write(laws, o)), f = Bytes.of(o -> { o.writeLong(line + 1); o.write(b); });
        line++;
        disk.add(Bytes.of(o -> { o.writeInt(b.length); o.writeInt(sum(f, 0, f.length)); o.write(f); }));
        logged += f.length + 8;
        take(l);
    }

    /** The tick is over. With nothing under way the land is let go, and that is heard like all else: who plays the log again has to come to that point before he goes on. */
    public void tick() {
        hear(new Line.Tick());
        if (engine.holds()) hear(new Line.LetGo());
    }

    private void take(Line l) {
        open = l instanceof Line.Tick ? 0 : l instanceof Line.Give || l instanceof Line.Set || l instanceof Line.Present ? open + 1 : open;
        unsaved.hear(l);
        engine.hear(l);
    }

    /** Before the game saves a chunk that concerns us: whatever is in it must be in the log already. */
    public void saving(long chunk, long time) { hear(new Line.Saving(chunk, time)); disk.sure(); }

    /** All that runs, whole. */
    public void record() {
        if (engine.idle()) unsaved.tidy();
        byte[] b = Bytes.packed(Bytes.of(o -> { o.writeInt(VERSION); o.writeLong(line); o.writeInt(open); unsaved.write(o); engine.write(o); }));
        recorded = b.length;
        disk.replace("record", b);
        disk.replace("log", new byte[0]);
    }
}
