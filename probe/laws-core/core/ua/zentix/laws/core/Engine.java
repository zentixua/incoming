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
    private final Wait wait;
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
    /** What the game changed since the oldest tick that is not done: for land that is handed over late. */
    private final ArrayDeque<Change> recent = new ArrayDeque<>();
    final Due due = new Due();
    public final Books books = new Books();
    /** Milligrams our changes have added to land that was let go since. */
    private long past;

    private record Change(long tick, long at, short was, short now) {}
    /** A step that waits for something, or is being worked. */
    private static final class Job { final long tick; final Set<Long> own = new TreeSet<>(); boolean busy; Missing lacks; Job(long tick, long chunk) { this.tick = tick; own.add(chunk); } }
    private final Map<Long, Map<Long, Job>> jobs = new HashMap<>();
    private final Set<Long> wanted = new LinkedHashSet<>();
    private final Set<Ask> asked = new LinkedHashSet<>();

    /** For the measurement: steps done, steps begun in vain, looks at the waiting; nanoseconds under the lock by workers and by the world's thread. */
    public long steps, vain, looks, held, heldWorld;
    /** Something has come since the last look at the waiting; land has come or gone since. */
    private boolean stale = true, moved = true;
    /** For the trial: the order of work by chance, within what the rule allows. */
    public Random chance;
    /** For the trial, the worst order there is: of all that may be done always the latest. */
    public boolean latest;

    public Engine(Laws laws) { this(laws, Wait.Rule.ALL); }
    public Engine(Laws laws, Wait.Rule rule) { this.laws = laws; wait = new Wait(laws, rule); }

    // ---- what the world tells ----

    public synchronized void hear(Line line) {
        long z = System.nanoTime(), now = world + 1;
        switch (line) {
            case Line.Give(long in, Mail m) -> post(now + in, m);
            case Line.Set(long at, short was, long to, long saved) -> { recent.add(new Change(now, at, was, (short) to)); change(now, at, (short) to); }
            case Line.Present(long c, boolean is) -> present.computeIfAbsent(c, k -> new TreeMap<>()).put(now, is);
            case Line.Land l -> land(l);
            case Line.Answer(long d, long at, boolean k) -> { answers.computeIfAbsent(d, x -> new HashMap<>()).put(at, k); asked.remove(new Ask(d, at)); }
            case Line.Tick t -> { world = now; tidy(); }
            case Line.Wrote l -> { Write w = due.wrote(l, now); if (w != null) wrote(w, l.how(), now); }
            case Line.Saving s -> {}
        }
        // that a tick is over lets work begin, but what can still come where hangs on what is undone alone
        stale |= !(line instanceof Line.Tick);
        none = false;
        notifyAll();
        heldWorld += System.nanoTime() - z;
    }

    private void post(long tick, Mail m) { for (long c : m.chunks()) { List<Mail> l = mail.computeIfAbsent(tick, t -> new HashMap<>()).computeIfAbsent(c, k -> new ArrayList<>()); l.add(m); } }

    private void change(long tick, long at, short to) { told.add(At.chunk(at)); pages.computeIfPresent(At.chunk(at), (c, p) -> p.with(Page.game(tick), At.in(at), to)); }

    private void land(Line.Land l) {
        wanted.remove(l.chunk());
        moved = true;
        if (l.blocks() == null) { pages.put(l.chunk(), new Page(new short[0])); return; }
        short[] b = l.blocks().clone();
        List<Change> here = recent.stream().filter(c -> At.chunk(c.at) == l.chunk()).toList();
        for (Change c : here.reversed()) b[At.in(c.at)] = c.was;
        Page p = new Page(b);
        for (Change c : here) p = p.with(Page.game(c.tick), At.in(c.at), c.now);
        pages.put(l.chunk(), p);
        told.add(l.chunk());
    }

    /** What could not be written is a change of the game's from now on. */
    private void wrote(Write w, Write.How how, long tick) {
        switch (w.what()) {
            case TAKE, CLEAR -> {
                if (how == Write.How.KEPT) change(tick, w.at(), w.code());
                // it has burst or burnt, and the game still has it: that cannot be taken back, so it is named
                if (w.what() == Write.What.CLEAR && how != Write.How.DONE) books.move(w.deed(), Holder.SKY, Holder.GAME, Holder.KG, w.mg());
            }
            case LAY -> {
                if (how == Write.How.EMPTY || how == Write.How.KEPT) change(tick, w.at(), (short) 0);
                if (how == Write.How.GONE || how == Write.How.KEPT) books.move(w.deed(), Holder.GAME, Holder.ITEMS, Holder.KG, w.mg());
            }
            case DROP -> { if (how == Write.How.EMPTY) books.move(w.deed(), Holder.ITEMS, Holder.GAME, Holder.KG, w.mg()); }
        }
    }

    // ---- what a step asks, by any thread ----

    /** Null: not handed over, or something may still come to it before that tick. */
    Page page(long chunk, long tick) { return wait.settled(chunk, tick) ? pages.get(chunk) : null; }
    synchronized Boolean answer(long deed, long at) { Map<Long, Boolean> m = answers.get(deed); return m == null ? null : m.get(at); }
    public synchronized boolean present(long chunk, long tick) { TreeMap<Long, Boolean> m = present.get(chunk); var e = m == null ? null : m.floorEntry(tick); return e != null && e.getValue(); }
    synchronized boolean lost(Write.Piece p, long tick) { return due.lost(p, tick); }
    synchronized List<Kept> kept(long chunk) { return kept.getOrDefault(chunk, List.of()); }

    // ---- workers ----

    /** Takes one step if there is one to take. False: nothing can be done now. */
    public boolean work() {
        Step s = next();
        if (s == null) return false;
        try { laws.step(s); } catch (Missing m) { lacks(s, m); return true; }
        done(s);
        return true;
    }

    private synchronized Step next() {
        long z = System.nanoTime();
        if (latest) look();
        Job j = find();
        if (j == null && stale && !mail.isEmpty() && mail.firstKey() <= world && worth()) { look(); j = find(); }
        held += System.nanoTime() - z;
        if (j == null) return null;
        j.busy = true;
        busy++;
        // twice the same mail is there twice, but one that lies in several chunks is there once
        Set<Mail> in = Collections.newSetFromMap(new IdentityHashMap<>());
        for (long c : j.own) in.addAll(mail.get(j.tick).getOrDefault(c, List.of()));
        List<Mail> l = new ArrayList<>(in);
        if (l.size() > 1) { Map<Mail, byte[]> says = new IdentityHashMap<>(); for (Mail m : l) says.put(m, Bytes.of(m::write)); l.sort((a, b) -> Arrays.compareUnsigned(says.get(a), says.get(b))); }
        return new Step(this, j.tick, Set.copyOf(j.own), l);
    }

    /** The oldest work that may be done: what the workers of the trial take by chance is taken by chance among all of it. */
    private Job find() {
        if (none) return null;
        Job j = find0();
        none = j == null;
        return j;
    }
    /** There was nothing to do, and nothing has come since that could change it. What a step sends on is none such: it comes to land that no look has settled yet. */
    private boolean none;

    private Job find0() {
        List<Job> may = chance == null ? null : new ArrayList<>();
        for (var t : mail.headMap(world, true).entrySet()) for (long c : t.getValue().keySet()) {
            if (!wait.settled(c, t.getKey())) continue;
            Job j = jobs.computeIfAbsent(t.getKey(), k -> new HashMap<>()).computeIfAbsent(c, k -> new Job(t.getKey(), c));
            if (j.busy || !ready(j)) continue;
            if (may == null) return j;
            may.add(j);
        }
        if (may == null) return null;
        // one may have gone into another meanwhile
        may.removeIf(j -> jobs.get(j.tick).get(j.own.iterator().next()) != j);
        if (latest && !may.isEmpty()) { long t = may.stream().mapToLong(j -> j.tick).max().orElseThrow(); may.removeIf(j -> j.tick < t); }
        return may.isEmpty() ? null : may.get(chance.nextInt(may.size()));
    }

    private boolean ready(Job j) {
        for (long c : j.own) if (!wait.settled(c, j.tick)) return false;
        Missing m = j.lacks;
        if (m == null) return true;
        if (!m.asks.isEmpty()) { for (Ask a : m.asks) if (answer(a.deed(), a.at()) == null) return false; return true; }
        for (long c : m.land) if (page(c, j.tick) == null) return false;
        return !m.own || join(j, m.land);
    }

    /** Two steps that come to the same chunk in the same tick are one. */
    private boolean join(Job j, Collection<Long> land) {
        Map<Long, Job> here = jobs.get(j.tick);
        for (long c : land) if (here.containsKey(c) && here.get(c).busy) { joins++; return false; }
        for (long c : land) if (here.containsKey(c)) j.own.addAll(here.get(c).own); else j.own.add(c);
        for (long c : j.own) here.put(c, j);
        j.lacks = null;
        return ready(j);
    }

    private synchronized void lacks(Step s, Missing m) {
        Job j = job(s);
        j.busy = false;
        busy--;
        j.lacks = m;
        none = false;
        vain++;
        // with what lies round it, for whoever needs this needs that next, and what is read shortens the wait
        for (long c : m.land) if (!pages.containsKey(c)) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) { long n = At.chunk(At.cx(c) + x, At.cz(c) + z); if (!pages.containsKey(n)) wanted.add(n); }
        asked.addAll(m.asks);
        notifyAll();
    }
    private Job job(Step s) { return jobs.get(s.tick).get(s.own.iterator().next()); }

    private synchronized void done(Step s) {
        long z = System.nanoTime();
        busy--;
        Map<Long, List<Mail>> t = mail.get(s.tick);
        t.keySet().removeAll(s.own);
        if (t.isEmpty()) mail.remove(s.tick);
        jobs.get(s.tick).keySet().removeAll(s.own);
        if (jobs.get(s.tick).isEmpty()) jobs.remove(s.tick);
        for (var e : s.sets.entrySet()) { told.add(At.chunk(e.getKey())); pages.compute(At.chunk(e.getKey()), (c, p) -> p.with(Page.ours(s.tick), At.in(e.getKey()), e.getValue())); }
        for (Kept k : s.dropped) for (long c : k.chunks()) kept.computeIfPresent(c, (x, l) -> { List<Kept> n = new ArrayList<>(l); n.remove(k); return n.isEmpty() ? null : n; });
        for (Kept k : s.put) for (long c : k.chunks()) kept.merge(c, List.of(k), (a, b) -> { List<Kept> n = new ArrayList<>(a); n.addAll(b); return n; });
        for (Step.Sent m : s.sent) post(m.tick(), m.mail());
        for (Step.Moved m : s.moved) books.move(m.deed(), m.from(), m.to(), m.kind(), m.amount());
        for (Write w : s.writes) { Due.Early e = due.add(w); if (e != null) wrote(w, e.how(), e.tick()); }
        steps++;
        stale = true;
        none &= joins == 0;
        notifyAll();
        held += System.nanoTime() - z;
    }

    /** An old look is only too careful, so a new one is taken when nobody works, or when looking has cost less than a tenth of the time since. That says when it is done, never what comes out. */
    private boolean worth() { return busy == 0 || System.nanoTime() - looked > 10 * cost; }
    private int busy, joins;
    private long looked, cost;

    private void look() {
        long z = System.nanoTime();
        looks++;
        none = false;
        joins = 0;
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
        while (!recent.isEmpty() && recent.peek().tick < f) recent.poll();
        for (TreeMap<Long, Boolean> m : present.values()) { Long k = m.floorKey(f); if (k != null) m.headMap(k, false).clear(); }
        told.removeIf(c -> { Page p = pages.computeIfPresent(c, (k, q) -> q.since(Page.game(Math.min(f, due.oldest(k))), laws)); return p == null || !p.told(); });
        if (!idle()) return;
        // with nothing under way the land is the game's alone again; what the laws keep stays, and the deed's answers with it
        for (Page p : pages.values()) past += p.added(laws);
        pages.clear();
        moved = true;
        due.forget();
        Set<Long> still = new HashSet<>();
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
    synchronized long hand(Write.Piece p) { return due.hand.get(p); }
    /** Whether the game changed that block after the tick at which we took it or laid something there. */
    synchronized boolean gameChanged(Write w) { Page p = pages.get(At.chunk(w.at())); return p != null && p.changed(At.in(w.at()), Page.ours(w.tick())); }

    public synchronized long world() { return world; }
    public synchronized long behind() { return world - floor() + 1; }
    public synchronized boolean idle() { return mail.isEmpty() && due.isEmpty(); }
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

    synchronized void write(DataOutput o) throws IOException {
        o.writeLong(world);
        o.writeLong(past);
        o.writeInt(pages.size());
        for (var e : pages.entrySet()) { o.writeLong(e.getKey()); e.getValue().write(o); }
        List<Object[]> l = new ArrayList<>();
        for (var t : mail.entrySet()) for (Mail m : once(t.getValue().values())) l.add(new Object[]{t.getKey(), m});
        o.writeInt(l.size());
        for (Object[] m : l) { o.writeLong((Long) m[0]); ((Mail) m[1]).write(o); }
        Set<Kept> k = once(kept.values());
        o.writeInt(k.size());
        for (Kept v : k) v.write(o);
        o.writeInt(answers.size());
        for (var d : answers.entrySet()) { o.writeLong(d.getKey()); o.writeInt(d.getValue().size()); for (var a : d.getValue().entrySet()) { o.writeLong(a.getKey()); o.writeBoolean(a.getValue()); } }
        o.writeInt(present.size());
        for (var c : present.entrySet()) { o.writeLong(c.getKey()); o.writeInt(c.getValue().size()); for (var a : c.getValue().entrySet()) { o.writeLong(a.getKey()); o.writeBoolean(a.getValue()); } }
        o.writeInt(recent.size());
        for (Change c : recent) { o.writeLong(c.tick); o.writeLong(c.at); o.writeShort(c.was); o.writeShort(c.now); }
        due.write(o);
        books.write(o);
    }

    synchronized void read(DataInput i) throws IOException {
        world = i.readLong();
        past = i.readLong();
        for (int n = i.readInt(); n > 0; n--) { long c = i.readLong(); pages.put(c, Page.read(i)); told.add(c); }
        for (int n = i.readInt(); n > 0; n--) post(i.readLong(), laws.mail(i));
        for (int n = i.readInt(); n > 0; n--) { Kept k = laws.kept(i); for (long c : k.chunks()) kept.computeIfAbsent(c, x -> new ArrayList<>()).add(k); }
        for (int n = i.readInt(); n > 0; n--) { Map<Long, Boolean> m = new HashMap<>(); answers.put(i.readLong(), m); for (int k = i.readInt(); k > 0; k--) m.put(i.readLong(), i.readBoolean()); }
        for (int n = i.readInt(); n > 0; n--) { TreeMap<Long, Boolean> m = new TreeMap<>(); present.put(i.readLong(), m); for (int k = i.readInt(); k > 0; k--) m.put(i.readLong(), i.readBoolean()); }
        for (int n = i.readInt(); n > 0; n--) recent.add(new Change(i.readLong(), i.readLong(), i.readShort(), i.readShort()));
        due.read(i);
        books.read(i);
    }
}
