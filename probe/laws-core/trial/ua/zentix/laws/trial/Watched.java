package ua.zentix.laws.trial;

import ua.zentix.laws.core.*;
import ua.zentix.laws.here.*;

import java.io.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/** The laws, with somebody told after each step, or held up in it, and the time they take. */
final class Watched implements Laws {
    private final Here h = new Here();
    private final Consumer<Step> before, after;
    final AtomicLong nanos = new AtomicLong();
    Watched(Consumer<Step> before, Consumer<Step> after) { this.before = before; this.after = after; }
    @Override public void step(Step s) {
        before.accept(s);
        long z = System.nanoTime();
        try { h.step(s); } finally { nanos.addAndGet(System.nanoTime() - z); }
        after.accept(s);
    }
    @Override public long mg(short c) { return h.mg(c); }
    @Override public boolean bare(short c) { return h.bare(c); }
    @Override public double store(short c) { return h.store(c); }
    @Override public double range(Mail m) { return h.range(m); }
    @Override public double head(Mail m) { return h.head(m); }
    @Override public long has(Mail m, int kind) { return h.has(m, kind); }
    @Override public long lacks(Kept k) { return h.lacks(k); }
    @Override public Mail mail(DataInput i) throws IOException { return h.mail(i); }
    @Override public Kept kept(DataInput i) throws IOException { return h.kept(i); }
}
