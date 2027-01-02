package ua.zentix.laws.core;

import ua.zentix.laws.core.Laws.*;

import java.util.*;

/** The steps that are being worked, or wait for something. Each has its chunks for itself in its tick, and a chunk has one step a tick. Under the engine's lock. */
final class Jobs {
    static final class Job { final long tick; final Set<Long> own = new TreeSet<>(); boolean busy; Missing lacks; /** So many of what it asked are answered, and stay so. */ int answered; final Map<Object, Object> once = new HashMap<>(); private Job(long tick, long chunk) { this.tick = tick; own.add(chunk); } }

    private final Engine of;
    private final Map<Long, Map<Long, Job>> by = new HashMap<>();
    /** There was nothing to do, and nothing has come since that could change it. What a step sends on is none such: it comes to land that no look has settled yet. */
    private boolean none;
    private int waits;
    int busy;

    Jobs(Engine of) { this.of = of; }

    @Override public String toString() {
        StringBuilder s = new StringBuilder("none " + none + ", busy " + busy + ", waits " + waits);
        for (var t : by.entrySet()) for (Job j : new HashSet<>(t.getValue().values())) s.append("\n step ").append(j.tick).append(" of ").append(j.own.stream().map(c -> At.cx(c) + " " + At.cz(c)).toList()).append(j.busy ? " busy" : "").append(j.lacks == null ? "" : " lacks " + j.lacks.land.stream().map(c -> At.cx(c) + " " + At.cz(c) + (of.page(c, j.tick) == null ? "!" : "")).toList() + (j.lacks.own ? " as its own" : "") + j.lacks.asks);
        return s.toString();
    }

    /** Something has come. */
    void again() { none = false; waits = 0; }

    /** Found ready at the last look through all that is open: thousands that wait for a guard are not gone through again for each step. */
    private final ArrayDeque<Job> may = new ArrayDeque<>();

    /** The oldest work that may be done; in the trial any of it, by chance. */
    Job find() {
        for (boolean all = false; ; all = true) {
            for (Job j; of.chance == null && (j = may.peek()) != null; may.poll()) if (!j.busy && is(j) && ready(j)) return j;
            if (none || all && of.chance == null) { none = true; return null; }
            may.clear();
            for (var t : of.open().entrySet()) for (long c : t.getValue().keySet()) {
                if (!of.wait.settled(c, t.getKey())) continue;
                Job j = by.computeIfAbsent(t.getKey(), k -> new HashMap<>()).computeIfAbsent(c, k -> new Job(t.getKey(), c));
                if (!j.busy && ready(j)) may.add(j);
            }
            if (of.chance != null) return drawn();
        }
    }
    /** It has not been done or gone into another. */
    private boolean is(Job j) { Map<Long, Job> t = by.get(j.tick); return t != null && t.get(j.own.iterator().next()) == j; }

    private Job drawn() {
        List<Job> l = new ArrayList<>(may);
        may.clear();
        l.removeIf(j -> !is(j));
        none = l.isEmpty();
        if (none) return null;
        if (of.latest) { long t = l.stream().mapToLong(j -> j.tick).max().orElseThrow(); l.removeIf(j -> j.tick < t); }
        return l.get(of.chance.nextInt(l.size()));
    }

    private boolean ready(Job j) {
        Missing m = j.lacks;
        if (m != null) {
            for (; j.answered < m.asks.size(); j.answered++) if (of.answer(m.asks.get(j.answered).deed(), m.asks.get(j.answered).at()) == null) return false;
            for (long c : m.land) if (of.page(c, j.tick) == null) return false;
            if (m.own && !join(j, m.land)) return false;
        }
        // what comes to several chunks at once is answered once: all of them belong to the step
        for (Set<Long> more; !(more = beside(j)).isEmpty(); ) if (!join(j, more)) return false;
        for (long c : j.own) if (!of.wait.settled(c, j.tick)) return false;
        return true;
    }

    private Set<Long> beside(Job j) {
        Set<Long> s = new TreeSet<>();
        for (long c : j.own) for (Mail m : of.mail(c, j.tick)) for (long d : m.chunks()) if (!j.own.contains(d)) s.add(d);
        if (of.together) for (long c : of.open().getOrDefault(j.tick, Map.of()).keySet()) if (!j.own.contains(c) && of.wait.settled(c, j.tick)) s.add(c);
        return s;
    }

    /** Two steps that come to the same chunk in the same tick are one. */
    private boolean join(Job j, Collection<Long> land) {
        Map<Long, Job> here = by.get(j.tick);
        for (long c : land) if (here.containsKey(c) && here.get(c).busy) { waits++; return false; }
        for (long c : land) if (here.containsKey(c)) { j.own.addAll(here.get(c).own); if (here.get(c) != j) j.once.putAll(here.get(c).once); } else j.own.add(c);
        for (long c : j.own) here.put(c, j);
        return true;
    }

    private Job of(Step s) { return by.get(s.tick).get(s.own.iterator().next()); }

    void lacks(Step s, Missing m) {
        Job j = of(s);
        j.busy = false;
        j.lacks = m;
        j.answered = 0;
        busy--;
        none = false;
    }

    /** All it has asked is answered. */
    void again(Step s) {
        Job j = of(s);
        j.busy = false;
        j.lacks = null;
        busy--;
        none = false;
    }

    void done(Step s) {
        Map<Long, Job> t = by.get(s.tick);
        t.keySet().removeAll(s.own);
        if (t.isEmpty()) by.remove(s.tick);
        busy--;
        none &= waits == 0;
    }
}
