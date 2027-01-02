package ua.zentix.laws.core;

import ua.zentix.laws.core.Laws.*;

import java.io.*;
import java.util.*;

/**
 * The account of all that runs. The world's thread tells it what happened ({@link #hear}), workers take steps and hand in their answers ({@link #work}), the world's thread does what is due ({@link #due()}).
 * Its state is a handful of tables of things that never change themselves; every way in holds one lock for as long as a table is changed, and no law is worked under it.
 */
public final class Engine {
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
    private final Map<Long, Map<Long, Boolean>> answers = new HashMap<>();
    /** When a chunk came into memory or left it, by the tick. */
    private final Map<Long, TreeMap<Long, Boolean>> present = new HashMap<>();
    /** Those of them that say more than that it is there. */
    private final Set<Long> turned = new HashSet<>();
    /** What the game changed since the oldest tick that is not done: for land that is handed over late. */
    private final ArrayDeque<Change> recent = new ArrayDeque<>();
    final Due due = new Due();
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

    public synchronized void hear(Line line) {
        long z = System.nanoTime(), now = world + 1;
        switch (line) {
            case Line.Give(long in, Mail m) -> { post(now + in, m); wait.told(now + in); }
            case Line.Set(long at, int was, Held to, long saved) -> { recent.add(new Change(now, at, was, to.code())); change(now, at, to.code()); wait.told(now); }
            case Line.Present(long c, boolean is, long t) -> { present.computeIfAbsent(c, k -> new TreeMap<>()).put(now, is); turned.add(c); }
            case Line.Land l -> land(l);
            // the first answer stands: a step may have gone by it
            case Line.Answer(long d, long at, boolean k) -> { answers.computeIfAbsent(d, x -> new HashMap<>()).putIfAbsent(at, k); asked.remove(new Ask(d, at)); }
            case Line.Tick t -> { changed(now); world = now; tidy(); }
            case Line.LetGo g -> letGo();
            case Line.Found(long c, long saved, long opened) -> found(c, now, opened);
            case Line.Rests r -> {}
            case Line.Wrote l -> { Write w = due.wrote(l, now); if (w != null) wrote(w, l.how(), now); }
            case Line.Saving s -> {}
        }
        // that a tick is over lets work begin, but what can still come where hangs on what is undone alone
        stale |= !(line instanceof Line.Tick);
        jobs.again();
        notifyAll();
        heldWorld += System.nanoTime() - z;
    }

    private void post(long tick, Mail m) { for (long c : m.chunks()) { List<Mail> l = mail.computeIfAbsent(tick, t -> new HashMap<>()).computeIfAbsent(c, k -> new ArrayList<>()); l.add(m); } }

    private void change(long tick, long at, int to) {
        if (!pages.containsKey(At.chunk(at))) return;
        if (tick > world) { now.computeIfAbsent(At.chunk(at), c -> new HashMap<>()).put(At.in(at), to); return; }
        // the log is played again, and the step that asked for this write comes after it
        told.add(At.chunk(at));
        pages.computeIfPresent(At.chunk(at), (c, p) -> p.with(Page.game(tick), Map.of(At.in(at), to), laws));
    }

    /** What the game has changed in the tick that is not over: no step may ask for that yet, and a mod may fill a whole chunk in one, so it goes into the pages all at once. */
    private final Map<Long, Map<Integer, Integer>> now = new HashMap<>();
    private void changed(long tick) {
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
        synchronized (this) {
            var e = fresh.entrySet().stream().filter(f -> !looking.contains(f.getKey())).findFirst().orElse(null);
            if (e == null) return false;
            chunk = e.getKey();
            g = e.getValue();
            looking.add(chunk);
        }
        Page.Seen seen = Page.Seen.of(g, laws);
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
            jobs.again();
            notifyAll();
            return true;
        }
    }
    private final Set<Long> looking = new HashSet<>();

    /** What could not be written is a change of the game's from now on. */
    private void wrote(Write w, Write.How how, long tick) {
        switch (w.what()) {
            case TAKE, CLEAR -> {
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
            case DROP -> { if (how == Write.How.EMPTY) { books.move(w.deed(), Holder.ITEMS, Holder.GAME, Holder.KG, laws.mg(w.code())); books.move(w.deed(), Holder.GAME, Holder.WHOLE, Holder.KG, laws.mg(w.code()) - w.mg()); } }
        }
    }

    /** Land that was found changed: when, and whether it had never been handed over, so that no step can have asked for it. Until nothing older than that is left to do. */
    private record Found(long tick, boolean strange) {}
    private final Map<Long, Found> found = new HashMap<>();

    private void found(long c, long now, long opened) {
        boolean strange = !pages.containsKey(c) && !fresh.containsKey(c);
        found.put(c, new Found(strange ? Math.min(opened, now) : now, strange));
        due.lose(c, now);
        for (Write w : due.spared(c, now)) spared(w, now);
    }

    /** It is not taken, whenever its step comes to say so: the same as if a guard had kept it at the moment the land was found. */
    private void spared(Write w, long then) { wrote(w, gameChanged(w, then) ? Write.How.GONE : Write.How.KEPT, then); }
    /** Whether the land has been found since that was to be done. */
    synchronized boolean foundSince(Write w) { Found f = found.get(At.chunk(w.at())); return f != null && w.tick() <= f.tick; }

    // ---- what a step asks, by any thread ----

    /** Null: not handed over, or something may still come to it before that tick. */
    Page page(long chunk, long tick) { return wait.settled(chunk, tick) ? pages.get(chunk) : null; }
    /** What came to a chunk in a tick. */
    List<Mail> mail(long chunk, long tick) { return mail.getOrDefault(tick, Map.of()).getOrDefault(chunk, List.of()); }
    NavigableMap<Long, Map<Long, List<Mail>>> open() { return mail.headMap(world, true); }
    synchronized Boolean answer(long deed, long at) { Map<Long, Boolean> m = answers.get(deed); return m == null ? null : m.get(at); }
    public synchronized boolean present(long chunk, long tick) { TreeMap<Long, Boolean> m = present.get(chunk); var e = m == null ? null : m.floorEntry(tick); return e != null && e.getValue(); }
    synchronized boolean lost(Write.Piece p, long tick) { return due.lost(p, tick); }
    synchronized List<Kept> kept(long chunk) { return kept.getOrDefault(chunk, List.of()); }

    // ---- workers ----

    /** Takes one step if there is one to take. False: nothing can be done now. */
    public boolean work() {
        if (unfolds()) return true;
        Step s = next();
        if (s == null) return false;
        try { laws.step(s); } catch (Missing m) { lacks(s, m); return true; } catch (RuntimeException | StackOverflowError | AssertionError e) {
            // a law that fails fails for the same question again, so what came there ends there, by name, and all else goes on
            s = s.ended();
            synchronized (this) { faults++; fault = e; }
        }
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
        if (l.size() > 1) { Map<Mail, byte[]> says = new IdentityHashMap<>(); for (Mail m : l) says.put(m, Bytes.of(m::write)); l.sort((a, b) -> Arrays.compareUnsigned(says.get(a), says.get(b))); }
        // what was on its way to land nobody here ever saw as it was then is over
        List<Mail> over = new ArrayList<>();
        if (!found.isEmpty()) for (Mail m : l) for (long c : m.chunks()) { Found f = found.get(c); if (f != null && f.strange && j.tick <= f.tick) { over.add(m); break; } }
        if (!over.isEmpty()) { Set<Mail> no = Collections.newSetFromMap(new IdentityHashMap<>()); no.addAll(over); l.removeIf(no::contains); }
        Step s = new Step(this, j.tick, Set.copyOf(j.own), l);
        s.over(over);
        return s;
    }

    private synchronized void lacks(Step s, Missing m) {
        jobs.lacks(s, m);
        vain++;
        // with what lies round it, for whoever needs this needs that next, and what is read shortens the wait
        for (long c : m.land) if (!pages.containsKey(c)) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) { long n = At.chunk(At.cx(c) + x, At.cz(c) + z); if (!pages.containsKey(n) && !fresh.containsKey(n)) wanted.add(n); }
        for (Ask a : m.asks) if (answer(a.deed(), a.at()) == null) asked.add(a);
        notifyAll();
    }

    private synchronized void done(Step s) {
        long z = System.nanoTime();
        Map<Long, List<Mail>> t = mail.get(s.tick);
        t.keySet().removeAll(s.own);
        if (t.isEmpty()) mail.remove(s.tick);
        jobs.done(s);
        Map<Long, Map<Integer, Integer>> by = new HashMap<>();
        for (var e : s.sets.entrySet()) by.computeIfAbsent(At.chunk(e.getKey()), c -> new HashMap<>()).put(At.in(e.getKey()), e.getValue());
        by.forEach((c, m) -> { told.add(c); pages.compute(c, (k, p) -> p.with(Page.ours(s.tick), m, laws)); });
        for (Kept k : s.dropped) for (long c : k.chunks()) kept.computeIfPresent(c, (x, l) -> { List<Kept> n = new ArrayList<>(l); n.remove(k); return n.isEmpty() ? null : n; });
        for (Kept k : s.put) for (long c : k.chunks()) kept.merge(c, List.of(k), (a, b) -> { List<Kept> n = new ArrayList<>(a); n.addAll(b); return n; });
        for (Step.Sent m : s.sent) post(m.tick(), m.mail());
        for (Step.Moved m : s.moved) books.move(m.deed(), m.from(), m.to(), m.kind(), m.amount());
        for (Write w : s.writes) {
            Due.Early e = due.add(w);
            if (e != null) wrote(w, e.how(), e.tick());
            else if (Due.spares(w, Long.MAX_VALUE) && foundSince(w)) { long then = found.get(At.chunk(w.at())).tick; due.spare(w, then); spared(w, then); }
        }
        steps++;
        stale = true;
        notifyAll();
        held += System.nanoTime() - z;
    }

    /** An old look is only too careful, so a new one is taken when nobody works, or when looking has cost less than a tenth of the time since. That says when it is done, never what comes out. */
    private boolean worth() { return jobs.busy == 0 || System.nanoTime() - looked > 10 * cost; }
    private long looked, cost;

    private void look() {
        long z = System.nanoTime();
        looks++;
        jobs.again();
        stale = false;
        if (moved) wait.land(pages.keySet());
        moved = false;
        List<Wait.Undone> l = new ArrayList<>();
        for (var t : mail.entrySet()) for (var c : t.getValue().entrySet()) { double r = 0, h = 0; for (Mail m : c.getValue()) { r = Math.max(r, laws.range(m)); h = Math.max(h, laws.head(m)); } l.add(new Wait.Undone(c.getKey(), t.getKey(), r, h)); }
        Set<Long> bound = new HashSet<>();
        for (var k : kept.entrySet()) for (Kept v : k.getValue()) if (v.chunks().length > 1) bound.add(k.getKey());
        for (var t : mail.values()) for (List<Mail> v : t.values()) for (Mail m : v) if (m.chunks().length > 1) for (long c : m.chunks()) bound.add(c);
        wait.look(l, pages, bound);
        looked = System.nanoTime();
        cost = looked - z;
    }

    /** The oldest tick that anything undone, or not written, still speaks of. */
    private long floor() { return Math.min(world + 1, mail.isEmpty() ? Long.MAX_VALUE : mail.firstKey()); }

    private void tidy() {
        long f = floor();
        if (world % 20 == 0) forget(f);
        found.values().removeIf(x -> x.tick < f);
        // what is not looked through yet still needs them
        while (fresh.isEmpty() && !recent.isEmpty() && recent.peek().tick < f) recent.poll();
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
        if (world % 20 == 0) told.removeIf(c -> { Page p = pages.computeIfPresent(c, (k, q) -> q.since(Page.game(Math.min(f, due.oldest(k))), laws)); return p == null || !p.told(); });
    }

    /** What no step can ask for any more. */
    private void forget(long tick) { kept.replaceAll((c, l) -> l.stream().allMatch(k -> k.until() >= tick) ? l : l.stream().filter(k -> k.until() >= tick).toList()); kept.values().removeIf(List::isEmpty); }

    /** Whether there is land to be let go. */
    synchronized boolean holds() { return still() && (!due.holds(pages.keySet()) || !fresh.isEmpty() || kept.values().stream().anyMatch(l -> l.stream().anyMatch(k -> k.until() < world))); }

    /** What the laws keep of it stays, and the deed's answers with it; so does land something is still to be written to, for no copy of it says what it will be. */
    private void letGo() {
        // only when the log is played again is there anything left to do here
        while (!still()) if (!work()) throw new IllegalStateException("the log does not come to where it once was");
        forget(world);
        pages.entrySet().removeIf(e -> { if (due.holds(Set.of(e.getKey()))) return false; past += e.getValue().added(laws); return true; });
        now.clear();
        fresh.clear();
        moved = true;
        due.forget();
        Set<Long> still = due.deeds();
        kept.values().forEach(l -> l.forEach(k -> still.add(k.deed())));
        answers.keySet().retainAll(still);
        books.close(still);
    }

    // ---- what the world asks ----

    /** Chunks a step waits for, and blocks a guard is to be asked about. */
    public synchronized List<Long> wanted() { return List.copyOf(wanted); }
    public synchronized List<Ask> asked() { return List.copyOf(asked); }
    synchronized List<Write> due() { return due.all(); }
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
        StringBuilder s = new StringBuilder("world " + world + ", due " + due.all().stream().limit(4).toList() + ", wanted " + wanted.size() + ", asked " + asked + "\n" + jobs);
        for (var t : mail.entrySet()) for (var c : t.getValue().entrySet()) if (t.getKey() < world) s.append("\n ").append(t.getKey()).append(" at ").append(At.cx(c.getKey())).append(' ').append(At.cz(c.getKey())).append(wait.settled(c.getKey(), t.getKey()) ? " settled " : " not settled ").append(c.getValue());
        return s.toString();
    }

    /** Chunks that something is still to be written to. */
    public synchronized Set<Long> owed() { return due.chunks(); }
    /** Those anything here is still done for. */
    public synchronized Set<Long> deeds() {
        Set<Long> s = due.deeds();
        for (var t : mail.values()) for (List<Mail> l : t.values()) for (Mail m : l) s.add(m.deed());
        for (List<Kept> l : kept.values()) for (Kept k : l) s.add(k.deed());
        return s;
    }
    public synchronized long world() { return world; }
    public synchronized long behind() { return world - floor() + 1; }
    public synchronized boolean idle() { return mail.isEmpty() && due.isEmpty(); }
    /** Nothing is on its way; all there may be is what waits to be written, for land that is not in memory as long as it takes. */
    public synchronized boolean still() { return mail.isEmpty(); }
    public synchronized void rest(long ms) throws InterruptedException { wait(ms); }

    /** The books against what is there: nought each, whatever still runs. Milligrams of blocks; then all kinds of what flies. */
    public synchronized long[] audit() {
        long[] off = new long[1 + Holder.KINDS];
        off[0] = past - books.has(Holder.BLOCKS, Holder.KG);
        for (Page p : pages.values()) off[0] += p.added(laws);
        for (Kept k : once(kept.values())) off[0] -= laws.lacks(k);
        for (int k = 0; k < Holder.KINDS; k++) off[1 + k] = -books.has(Holder.PIECES, k);
        for (var t : mail.values()) for (Mail m : once(t.values())) for (int k = 0; k < Holder.KINDS; k++) off[1 + k] += laws.has(m, k);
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
        Map<Long, Map<Long, Boolean>> a = new HashMap<>(), here = new HashMap<>();
        answers.forEach((d, m) -> a.put(d, new HashMap<>(m)));
        present.forEach((c, m) -> here.put(c, new TreeMap<>(m)));
        List<Change> r = new ArrayList<>(recent);
        Map<Long, Ground> f = new LinkedHashMap<>(fresh);
        Map<Long, Found> changed = new HashMap<>(found);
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
            for (var table : List.of(a, here)) {
                o.writeInt(table.size());
                for (var e : table.entrySet()) { o.writeLong(e.getKey()); o.writeInt(e.getValue().size()); for (var q : e.getValue().entrySet()) { o.writeLong(q.getKey()); o.writeBoolean(q.getValue()); } }
            }
            o.writeInt(r.size());
            for (Change c : r) { o.writeLong(c.tick); o.writeLong(c.at); o.writeInt(c.was); o.writeInt(c.now); }
            o.writeInt(f.size());
            for (var e : f.entrySet()) { o.writeLong(e.getKey()); Ground.write(o, e.getValue()); }
            o.writeInt(changed.size());
            for (var e : changed.entrySet()) { o.writeLong(e.getKey()); o.writeLong(e.getValue().tick); o.writeBoolean(e.getValue().strange); }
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
        for (int n = i.readInt(); n > 0; n--) { TreeMap<Long, Boolean> m = new TreeMap<>(); long c = i.readLong(); present.put(c, m); turned.add(c); for (int k = i.readInt(); k > 0; k--) m.put(i.readLong(), i.readBoolean()); }
        for (int n = i.readInt(); n > 0; n--) recent.add(new Change(i.readLong(), i.readLong(), i.readInt(), i.readInt()));
        for (int n = i.readInt(); n > 0; n--) fresh.put(i.readLong(), Ground.read(i));
        for (int n = i.readInt(); n > 0; n--) found.put(i.readLong(), new Found(i.readLong(), i.readBoolean()));
        due.read(i);
        books.read(i);
    }
}
