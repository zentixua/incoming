package ua.zentix.laws.core;

import ua.zentix.laws.core.Laws.*;

import java.io.*;
import java.util.*;

/**
 * The account of all that runs. The world's thread tells it what happened ({@link #hear}), workers take steps and hand in their answers ({@link #work}), the world's thread does what is due ({@link #due}).
 * Its state is a handful of tables of things that never change themselves; every way in holds one lock for as long as a table is changed, and no law is worked under it.
 */
public final class Engine implements Land {
    final Laws laws;
    final Wait wait;
    /** The last tick that is over in the world: no step goes past it. */
    private long world;
    private final Map<Long, Page> pages = new java.util.concurrent.ConcurrentHashMap<>();
    /** What is on its way, by tick and then by chunk; the same mail lies in each chunk it comes to. */
    private final TreeMap<Long, Map<Long, List<Mail>>> mail = new TreeMap<>();
    /** Land with changes that are still remembered one by one. */
    private final Set<Long> told = new HashSet<>();
    private final Map<Long, List<Kept>> kept = new HashMap<>();
    /** What our steps laid, by place: moment ({@link Page}) and code, one pair after the other; 0 where the game has set something there since. By ticks and not with the land, for when that is let go hangs on how quick the machine is. */
    private final Map<Long, long[]> laid = new java.util.concurrent.ConcurrentHashMap<>();
    /** So many ticks a block we laid counts as lying loose; then it is part of what it touches. Longer than any building stays awake by itself; it costs some 60 bytes a block. */
    static final long LOOSE = 12_000;
    private final Map<Long, Map<Long, Boolean>> answers = new HashMap<>(), lays = new HashMap<>();
    /** What holds in the name of a deed, from which tick on; empty: nothing. In the order of the deeds. */
    private final TreeMap<Long, TreeMap<Long, Optional<Mail>>> rules = new TreeMap<>();
    /** There is any: most worlds have none, and every block asks. */
    private volatile boolean ruled;
    @Override public List<Mail> rules(long tick) {
        if (!ruled) return List.of();
        synchronized (this) { return said.computeIfAbsent(tick, t0 -> same(rules.values().stream().map(t -> t.floorEntry(tick)).filter(Objects::nonNull).flatMap(e -> e.getValue().stream()).toList())); }
    }
    /** The one that holds the same as a tick before is the same object, for what the laws make of it is made once. */
    private List<Mail> same(List<Mail> l) {
        for (List<Mail> o : said.values()) { boolean is = o.size() == l.size(); for (int k = 0; is && k < l.size(); k++) is = o.get(k) == l.get(k); if (is) return o; }
        return l;
    }
    /** By tick, the same object for all who ask of it, until a rule changes. */
    private final Map<Long, List<Mail>> said = new LinkedHashMap<>() { @Override protected boolean removeEldestEntry(Map.Entry<Long, List<Mail>> e) { return size() > 16; } };
    /** What holds in the name of that deed by now, or null. */
    public synchronized Mail rule(long deed) { TreeMap<Long, Optional<Mail>> t = rules.get(deed); return t == null ? null : t.lastEntry().getValue().orElse(null); }
    /** Deeds in whose name something holds. */
    public synchronized Set<Long> ruling() { Set<Long> s = new TreeSet<>(); rules.forEach((d, t) -> { if (t.lastEntry().getValue().isPresent()) s.add(d); }); return s; }
    /** Deeds that let nothing come down. */
    private final Set<Long> holding = new java.util.concurrent.ConcurrentSkipListSet<>();
    @Override public boolean falls(long deed) { return !holding.contains(deed); }
    /** When a chunk came into memory or left it, by the tick. */
    private final Map<Long, TreeMap<Long, Boolean>> present = new HashMap<>();
    /** Those of them that say more than that it is there. */
    private final Set<Long> turned = new HashSet<>();
    /** What the game changed since the oldest tick that is not done: for land that is handed over late. */
    private final ArrayDeque<Change> recent = new ArrayDeque<>();
    final Due due = new Due();
    /** What is flown outside, by its name. */
    private final Map<Write.Piece, Loose> aloft = new TreeMap<>();
    /** When the log is played again: landed before the step that let it go has been worked again. */
    private final Set<Write.Piece> landed = new TreeSet<>();
    public final Books books = new Books();
    /** Milligrams our changes have added to land that was let go since. */
    private long past;

    private record Change(long tick, long at, int was, int now) {}
    private final Jobs jobs = new Jobs(this);
    private final Set<Long> wanted = new LinkedHashSet<>();
    private final Set<Ask> asked = new LinkedHashSet<>();

    /** For the measurement: steps done, steps begun in vain, looks at the waiting; nanoseconds under the lock by workers and by the world's thread. */
    public long steps, vain, looks, held, heldWorld;
    /** Steps whose law failed, and the last reason. What was on its way there is over; its amounts are the game's in the books. */
    public volatile long faults;
    public volatile Throwable fault;
    /** Something has come since the last look at the waiting; land has come or gone since. */
    private boolean stale = true, moved = true;
    /** For the trial: the order of work by chance, within what the rule allows. */
    Random chance;
    /** For the trial, the worst order there is: of all that may be done always the latest. */
    boolean latest;
    /** For the trial: all that is settled of a tick is one step, for what else a step holds must not matter to anybody. */
    boolean together;

    public Engine(Laws laws) { this(laws, Wait.Rule.ALL); }
    Engine(Laws laws, Wait.Rule rule) { this.laws = laws; wait = new Wait(laws, rule); }

    // ---- what the world tells ----

    public void hear(Line line) {
        long z = System.nanoTime();
        speaks.incrementAndGet();
        try { hears(line); } finally { long now = System.nanoTime(); spoke = now; speaks.decrementAndGet(); heldWorld += now - z; }
    }
    /** The world's thread is at the door: a lock asks nobody in turn, and workers that go through thousands of chunks would keep it out for a tenth of a second and more. */
    private final java.util.concurrent.atomic.AtomicInteger speaks = new java.util.concurrent.atomic.AtomicInteger();
    /** When it last went out of it, ns. It mostly has more to say, land by the thousand: between two words nobody begins a look that takes milliseconds. */
    private volatile long spoke = System.nanoTime();
    private static final long BREATH = 100_000;
    private void lets() { while ((speaks.get() > 0 || System.nanoTime() - spoke < BREATH) && !Thread.holdsLock(this)) java.util.concurrent.locks.LockSupport.parkNanos(BREATH / 4); }

    private synchronized void hears(Line line) {
        long now = world + 1;
        switch (line) {
            case Line.Give(long in, Mail m) -> { Write.Piece p = laws.lands(m); if (p != null && aloft.remove(p) == null) landed.add(p); post(now + in, m); wait.told(now + in); round(m); }
            case Line.Set(long at, int was, Held to, long saved) -> { recent.add(new Change(now, at, was, to.code())); change(now, at, to.code()); wait.told(now); }
            case Line.Present(long c, boolean is, long t) -> { present.computeIfAbsent(c, k -> new TreeMap<>()).put(now, is); turned.add(c); }
            case Line.Land l -> land(l);
            // the first answer stands: a step may have gone by it
            case Line.Answer(long d, long at, boolean l, boolean k) -> { (l ? lays : answers).computeIfAbsent(d, x -> new HashMap<>()).putIfAbsent(at, k); asked.remove(new Ask(d, at, l)); }
            case Line.Tick t -> { changed(now); world = now; tidy(); }
            case Line.LetGo g -> letGo();
            case Line.Found(long c, long saved, long opened) -> found(c, now, opened);
            case Line.Rests r -> {}
            case Line.Sleeps r -> sleeps();
            case Line.Holds(long d) -> holding.add(d);
            case Line.Rule(long d, Mail m) -> { TreeMap<Long, Optional<Mail>> t = rules.computeIfAbsent(d, k -> new TreeMap<>()); t.put(now, Optional.ofNullable(m)); ruled = true; said.clear(); }
            // the tick that is not over yet counts among what has not come: no step has gone by it
            case Line.Off(long d) -> { var l = mail.tailMap(now, true); l.values().forEach(t -> { t.values().forEach(v -> v.removeIf(m -> m.deed() == d && laws.said(m))); t.values().removeIf(List::isEmpty); }); l.values().removeIf(Map::isEmpty); }
            case Line.Wrote l -> { Write w = due.wrote(l, now); if (w != null) wrote(w, l.how(), now); }
            case Line.Saving s -> {}
        }
        // that a tick is over lets work begin, but what can still come where hangs on what is undone alone
        if (!(line instanceof Line.Tick)) { stale = true; ahead.changed(); }
        jobs.again();
        notifyAll();
    }

    private void sleeps() {
        // only when the log is played again is there anything left to do here
        while (!still()) if (!work()) throw new IllegalStateException("the log does not come to where it once was");
        kept.replaceAll((c, l) -> l.stream().filter(k -> !laws.sleeps(k)).toList());
        kept.values().removeIf(List::isEmpty);
        // what would look at them has nothing to look at
        mail.clear();
    }

    /** All the land it may reach is asked for at once, the nearest first: a step says what it lacks one look after the other, and each of them is a way to the world's thread and back. */
    private void round(Mail m) {
        int r = laws.ahead(m);
        // the outermost that is looked at stands out over the reach by an eighth and a cell (Bursts.One)
        if (r > 0) r += r / 8 + 3;
        if (r <= 0) return;
        int c = r + 15 >> 4;
        for (long k : m.chunks()) for (int d = 0; d <= c; d++) for (int x = -d; x <= d; x++) for (int z = -d; z <= d; z += Math.abs(x) == d || d == 0 ? 1 : 2 * d) { long n = At.chunk(At.cx(k) + x, At.cz(k) + z); if (!pages.containsKey(n) && !fresh.containsKey(n)) wanted.add(n); }
    }

    private void post(long tick, Mail m) { for (long c : m.chunks()) { List<Mail> l = mail.computeIfAbsent(tick, t -> new HashMap<>()).computeIfAbsent(c, k -> new ArrayList<>()); l.add(m); } }

    private void change(long tick, long at, int to) {
        laid.computeIfPresent(at, (k, l) -> then(l, new long[]{Page.game(tick), 0}));
        if (!pages.containsKey(At.chunk(at))) return;
        if (!feet.isEmpty() && !laws.bare(to)) grew.add(At.chunk(at));
        if (tick > world) { now.computeIfAbsent(At.chunk(at), c -> new HashMap<>()).put(At.in(at), to); return; }
        // the log is played again, and the step that asked for this write comes after it
        told.add(At.chunk(at));
        pages.computeIfPresent(At.chunk(at), (c, p) -> p.with(Page.game(tick), Map.of(At.in(at), to), laws));
    }

    /** What the game has changed in the tick that is not over: no step may ask for that yet, and a mod may fill a whole chunk in one, so it goes into the pages all at once. */
    private final Map<Long, Map<Integer, Integer>> now = new HashMap<>();
    private void changed(long tick) {
        if (!now.isEmpty()) ahead.changed();
        now.forEach((c, m) -> { told.add(c); pages.computeIfPresent(c, (k, p) -> p.with(Page.game(tick), m, laws)); });
        now.clear();
    }

    private void land(Line.Land l) {
        wanted.remove(l.chunk());
        fresh.put(l.chunk(), l.blocks() == null ? Ground.NONE : l.blocks());
    }

    /** Land that was handed over and nobody has looked through yet: to all others it is not there. */
    private final Map<Long, Ground> fresh = new LinkedHashMap<>();

    /** Looks through one chunk that has come; with what has changed there since the oldest tick that is not done, it can then be asked how it stood before. */
    private boolean unfolds() {
        long chunk;
        Ground g;
        lets();
        synchronized (this) {
            var e = fresh.entrySet().stream().filter(f -> !looking.contains(f.getKey())).findFirst().orElse(null);
            if (e == null) return false;
            chunk = e.getKey();
            g = e.getValue();
            looking.add(chunk);
        }
        Page.Seen seen = Page.Seen.of(g, laws);
        lets();
        synchronized (this) {
            looking.remove(chunk);
            // let go of meanwhile
            if (!fresh.remove(chunk, g)) return true;
            Page p = new Page(g, seen);
            List<Change> here = recent.stream().filter(c -> At.chunk(c.at) == chunk).toList();
            // as it stood before all of them, under every moment there is; what was said after it was handed over goes back to the same
            Map<Integer, Integer> first = new HashMap<>();
            TreeMap<Long, Map<Integer, Integer>> by = new TreeMap<>();
            for (Change c : here) { first.putIfAbsent(At.in(c.at), c.was); by.computeIfAbsent(c.tick, t -> new HashMap<>()).put(At.in(c.at), c.now); }
            if (!first.isEmpty()) p = p.with(Long.MIN_VALUE + 2, first, laws).since(Long.MIN_VALUE + 3, laws);
            // those of this very tick wait for its end, as all do
            Map<Integer, Integer> last = by.remove(world + 1);
            if (last != null) now.put(chunk, last);
            for (var e : by.entrySet()) p = p.with(Page.game(e.getKey()), e.getValue(), laws);
            pages.put(chunk, p);
            told.add(chunk);
            moved = stale = true;
            ahead.changed();
            jobs.again();
            notifyAll();
            return true;
        }
    }
    private final Set<Long> looking = new HashSet<>();

    /** It does not fly any more: what it had is the game's. */
    private void falls(Write.Piece p) { Loose l = aloft.remove(p); if (l != null) for (int k = 0; k < Holder.KINDS; k++) books.move(l.deed(), Holder.PIECES, Holder.GAME, k, laws.has(l, k)); }

    /** What could not be written is a change of the game's from now on. */
    private void wrote(Write w, Write.How how, long tick) {
        switch (w.what()) {
            case TAKE, CLEAR -> {
                // the game had kept it, so nothing flies
                if (w.what() == Write.What.TAKE && how != Write.How.DONE) falls(w.piece());
                if (how == Write.How.KEPT) change(tick, w.at(), w.code());
                if (how != Write.How.DONE) books.move(w.deed(), Holder.WHOLE, Holder.GAME, Holder.KG, laws.mg(w.code()) - w.mg());
                // it has burst or burnt, and the game still has it: that cannot be taken back, so it is named
                if (w.what() == Write.What.CLEAR && how != Write.How.DONE) books.move(w.deed(), Holder.SKY, Holder.GAME, Holder.KG, w.mg());
            }
            case LAY -> {
                if (how == Write.How.EMPTY || how == Write.How.KEPT) change(tick, w.at(), 0);
                // it is not whole again, for it was never taken
                if (how == Write.How.EMPTY) books.move(w.deed(), Holder.GAME, Holder.WHOLE, Holder.KG, laws.mg(w.code()) - w.mg());
                if (how == Write.How.GONE || how == Write.How.KEPT) books.move(w.deed(), Holder.GAME, Holder.ITEMS, Holder.KG, laws.mg(w.code()));
            }
            case BITS -> { if (how == Write.How.EMPTY) books.move(w.deed(), Holder.GROUND, Holder.GAME, Holder.KG, w.mg()); }
            case DROP -> { if (how == Write.How.EMPTY) { books.move(w.deed(), Holder.ITEMS, Holder.GAME, Holder.KG, laws.mg(w.code())); books.move(w.deed(), Holder.GAME, Holder.WHOLE, Holder.KG, laws.mg(w.code()) - w.mg()); } }
        }
    }

    /** Land that was found changed: when, and whether it had never been handed over, so that no step can have asked for it. Until nothing older than that is left to do. */
    private record Found(long tick, boolean strange) {}
    private final Map<Long, Found> found = new HashMap<>();

    private void found(long c, long now, long opened) {
        boolean strange = !pages.containsKey(c) && !fresh.containsKey(c);
        found.put(c, new Found(strange ? Math.min(opened, now) : now, strange));
        due.lose(c, now).forEach(this::falls);
        for (Write w : due.spared(c, now)) spared(w, now);
    }

    /** It is not taken, whenever its step comes to say so: the same as if a guard had kept it at the moment the land was found. */
    private void spared(Write w, long then) { wrote(w, gameChanged(w, then) ? Write.How.GONE : Write.How.KEPT, then); }
    /** Whether the land has been found since that was to be done. */
    synchronized boolean foundSince(Write w) { Found f = found.get(At.chunk(w.at())); return f != null && w.tick() <= f.tick; }

    // ---- what a step asks, by any thread ----

    /** Null: not handed over, or something may still come to it before that tick. */
    @Override public Page page(long chunk, long tick) { return wait.settled(chunk, tick) ? pages.get(chunk) : null; }
    /** What came to a chunk in a tick. */
    List<Mail> mail(long chunk, long tick) { return mail.getOrDefault(tick, Map.of()).getOrDefault(chunk, List.of()); }
    NavigableMap<Long, Map<Long, List<Mail>>> open() { return mail.headMap(world, true); }
    @Override public synchronized Boolean answer(Ask a) { Map<Long, Boolean> m = (a.lays() ? lays : answers).get(a.deed()); return m == null ? null : m.get(a.at()); }
    @Override public synchronized boolean present(long chunk, long tick) { TreeMap<Long, Boolean> m = present.get(chunk); var e = m == null ? null : m.floorEntry(tick); return e != null && e.getValue(); }
    @Override public synchronized boolean lost(Write.Piece p, long tick) { return due.lost(p, tick); }
    @Override public synchronized List<Kept> kept(long chunk) { return kept.getOrDefault(chunk, List.of()); }

    /** Whether that block was laid there by one of our steps before that tick, and not too long ago. */
    @Override public boolean loose(long at, int code, long tick) {
        long[] l = laid.get(at);
        if (l == null) return false;
        // they come in the order of the work, not of the ticks
        int last = -1;
        for (int k = 0; k < l.length; k += 2) if (l[k] < Page.ours(tick) && (last < 0 || l[k] > l[last])) last = k;
        return last >= 0 && l[last + 1] == code && tick - (l[last] >> 1) <= LOOSE;
    }
    private static long[] then(long[] a, long[] b) { long[] n = Arrays.copyOf(a, a.length + 2); n[a.length] = b[0]; n[a.length + 1] = b[1]; return n; }

    @Override public Laws laws() { return laws; }
    @Override public boolean owns(Set<Long> own, Collection<Long> more) { return false; }

    /** Parts of steps that are being worked: no part shares anything out itself. */
    private final Queue<Runnable> parts = new java.util.concurrent.ConcurrentLinkedQueue<>();
    @Override public void share(List<Runnable> work) {
        if (work.size() < 2) { work.forEach(Runnable::run); return; }
        java.util.concurrent.CountDownLatch left = new java.util.concurrent.CountDownLatch(work.size());
        for (Runnable r : work) parts.add(() -> { try { r.run(); } finally { left.countDown(); } });
        synchronized (this) { notifyAll(); }
        // one's own hands first, others' parts among them; then those that are in other hands are waited for
        for (Runnable r; left.getCount() > 0 && (r = parts.poll()) != null; ) r.run();
        boolean cut = false;
        while (true) try { left.await(); break; } catch (InterruptedException e) { cut = true; }
        if (cut) Thread.currentThread().interrupt();
    }

    private final Parts line = new Parts();
    @Override public synchronized void later(Step s, List<Runnable> work, double[] weight, java.util.function.Supplier<Throwable> end) { feet(s, false); line.add(s, work, weight, end); notifyAll(); throw Parts.Later.IT; }
    /** Who looks on, x and z of each: what is near them is worked first. It changes when something is known and never what. */
    public void eyes(int[] at) { line.eyes = at; }

    /** Works one of the dear questions. */
    private boolean answers() {
        Parts.Part p;
        lets();
        synchronized (this) { p = line.next(); }
        if (p == null) return false;
        p.run.run();
        synchronized (this) {
            if (!line.done(p)) return true;
            Step s = p.of.step;
            switch (p.of.end.get()) {
                case null -> { jobs.again(s); notifyAll(); }
                case Missing m -> lacks(s, m);
                case Throwable t -> fails(s, t);
            }
        }
        return true;
    }

    /** A law that fails fails for the same question again, so what came there ends there, by name, and all else goes on. */
    private synchronized void fails(Step s, Throwable t) { faults++; fault = t; done(s.ended()); }

    // ---- what is foreseen ----

    private final Ahead ahead = new Ahead(this);
    /** For the trial: nothing is worked before its time. */
    boolean late;
    /** What comes after this tick. */
    NavigableMap<Long, Map<Long, List<Mail>>> coming() { return mail.tailMap(world, false); }
    /** A chunk as it is now, or null. */
    Page now(long chunk) { return pages.get(chunk); }
    synchronized void wants(Collection<Long> land) { for (long c : land) if (!pages.containsKey(c) && !fresh.containsKey(c)) wanted.add(c); }
    synchronized boolean hasWork() { return !fresh.isEmpty() || !line.isEmpty() || jobs.find() != null || stale && !mail.isEmpty() && mail.firstKey() <= world && worth(); }
    /** In an order that hangs on what they say alone. */
    static void sort(List<Mail> l) { if (l.size() > 1) { Map<Mail, byte[]> says = new IdentityHashMap<>(); for (Mail m : l) says.put(m, Bytes.of(m::write)); l.sort((a, b) -> Arrays.compareUnsigned(says.get(a), says.get(b))); } }
    static Map<Long, Map<Integer, Integer>> byChunk(Step s) { Map<Long, Map<Integer, Integer>> by = new HashMap<>(); for (var e : s.sets.entrySet()) by.computeIfAbsent(At.chunk(e.getKey()), c -> new HashMap<>()).put(At.in(e.getKey()), e.getValue()); return by; }

    // ---- workers ----

    /** Takes one step if there is one to take. False: nothing can be done now. */
    public boolean work() {
        Runnable part = parts.poll();
        if (part != null) { part.run(); return true; }
        if (unfolds()) return true;
        lets();
        // what can be asked is asked first, or the line would not know what is in it
        Step s = next();
        if (s == null) return answers() || !late && ahead.work();
        // not under the lock: the world's thread would wait while hundreds of bursts are read through
        sort(s.mail);
        try { laws.step(s); synchronized (this) { due.fits(s.writes); } } catch (Parts.Later l) { return true; } catch (Missing m) { lacks(s, m); return true; } catch (Throwable e) { fails(s, e); return true; }
        lets();
        done(s);
        return true;
    }

    private synchronized Step next() {
        long z = System.nanoTime();
        if (latest) look();
        Jobs.Job j = jobs.find();
        if (j == null && stale && !mail.isEmpty() && mail.firstKey() <= world && worth()) { look(); j = jobs.find(); }
        held += System.nanoTime() - z;
        if (j == null) return null;
        j.busy = true;
        jobs.busy++;
        // twice the same mail is there twice, but one that lies in several chunks is there once
        Set<Mail> in = Collections.newSetFromMap(new IdentityHashMap<>());
        for (long c : j.own) in.addAll(mail(c, j.tick));
        List<Mail> l = new ArrayList<>(in);
        // what was on its way to land nobody here ever saw as it was then is over
        List<Mail> over = new ArrayList<>();
        if (!found.isEmpty()) for (Mail m : l) for (long c : m.chunks()) { Found f = found.get(c); if (f != null && f.strange && j.tick <= f.tick) { over.add(m); break; } }
        if (!over.isEmpty()) { Set<Mail> no = Collections.newSetFromMap(new IdentityHashMap<>()); no.addAll(over); l.removeIf(no::contains); }
        Step s = new Step(this, j.tick, Set.copyOf(j.own), l);
        s.over(over);
        s.once = j.once;
        return s;
    }

    /** What is known of how far something can come. Not in the record: after a start it is as if nobody had said so, which is only too careful. */
    private final Map<Mail, long[]> feet = new IdentityHashMap<>();
    @Override public synchronized boolean footed(Mail m) { grows(); return feet.containsKey(m); }
    /** Chunks in which the game has set something built since that was last looked through: a mod may fill a thousand in one tick, and the world's thread is not to go through all feet for each. */
    private final Set<Long> grew = new HashSet<>();
    private void grows() { if (grew.isEmpty()) return; grown(grew); grew.clear(); }
    /** @param sent whether the step is over: if not it sends its mails anew, as others, and only what is known of those that came to it stays */
    private void feet(Step s, boolean sent) {
        if (s.feet.isEmpty()) return;
        grows();
        if (sent) feet.putAll(s.feet); else for (Mail m : s.mail) { long[] f = s.feet.get(m); if (f != null) feet.put(m, f); }
        // the step saw the land as it was then, and the world may be seconds further
        Set<Long> since = new HashSet<>();
        for (Change c : recent) if (c.tick >= s.tick && !laws.bare(c.now)) since.add(At.chunk(c.at));
        grown(since);
        stale = true;
        jobs.again();
    }
    /** The game has set something there: a building may reach farther than it did. */
    private void grown(Collection<Long> chunks) {
        if (feet.isEmpty() || chunks.isEmpty()) return;
        Set<Long> near = new HashSet<>();
        for (long c : chunks) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) near.add(At.chunk(At.cx(c) + x, At.cz(c) + z));
        feet.values().removeIf(f -> { for (long c : f) if (near.contains(c)) return true; return false; });
    }

    private synchronized void lacks(Step s, Missing m) {
        feet(s, false);
        jobs.lacks(s, m);
        vain++;
        // with what lies round it, for whoever needs this needs that next, and what is read shortens the wait
        for (long c : m.land) if (!pages.containsKey(c)) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) { long n = At.chunk(At.cx(c) + x, At.cz(c) + z); if (!pages.containsKey(n) && !fresh.containsKey(n)) wanted.add(n); }
        for (Ask a : m.asks) if (answer(a) == null) asked.add(a);
        notifyAll();
    }

    private synchronized void done(Step s) {
        long z = System.nanoTime();
        Map<Long, List<Mail>> t = mail.get(s.tick);
        t.keySet().removeAll(s.own);
        if (t.isEmpty()) mail.remove(s.tick);
        jobs.done(s);
        feet(s, true);
        for (Mail m : s.mail) feet.remove(m);
        byChunk(s).forEach((c, m) -> { told.add(c); pages.compute(c, (k, p) -> p.with(Page.ours(s.tick), m, laws)); });
        for (Write w : s.writes) if (w.what() == Write.What.LAY) laid.merge(w.at(), new long[]{Page.ours(s.tick), w.code()}, Engine::then);
        for (Kept k : s.dropped) for (long c : k.chunks()) kept.computeIfPresent(c, (x, l) -> { List<Kept> n = new ArrayList<>(l); n.remove(k); return n.isEmpty() ? null : n; });
        for (Kept k : s.put) for (long c : k.chunks()) kept.merge(c, List.of(k), (a, b) -> { List<Kept> n = new ArrayList<>(a); n.addAll(b); return n; });
        for (Step.Sent m : s.sent) post(m.tick(), m.mail());
        for (Step.Moved m : s.moved) books.move(m.deed(), m.from(), m.to(), m.kind(), m.amount());
        for (Loose l : s.loosed) if (!landed.remove(l.piece())) aloft.put(l.piece(), l);
        for (Write w : s.writes) {
            Due.Early e = due.add(w);
            if (e != null) wrote(w, e.how(), e.tick());
            else if (Due.spares(w, Long.MAX_VALUE) && foundSince(w)) { long then = found.get(At.chunk(w.at())).tick; due.spare(w, then); spared(w, then); }
        }
        // the log is played again, and it was given up before this step
        for (Loose l : s.loosed) if (due.has(l.piece()) == Due.Has.LOST) falls(l.piece());
        notes.add(s.notes);
        for (Bits b : s.bits) notes.bits.put(b.piece(), b);
        notes.bent(s.bent);
        steps++;
        stale = true;
        ahead.changed();
        notifyAll();
        held += System.nanoTime() - z;
    }

    /** An old look is only too careful, so a new one is taken when nobody works, or when looking has cost less than a tenth of the time since. That says when it is done, never what comes out. */
    private boolean worth() { return jobs.busy == 0 || System.nanoTime() - looked > 10 * cost; }
    private long looked, cost;

    /** Whether it stays where it was said to stay: unless a store lies there, for that reaches farther. With the chunks of what is a building's still, for the building is asked as it was found. */
    private boolean shuts(Mail m, long tick, Map<Long, Long> closed) {
        long[] f = feet.get(m);
        if (f == null) return false;
        Set<Long> all = new HashSet<>();
        for (long c : f) { all.add(c); for (Kept k : kept.getOrDefault(c, List.of())) for (long d : k.chunks()) all.add(d); }
        for (long c : all) { Page p = pages.get(c); if (p == null || p.seen.stores() > 0) return false; }
        for (long c : all) closed.merge(c, tick, Math::min);
        return true;
    }

    private void look() {
        long z = System.nanoTime();
        looks++;
        grows();
        jobs.again();
        stale = false;
        if (moved) wait.land(pages.keySet());
        moved = false;
        List<Wait.Undone> l = new ArrayList<>();
        Map<Long, Long> closed = new HashMap<>();
        Map<Mail, Boolean> shut = new IdentityHashMap<>();
        for (var t : mail.entrySet()) for (var c : t.getValue().entrySet()) {
            double r = -1, h = 0;
            for (Mail m : c.getValue()) if (!shut.computeIfAbsent(m, k -> shuts(k, t.getKey(), closed))) { r = Math.max(r, laws.range(m)); h = Math.max(h, laws.head(m)); }
            if (r >= 0) l.add(new Wait.Undone(c.getKey(), t.getKey(), r, h));
        }
        Set<Long> bound = new HashSet<>();
        for (var k : kept.entrySet()) for (Kept v : k.getValue()) if (v.chunks().length > 1) bound.add(k.getKey());
        for (var t : mail.values()) for (List<Mail> v : t.values()) for (Mail m : v) if (m.chunks().length > 1) for (long c : m.chunks()) bound.add(c);
        wait.look(l, pages, bound, closed);
        looked = System.nanoTime();
        cost = looked - z;
    }

    /** The oldest tick that anything undone, or not written, still speaks of. */
    private long floor() { return Math.min(world + 1, mail.isEmpty() ? Long.MAX_VALUE : mail.firstKey()); }

    /** So many ticks back a step may ask how the land stood ({@link Step#then}): a front has gone a mile by then. */
    static final int BACK = 100;

    private void tidy() {
        long f = floor();
        if (world % 20 == 0) forget(f);
        if (world % 200 == 0) notes.forget(world);
        found.values().removeIf(x -> x.tick < f);
        if (ruled) {
            // what no step asks for any more
            rules.values().removeIf(t -> { Long k = t.floorKey(f); if (k != null) t.headMap(k, false).clear(); return t.size() == 1 && k != null && t.firstEntry().getValue().isEmpty(); });
            ruled = !rules.isEmpty();
        }
        if (world % 200 == 0) laid.values().removeIf(l -> { for (int k = 0; k < l.length; k += 2) if ((l[k] >> 1) + LOOSE >= f) return false; return true; });
        // what is not looked through yet still needs them
        while (fresh.isEmpty() && !recent.isEmpty() && recent.peek().tick < f - BACK) recent.poll();
        turned.removeIf(c -> {
            TreeMap<Long, Boolean> m = present.get(c);
            Long k = m.floorKey(f);
            if (k != null) m.headMap(k, false).clear();
            if (m.size() > 1) return false;
            // away for as long as anybody can ask: that is what is not in the table
            if (k != null && !m.firstEntry().getValue()) { present.remove(c); return true; }
            return k != null;
        });
        // makes what is remembered of a chunk anew, whole: a second's changes at once
        if (world % 20 == 0) told.removeIf(c -> { Page p = pages.computeIfPresent(c, (k, q) -> q.since(Page.game(Math.min(f - BACK, due.oldest(k))), laws)); return p == null || !p.told(); });
    }

    /** What no step can ask for any more. */
    private void forget(long tick) { kept.replaceAll((c, l) -> l.stream().allMatch(k -> k.until() >= tick) ? l : l.stream().filter(k -> k.until() >= tick).toList()); kept.values().removeIf(List::isEmpty); }

    /** Whether there is land to be let go. */
    public synchronized boolean holds() { return still() && (!due.holds(pages.keySet()) || !fresh.isEmpty() || kept.values().stream().anyMatch(l -> l.stream().anyMatch(k -> k.until() < world))); }

    /** What the laws keep of it stays, and the deed's answers with it; so does land something is still to be written to, for no copy of it says what it will be. */
    private void letGo() {
        // only when the log is played again is there anything left to do here
        while (!still()) if (!work()) throw new IllegalStateException("the log does not come to where it once was");
        forget(world);
        pages.entrySet().removeIf(e -> { if (due.holds(Set.of(e.getKey()))) return false; past += e.getValue().added(laws); return true; });
        now.clear();
        fresh.clear();
        // what the game changes from here on is not told, so land handed over later is not to be taken back past it
        recent.clear();
        feet.clear();
        moved = true;
        laws.rests();
        due.forget();
        Set<Long> still = due.deeds();
        kept.values().forEach(l -> l.forEach(k -> still.add(k.deed())));
        answers.keySet().retainAll(still);
        lays.keySet().retainAll(still);
        holding.retainAll(still);
        books.close(still);
    }

    // ---- what the world asks ----

    private final Notes notes = new Notes();
    /** What the laws saw of that block in the last minutes, the latest last; some of it may be still to come. */
    public synchronized List<Note> why(long at) { return notes.at(at); }
    /** Blocks that went off since this was last asked, and those met with at least what they bear. {@code listens}: whether anybody will ask again. */
    public synchronized List<Note> met(boolean listens) { notes.listens = listens; return notes.met(); }
    /** How that piece went to bits where it stood, told once; null: it did not. */
    public synchronized Bits bits(Write.Piece p) { return notes.bits.remove(p); }
    /** What has bent and holds, each told once when what pressed it is over; with nothing under way any more, all of it. */
    public synchronized List<Bent> bent() { return notes.bent(still() ? Long.MAX_VALUE : world); }
    /** What stands there as far as the engine has worked, or -1: it has no such land. */
    public int stood(long at) { Page p = pages.get(At.chunk(at)); return p == null ? -1 : p.before(Long.MAX_VALUE).at(At.x(at), At.y(at), At.z(at)); }

    /** Chunks a step waits for, and blocks a guard is to be asked about. */
    public synchronized List<Long> wanted() { return List.copyOf(wanted); }
    public synchronized List<Ask> asked() { return List.copyOf(asked); }
    /** What is to be written to these chunks, a portion at a time: {@link Due#next}. */
    synchronized Due.Portion due(Collection<Long> chunks, Due.Portion before, int most) { return due.next(chunks, before, most); }
    synchronized Due.Has has(Write w) { return due.has(w.piece()); }
    synchronized Held hand(Write.Piece p) { return due.hand.get(p); }
    /** Whether the game changed that block after the tick at which we took it or laid something there. */
    synchronized boolean gameChanged(Write w) { return gameChanged(w, Long.MAX_VALUE); }
    /** @param to up to that tick: what came later is not known where the log is heard to there */
    private boolean gameChanged(Write w, long to) {
        Map<Integer, Integer> m = to > world ? now.get(At.chunk(w.at())) : null;
        if (m != null && m.containsKey(At.in(w.at()))) return true;
        Page p = pages.get(At.chunk(w.at()));
        return p != null && p.changed(At.in(w.at()), Page.ours(w.tick()), to > world ? Long.MAX_VALUE : Page.game(to));
    }

    /**
     * What should stand in the game's chunk now, if nobody but us and who told us has touched it: what we know of it, without what is still to be written. Null: we know nothing of it. For a chunk that comes back from a save nobody
     * here knows: what is another block there is told as a change of the game's ({@link Line.Set}), and all the rest follows from that.
     */
    public View stands(long chunk) {
        // it may have come and not be looked through yet
        while (folded(chunk)) if (!unfolds()) Thread.onSpinWait();
        return known(chunk);
    }
    private synchronized boolean folded(long chunk) { return fresh.containsKey(chunk); }
    private synchronized View known(long chunk) {
        Page p = pages.get(chunk);
        if (p == null) return null;
        // of several things due at one place the first says what stands there; what the game has done in this tick is later than all of them
        Map<Integer, Integer> by = new HashMap<>();
        for (Write w : due.all().stream().filter(w -> At.chunk(w.at()) == chunk && w.what() != Write.What.DROP).toList().reversed()) by.put(At.in(w.at()), w.what() == Write.What.LAY ? 0 : w.code());
        by.putAll(now.getOrDefault(chunk, Map.of()));
        if (!by.isEmpty()) p = p.with(Long.MAX_VALUE - 1, by, laws);
        return p.before(Long.MAX_VALUE);
    }

    /** What is under way, in words. */
    public synchronized String doing() {
        StringBuilder s = new StringBuilder("world " + world + ", due " + due.all().stream().limit(1).toList() + ", wanted " + wanted.size() + ", asked " + asked + "\n" + jobs);
        for (var t : mail.entrySet()) for (var c : t.getValue().entrySet()) if (t.getKey() < world) s.append("\n ").append(t.getKey()).append(" at ").append(At.cx(c.getKey())).append(' ').append(At.cz(c.getKey())).append(wait.settled(c.getKey(), t.getKey()) ? " settled " : " not settled ").append(c.getValue());
        for (var t : mail.tailMap(world, true).entrySet()) { Mail m = t.getValue().values().iterator().next().getFirst(); String say = m.toString(); s.append("\n to come in ").append(t.getKey() - world).append(": ").append(say, 0, Math.min(160, say.length())); }
        return s.toString();
    }

    /** Chunks that something is still to be written to. */
    /** Land where something we laid still counts as lying loose: what the game sets there has to be told even while nothing is under way, or a wall built on it would be taken for rubble. */
    public synchronized Set<Long> rubble() { Set<Long> s = new HashSet<>(); for (long at : laid.keySet()) s.add(At.chunk(at)); return s; }
    public synchronized Set<Long> owed() { return due.chunks(); }
    /** Those anything here is still done for. */
    public synchronized Set<Long> deeds() {
        Set<Long> s = works(c -> true);
        for (List<Kept> l : kept.values()) for (Kept k : l) s.add(k.deed());
        for (Loose l : aloft.values()) s.add(l.deed());
        s.addAll(rules.keySet());
        return s;
    }
    /** Those something is still to be worked for, or written to land that is {@code there}: of all others the last block is out of its place, though pieces of theirs may fly yet, or a building they shook is still awake. */
    public synchronized Set<Long> works(java.util.function.LongPredicate there) {
        Set<Long> s = due.deeds(there);
        for (var t : mail.values()) for (List<Mail> l : t.values()) for (Mail m : l) s.add(m.deed());
        return s;
    }
    /** Of those deeds whose answers are all known: what goes by them out of its place, and in which tick, ahead of it. */
    public synchronized Map<Long, Map<Long, Long>> goes(Set<Long> of) {
        Map<Long, Map<Long, Long>> by = new HashMap<>();
        for (long d : of) by.put(d, new HashMap<>());
        for (var t : mail.values()) for (List<Mail> l : t.values()) for (Mail m : l) if (by.containsKey(m.deed()) && laws.open(m)) by.remove(m.deed());
        if (!by.isEmpty()) for (List<Kept> l : kept.values()) for (Kept k : l) k.goes((deed, at, tick) -> { Map<Long, Long> m = by.get(deed); if (m != null) m.put(at, tick); });
        return by;
    }
    public synchronized long world() { return world; }
    public synchronized long behind() { return world - floor() + 1; }
    /** What is flown outside and is out of the game's land by now. Whoever flies them asks every tick, and again after a start: what has not been told to have landed has not. */
    public synchronized List<Loose> aloft() { return aloft.values().stream().filter(l -> due.hand.containsKey(l.piece())).toList(); }
    /** All that is flown outside, and what is to be: some of it may still stand in the game's land. */
    public synchronized List<Loose> loose() { return List.copyOf(aloft.values()); }
    /** Whether that piece is flown outside. */
    public synchronized boolean loose(Write.Piece p) { return aloft.containsKey(p); }
    /** Nothing is to be worked or written; something may still fly outside. */
    synchronized boolean written() { return mail.isEmpty() && due.isEmpty(); }
    /** Whether it can be told of: it is in the air, and out of the game's land. */
    public synchronized boolean flies(Write.Piece p) { return aloft.containsKey(p) && due.hand.containsKey(p); }
    public synchronized boolean idle() { return mail.isEmpty() && due.isEmpty() && aloft.isEmpty(); }
    /** Nothing is on its way; all there may be is what waits to be written, for land that is not in memory as long as it takes. */
    public synchronized boolean still() { return (mail.isEmpty() || mail.firstKey() > world) && mail.values().stream().allMatch(t -> t.values().stream().allMatch(l -> l.stream().allMatch(laws::looks))) && aloft.keySet().stream().noneMatch(due.hand::containsKey); }
    public synchronized void rest(long ms) throws InterruptedException { wait(ms); }

    /** The books against what is there: nought each, whatever still runs. Milligrams of blocks; then all kinds of what flies. */
    public synchronized long[] audit() {
        long[] off = new long[1 + Holder.KINDS];
        off[0] = past - books.has(Holder.BLOCKS, Holder.KG);
        for (Page p : pages.values()) off[0] += p.added(laws);
        for (Kept k : once(kept.values())) off[0] -= laws.lacks(k);
        for (int k = 0; k < Holder.KINDS; k++) off[1 + k] = -books.has(Holder.PIECES, k);
        for (Loose l : aloft.values()) for (int k = 0; k < Holder.KINDS; k++) off[1 + k] += laws.has(l, k);
        for (var t : mail.values()) for (Mail m : once(t.values())) {
            // the books have not heard yet that it flew
            Write.Piece p = laws.lands(m);
            if (p == null || !landed.contains(p)) for (int k = 0; k < Holder.KINDS; k++) off[1 + k] += laws.has(m, k);
        }
        return off;
    }
    private static <T> Set<T> once(Collection<List<T>> of) { Set<T> s = Collections.newSetFromMap(new IdentityHashMap<>()); of.forEach(s::addAll); return s; }

    // ---- the record ----

    /** All of it as it is at this moment. The tables are copied here, what is in them never changes, so the bytes can be made by another thread. */
    synchronized Bytes.Writes write() {
        changed(world + 1);
        long w = world, before = past;
        Map<Long, Page> p = new HashMap<>(pages);
        List<Step.Sent> l = new ArrayList<>();
        for (var t : mail.entrySet()) for (Mail m : once(t.getValue().values())) l.add(new Step.Sent(t.getKey(), m));
        Set<Kept> k = once(kept.values());
        Map<Long, Map<Long, Boolean>> a = new HashMap<>(), lay = new HashMap<>(), here = new HashMap<>();
        answers.forEach((d, m) -> a.put(d, new HashMap<>(m)));
        lays.forEach((d, m) -> lay.put(d, new HashMap<>(m)));
        present.forEach((c, m) -> here.put(c, new TreeMap<>(m)));
        List<Change> r = new ArrayList<>(recent);
        Map<Long, Ground> f = new LinkedHashMap<>(fresh);
        Map<Long, Found> changed = new HashMap<>(found);
        Map<Long, long[]> lies = new HashMap<>(laid);
        List<Loose> up = List.copyOf(aloft.values());
        List<Write.Piece> down = List.copyOf(landed);
        Map<Long, Map<Long, Optional<Mail>>> law = new TreeMap<>();
        rules.forEach((d2, t) -> law.put(d2, new TreeMap<>(t)));
        long[] holds = holding.stream().mapToLong(v -> v).toArray();
        Bytes.Writes d = due.write(), b = books.write();
        return o -> {
            o.writeLong(w);
            o.writeLong(before);
            o.writeInt(p.size());
            for (var e : p.entrySet()) { o.writeLong(e.getKey()); e.getValue().write(o); }
            o.writeInt(l.size());
            for (Step.Sent m : l) { o.writeLong(m.tick()); m.mail().write(o); }
            o.writeInt(k.size());
            for (Kept v : k) v.write(o);
            for (var table : List.of(a, lay, here)) {
                o.writeInt(table.size());
                for (var e : table.entrySet()) { o.writeLong(e.getKey()); o.writeInt(e.getValue().size()); for (var q : e.getValue().entrySet()) { o.writeLong(q.getKey()); o.writeBoolean(q.getValue()); } }
            }
            o.writeInt(r.size());
            for (Change c : r) { o.writeLong(c.tick); o.writeLong(c.at); o.writeInt(c.was); o.writeInt(c.now); }
            o.writeInt(f.size());
            for (var e : f.entrySet()) { o.writeLong(e.getKey()); Ground.write(o, e.getValue()); }
            o.writeInt(changed.size());
            for (var e : changed.entrySet()) { o.writeLong(e.getKey()); o.writeLong(e.getValue().tick); o.writeBoolean(e.getValue().strange); }
            o.writeInt(lies.size());
            for (var e : lies.entrySet()) { o.writeLong(e.getKey()); Bytes.longs(o, e.getValue()); }
            o.writeInt(up.size());
            for (Loose v : up) v.write(o);
            o.writeInt(down.size());
            for (Write.Piece v : down) v.write(o);
            Bytes.longs(o, holds);
            o.writeInt(law.size());
            for (var e : law.entrySet()) { o.writeLong(e.getKey()); o.writeInt(e.getValue().size()); for (var q : e.getValue().entrySet()) { o.writeLong(q.getKey()); o.writeBoolean(q.getValue().isPresent()); if (q.getValue().isPresent()) q.getValue().get().write(o); } }
            d.to(o);
            b.to(o);
        };
    }

    synchronized void read(DataInput i) throws IOException {
        world = i.readLong();
        past = i.readLong();
        for (int n = i.readInt(); n > 0; n--) { long c = i.readLong(); pages.put(c, Page.read(i)); told.add(c); }
        for (int n = i.readInt(); n > 0; n--) post(i.readLong(), laws.mail(i));
        for (int n = i.readInt(); n > 0; n--) { Kept k = laws.kept(i); for (long c : k.chunks()) kept.computeIfAbsent(c, x -> new ArrayList<>()).add(k); }
        for (int n = i.readInt(); n > 0; n--) { Map<Long, Boolean> m = new HashMap<>(); answers.put(i.readLong(), m); for (int k = i.readInt(); k > 0; k--) m.put(i.readLong(), i.readBoolean()); }
        for (int n = i.readInt(); n > 0; n--) { Map<Long, Boolean> m = new HashMap<>(); lays.put(i.readLong(), m); for (int k = i.readInt(); k > 0; k--) m.put(i.readLong(), i.readBoolean()); }
        for (int n = i.readInt(); n > 0; n--) { TreeMap<Long, Boolean> m = new TreeMap<>(); long c = i.readLong(); present.put(c, m); turned.add(c); for (int k = i.readInt(); k > 0; k--) m.put(i.readLong(), i.readBoolean()); }
        for (int n = i.readInt(); n > 0; n--) recent.add(new Change(i.readLong(), i.readLong(), i.readInt(), i.readInt()));
        for (int n = i.readInt(); n > 0; n--) fresh.put(i.readLong(), Ground.read(i));
        for (int n = i.readInt(); n > 0; n--) found.put(i.readLong(), new Found(i.readLong(), i.readBoolean()));
        for (int n = i.readInt(); n > 0; n--) laid.put(i.readLong(), Bytes.longs(i));
        for (int n = i.readInt(); n > 0; n--) { Loose v = Loose.read(i); aloft.put(v.piece(), v); }
        for (int n = i.readInt(); n > 0; n--) landed.add(Write.Piece.read(i));
        for (long v : Bytes.longs(i)) holding.add(v);
        for (int n = i.readInt(); n > 0; n--) { TreeMap<Long, Optional<Mail>> t = new TreeMap<>(); rules.put(i.readLong(), t); for (int k = i.readInt(); k > 0; k--) t.put(i.readLong(), i.readBoolean() ? Optional.of(laws.mail(i)) : Optional.empty()); ruled = true; }
        due.read(i);
        books.read(i);
    }
}
