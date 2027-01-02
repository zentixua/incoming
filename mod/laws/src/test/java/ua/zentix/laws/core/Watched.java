package ua.zentix.laws.core;


import java.io.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/** The laws, with somebody told after each step, or held up in it, and the time they take. */
final class Watched implements Laws {
    private final Laws h;
    private final Consumer<Step> before, after;
    final AtomicLong nanos = new AtomicLong();
    Watched(Consumer<Step> before, Consumer<Step> after) { this(Scene.laws(), before, after); }
    Watched(Laws h, Consumer<Step> before, Consumer<Step> after) { this.h = h; this.before = before; this.after = after; }
    @Override public void step(Step s) {
        before.accept(s);
        long z = System.nanoTime();
        try { h.step(s); } finally { nanos.addAndGet(System.nanoTime() - z); }
        after.accept(s);
    }
    @Override public long mg(int c) { return h.mg(c); }
    @Override public boolean bare(int c) { return h.bare(c); }
    @Override public double store(int c) { return h.store(c); }
    @Override public double range(Mail m) { return h.range(m); }
    @Override public double head(Mail m) { return h.head(m); }
    @Override public long has(Mail m, int kind) { return h.has(m, kind); }
    @Override public long lacks(Kept k) { return h.lacks(k); }
    @Override public long has(Loose l, int kind) { return h.has(l, kind); }
    @Override public Write.Piece lands(Mail m) { return h.lands(m); }
    @Override public int ahead(Mail m) { return h.ahead(m); }
    @Override public Mail mail(DataInput i) throws IOException { return h.mail(i); }
    @Override public Kept kept(DataInput i) throws IOException { return h.kept(i); }
}
