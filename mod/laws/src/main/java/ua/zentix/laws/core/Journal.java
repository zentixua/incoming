package ua.zentix.laws.core;

import java.io.*;
import java.util.*;
import java.util.zip.CRC32;

/**
 * One record of all that runs and one log of all that was heard since. After a cut the record is read and the log heard again; what was worked out meanwhile is worked out again, for it follows from what was heard.
 * For the world's thread alone, but for {@link #sure()}. Bytes are made and written by a thread of its own: a line never changes once it is heard, and its number says where it stands.
 */
public final class Journal implements AutoCloseable {
    /** The few things a disk does, by the log's thread and by whoever calls {@link Journal#sure()}. Files are "record" and "log". */
    public interface Disk {
        /** Null: there is none. */
        byte[] read(String file) throws IOException;
        /** Whole or not at all, and on the disk when the call returns. */
        void replace(String file, byte[] b) throws IOException;
        /** To the end of the log; it is sure only after {@link #sure()}. */
        void add(byte[] b) throws IOException;
        void sure() throws IOException;
        /** That file is of an older version and nobody can read it any more: it goes beside, whole, and is there no longer under its name. */
        void aside(String file, int version) throws IOException;
    }

    static final int VERSION = 10;
    private final Disk disk;
    private final Laws laws;
    public final Engine engine;
    public final Unsaved unsaved = new Unsaved();
    private long line;
    /** Gifts, changes and comings heard since the last tick was over: what the world has said of the tick it was in when it stopped, and need not say again. */
    public int open() { return open; }
    int open;
    /** The version of a record that had to go aside; 0: none had. */
    public int older;
    /** Bytes written to the log, and the last record's. */
    public volatile long logged, recorded;

    public Journal(Disk disk, Laws laws, Engine engine) {
        this.disk = disk;
        this.laws = laws;
        this.engine = engine;
        byte[] r = read("record");
        if (r != null) {
            older = Bytes.from(Bytes.unpacked(r), i -> i.readInt());
            // what it was in the middle of cannot be known, but the world is not to go without the engine for good because the mod is newer: it begins anew, and land is as it is found
            if (older < VERSION) try { disk.aside("log", older); disk.aside("record", older); r = null; } catch (IOException e) { throw new UncheckedIOException(e); } else older = 0;
        }
        if (r != null) Bytes.from(Bytes.unpacked(r), i -> {
            if (i.readInt() != VERSION) throw new IOException("a record of a later version: it stays as it is, and nothing of it runs");
            line = i.readLong();
            open = i.readInt();
            unsaved.read(i);
            engine.read(i);
            return null;
        });
        byte[] log = read("log");
        if (log != null) {
            int whole = again(log);
            // what a cut left half written goes, or nothing after it would ever be read
            if (whole < log.length) try { disk.replace("log", Arrays.copyOf(log, whole)); } catch (IOException e) { throw new UncheckedIOException(e); }
        }
        pen = Thread.ofPlatform().name("laws log").daemon().start(this::writes);
    }
    private byte[] read(String file) { try { return disk.read(file); } catch (IOException e) { throw new UncheckedIOException(e); } }

    // ---- the log's own thread ----

    /** What it has to do, in order. A failure stops it for good: from then on nothing may be saved that the log should have known, and whoever asks is told. */
    private interface Job { void run() throws IOException; }
    private final ArrayDeque<Job> jobs = new ArrayDeque<>();
    private final Thread pen;
    private long put, done;
    private boolean closed;
    private Throwable failed;

    /** Waking the log's thread costs the world's more than the line itself: it is woken once a tick, and by whoever has to be sure. */
    private void put(Job j) { synchronized (jobs) { jobs.add(j); put++; } }
    private void wake() { synchronized (jobs) { jobs.notifyAll(); } }

    private void writes() {
        while (true) {
            Job j;
            synchronized (jobs) {
                while (jobs.isEmpty() && !closed) try { jobs.wait(); } catch (InterruptedException e) { return; }
                if (jobs.isEmpty()) return;
                j = jobs.poll();
            }
            try { if (failed == null) j.run(); } catch (Throwable t) { synchronized (jobs) { failed = t; } }
            synchronized (jobs) { done++; jobs.notifyAll(); }
        }
    }

    /** All that was heard before this call is on the disk when it returns. By any thread; the game's disk thread calls it right before it writes a region's file. */
    public void sure() {
        synchronized (jobs) {
            jobs.notifyAll();
            long all = put;
            while (done < all && failed == null) try { jobs.wait(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException("interrupted before the log was written", e); }
            if (failed != null) throw new IllegalStateException("the log cannot be written", failed);
        }
        try { disk.sure(); } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    /** Ends its thread as a cut of the power does: what it has not written yet is never written. For trials. */
    void drop() {
        synchronized (jobs) { failed = new IllegalStateException("dropped"); jobs.clear(); closed = true; jobs.notifyAll(); }
        try { pen.join(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    /** Ends its thread; what was heard is written first. */
    @Override public void close() {
        try { sure(); } finally { synchronized (jobs) { closed = true; jobs.notifyAll(); } }
        try { pen.join(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    /** Hears again every whole line that is later than the record; what a cut left half written at the end is no line. */
    private int again(byte[] log) {
        int at = 0;
        while (at + 16 <= log.length) {
            DataInputStream i = new DataInputStream(new ByteArrayInputStream(log, at, log.length - at));
            try {
                int n = i.readInt(), sum = i.readInt();
                long number = i.readLong();
                if (n < 0 || n > log.length - at - 16 || sum(log, at + 8, n + 8) != sum) return at;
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

    /** CONTROL of a trial: land as it was first read is not written down. */
    boolean bare;

    public void hear(Line l) {
        if (bare && l instanceof Line.Land) { engine.hear(l); return; }
        // what no law can work is refused here, before it is written down for good
        if (l instanceof Line.Give(long in, Laws.Mail m)) {
            laws.range(m);
            laws.head(m);
            Write.Piece p = laws.lands(m);
            if (p != null && !engine.flies(p)) throw new IllegalArgumentException("nothing of that name is in the air: " + p);
        }
        long number = ++line;
        put(() -> {
            byte[] b = Bytes.of(o -> { o.writeLong(number); l.write(laws, o); });
            disk.add(Bytes.of(o -> { o.writeInt(b.length - 8); o.writeInt(sum(b, 0, b.length)); o.write(b); }));
            logged += b.length + 8;
        });
        take(l);
    }

    /** The tick is over. With nothing under way the land is let go, and that is heard like all else: who plays the log again has to come to that point before he goes on. */
    public void tick() {
        hear(new Line.Tick());
        if (engine.holds()) hear(new Line.LetGo());
        wake();
    }

    private void take(Line l) {
        open = l instanceof Line.Tick ? 0 : l instanceof Line.Give || l instanceof Line.Holds || l instanceof Line.Rule || l instanceof Line.Off || l instanceof Line.Set || l instanceof Line.Present ? open + 1 : open;
        unsaved.hear(l);
        engine.hear(l);
    }

    /** The game is about to save a chunk that concerns us. Whatever is in it must be in the log before the chunk is on the disk: {@link #sure()}, and that line too. */
    public void saving(long chunk, long time, boolean things) { hear(new Line.Saving(chunk, time, things)); }

    /** All that runs, whole, in place of the log up to now. On the disk after {@link #sure()}. */
    public void record() {
        // debts may wait for days: of their land all is kept, and of no other. Not before the engine has let go of its land: what it has in hand would come to land it need not ask for again, and nobody would know which save that follows
        if (engine.still() && !engine.holds()) unsaved.tidy(engine.owed());
        long number = line;
        int said = open;
        Bytes.Writes u = unsaved.write(), e = engine.write();
        put(() -> {
            byte[] b = Bytes.packed(Bytes.of(o -> { o.writeInt(VERSION); o.writeLong(number); o.writeInt(said); u.to(o); e.to(o); }));
            recorded = b.length;
            disk.replace("record", b);
            disk.replace("log", new byte[0]);
        });
        wake();
    }
}
