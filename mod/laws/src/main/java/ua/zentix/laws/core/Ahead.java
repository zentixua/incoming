package ua.zentix.laws.core;

import ua.zentix.laws.core.Laws.*;

import java.util.*;

/**
 * What is on its way is worked before its time by whoever has nothing else to do: steps as they would be if nothing came between, on copies, and nothing of them gets into the account. All that stays is what the laws remember by themselves, answers named by what
 * they hang on, so what is foretold wrongly has cost time and nothing else. Guards are not asked: that is done at the moment itself.
 */
final class Ahead {
    private final Engine of;
    /** What was played through or is just now, by its mails; with the land it was played on. */
    private final List<Played> played = new ArrayList<>();
    /** Something has come or gone since the last look at what lies ahead; and when it may be looked at again. */
    private boolean stale = true;
    private long again;
    /** Found at the last look and not begun yet. */
    private final ArrayDeque<Group> todo = new ArrayDeque<>();

    private static final class Played { final Set<Mail> mail; Map<Long, Page> land; long cost, when; Played(Set<Mail> mail) { this.mail = mail; } }
    private static final class Group { final Set<Mail> mail = Collections.newSetFromMap(new IdentityHashMap<>()); final TreeMap<Long, List<Mail>> by = new TreeMap<>(); Group in; Group root() { Group g = this; while (g.in != null) g = g.in; return g; } }

    Ahead(Engine of) { this.of = of; }

    void changed() { stale = true; }

    /** False: there is nothing to foresee. */
    boolean work() {
        Group g;
        Played p;
        synchronized (of) {
            long now = System.nanoTime();
            if (todo.isEmpty()) {
                if (!stale || now < again) return false;
                next(now);
                // looking costs a tenth of the time at most
                again = System.nanoTime() + 10 * (System.nanoTime() - now);
            }
            do g = todo.poll(); while (g != null && g.by.lastKey() <= of.world());
            if (g == null) return false;
            played.add(p = new Played(g.mail));
        }
        long began = System.nanoTime();
        Sim s = new Sim();
        T.say("AHEAD begins " + g.by.keySet() + " world " + of.world() + " mails " + g.mail.size());
        boolean over = true;
        try { over = play(g, s); } catch (Missing m) { of.wants(m.land); T.say("AHEAD lacks land " + m.land.size()); } catch (RuntimeException | StackOverflowError | AssertionError e) { /* it fails again at its moment, and is told then */ }
        T.say("AHEAD ends over=" + over + " ms " + (System.nanoTime() - began) / 1000000);
        synchronized (of) { p.when = System.nanoTime(); p.cost = p.when - began; p.land = s.read; stale = true; if (!over) played.remove(p); }
        return true;
    }

    /** What lies so near each other that one building may have to do with both is one. Under the engine's lock. */
    private void next(long now) {
        Map<Long, Group> at = new HashMap<>();
        Map<Mail, Group> in = new IdentityHashMap<>();
        // what comes in the very next tick is asked for itself in a moment, and what comes before it may still be under way
        for (var t : of.coming().entrySet()) if (t.getKey() > of.world() + 1) for (List<Mail> l : t.getValue().values()) for (Mail m : l) {
            int r = of.laws.ahead(m);
            if (r < 0 || in.containsKey(m)) continue;
            Group g = new Group();
            in.put(m, g);
            g.mail.add(m);
            g.by.computeIfAbsent(t.getKey(), k -> new ArrayList<>()).add(m);
            int c = r + 15 >> 4;
            for (long k : m.chunks()) for (int x = -c; x <= c; x++) for (int z = -c; z <= c; z++) {
                Group o = at.putIfAbsent(At.chunk(At.cx(k) + x, At.cz(k) + z), g), a = g.root();
                if (o == null || (o = o.root()) == a) continue;
                Group big = o.mail.size() > a.mail.size() ? o : a, small = big == o ? a : o;
                small.in = big;
                big.mail.addAll(small.mail);
                small.by.forEach((tick, ms) -> big.by.computeIfAbsent(tick, q -> new ArrayList<>()).addAll(ms));
            }
        }
        played.removeIf(p -> p.land != null && Collections.disjoint(p.mail, in.keySet()));
        Map<Mail, List<Played>> by = new IdentityHashMap<>();
        for (Played p : played) for (Mail m : p.mail) by.computeIfAbsent(m, k -> new ArrayList<>(1)).add(p);
        boolean later = false;
        Set<Group> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Group i : in.values()) {
            Group g = i.root();
            if (!seen.add(g)) continue;
            Played last = null;
            boolean runs = false;
            Set<Played> its = Collections.newSetFromMap(new IdentityHashMap<>());
            for (Mail m : g.mail) its.addAll(by.getOrDefault(m, List.of()));
            for (Played p : its) { runs |= p.land == null; if (last == null || p.when > last.when) last = p; }
            if (runs) continue;
            if (last == null) { todo.add(g); continue; }
            // anew if something else has come or the land is another: what stays the same the laws remember. Half the time of those who have nothing else to do
            if (last.mail.containsAll(g.mail) && last.land.entrySet().stream().allMatch(e -> of.now(e.getKey()) == e.getValue())) continue;
            if (now - last.when < last.cost) { later = true; continue; }
            played.removeAll(its);
            todo.add(g);
        }
        // what comes first is worked first
        List<Group> order = new ArrayList<>(todo);
        order.sort(Comparator.comparingLong(g -> g.by.firstKey()));
        todo.clear();
        todo.addAll(order);
        stale = later;
    }

    /** @return whether it came to its end: what is due comes first, and then this is begun anew, with the answers it has found so far */
    private boolean play(Group g, Sim s) {
        TreeMap<Long, List<Mail>> by = new TreeMap<>(g.by);
        while (!by.isEmpty()) {
            if (of.hasWork()) return false;
            var e = by.pollFirstEntry();
            List<Mail> l = e.getValue();
            Engine.sort(l);
            Step step = new Step(s, e.getKey(), new TreeSet<>(), l);
            for (Mail m : l) step.own(Arrays.stream(m.chunks()).boxed().toList());
            of.laws.step(step);
            s.take(step);
            for (Step.Sent m : step.sent) if (of.laws.ahead(m.mail()) >= 0) by.computeIfAbsent(m.tick(), k -> new ArrayList<>()).add(m.mail());
        }
        return true;
    }

    /** The account as it will be: what it is now, and over it what these steps have done. */
    private final class Sim implements Land {
        final Map<Long, Page> read = new HashMap<>();
        private final Map<Long, Page> then = new HashMap<>();
        private final Map<Long, List<Kept>> kept = new HashMap<>();

        @Override public Laws laws() { return of.laws; }
        @Override public Page page(long c, long tick) { Page p = then.get(c); if (p == null && (p = of.now(c)) != null) { read.put(c, p); then.put(c, p); } else if (p == null) read.put(c, null); return p; }
        @Override public List<Kept> kept(long c) { return kept.computeIfAbsent(c, of::kept); }
        @Override public Boolean answer(Ask a) { return false; }
        @Override public boolean present(long c, long tick) { return false; }
        @Override public boolean lost(Write.Piece p, long tick) { return of.lost(p, tick); }
        @Override public boolean loose(long at, int code, long tick) { return of.loose(at, code, tick); }
        @Override public List<Mail> rules(long tick) { return of.rules(tick); }
        @Override public boolean falls(long deed) { return of.falls(deed); }
        @Override public void share(List<Runnable> work) { of.share(work); }
        @Override public boolean owns(Set<Long> own, Collection<Long> more) { own.addAll(more); return true; }

        void take(Step s) {
            Engine.byChunk(s).forEach((c, m) -> then.put(c, page(c, s.tick).with(Page.ours(s.tick), m, of.laws)));
            for (Kept k : s.dropped) for (long c : k.chunks()) { List<Kept> n = new ArrayList<>(kept(c)); n.remove(k); kept.put(c, n); }
            for (Kept k : s.put) for (long c : k.chunks()) { List<Kept> n = new ArrayList<>(kept(c)); n.add(k); kept.put(c, n); }
        }
    }
}
