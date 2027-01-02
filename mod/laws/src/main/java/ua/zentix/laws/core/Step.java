package ua.zentix.laws.core;

import ua.zentix.laws.core.Laws.*;

import java.util.*;

/**
 * One island's way from a tick to the next: what came to it, the world as it stood just before, and what follows. A law reads and says here and touches nothing else, so a step that lacks something is dropped and done again.
 * What is read anywhere is as it stood before this tick's own answers; what is written lies in the step's own chunks; what is sent comes a tick later at the earliest.
 */
public final class Step implements Sees {
    public final long tick;
    /** What came, in an order that hangs on what it says alone. */
    public final List<Mail> mail;
    final Set<Long> own;
    private final Land of;
    private final Map<Long, View> seen = new java.util.concurrent.ConcurrentHashMap<>();
    final Map<Long, Integer> sets = new TreeMap<>();
    final List<Sent> sent = new ArrayList<>();
    final List<Write> writes = new ArrayList<>();
    final List<Kept> dropped = new ArrayList<>(), put = new ArrayList<>();
    final List<Moved> moved = new ArrayList<>();
    final List<Loose> loosed = new ArrayList<>();

    /** What was worked out before this step was thrown away for want of something: it hangs on what it was asked with alone, and the tick is the same. */
    Map<Object, Object> once = new HashMap<>();
    /** The answer to a question that is dear: {@code key} has to say all that it hangs on but for the land, which is that of this tick. Whatever is missing for it is asked for before. */
    @SuppressWarnings("unchecked")
    public <T> T once(Object key, java.util.function.Supplier<T> answer) {
        Object a = once.get(key);
        if (a == null) once.put(key, a = answer.get());
        return (T) a;
    }

    /** All these answers at once, each a question of its own and worked by whoever is free: {@link #once} has them then. What each looks at the land by is an {@link #eye} of its own. */
    public void work(Map<Object, java.util.function.Supplier<?>> questions) {
        List<Object> keys = questions.keySet().stream().filter(k -> !once.containsKey(k)).toList();
        Object[] said = new Object[keys.size()];
        Throwable[] no = new Throwable[keys.size()];
        List<Runnable> l = new ArrayList<>();
        for (int k = 0; k < said.length; k++) { int i = k; l.add(() -> { try { said[i] = questions.get(keys.get(i)).get(); } catch (Throwable t) { no[i] = t; } }); }
        of.share(l);
        // what was found is kept, whatever the others lack
        for (int k = 0; k < said.length; k++) if (said[k] != null) once.put(keys.get(k), said[k]);
        Set<Long> land = new TreeSet<>();
        for (Throwable t : no) if (t instanceof Missing m && !m.land.isEmpty() && !m.own) land.addAll(m.land); else if (t instanceof Error e) throw e; else if (t instanceof RuntimeException e) throw e;
        if (!land.isEmpty()) throw Missing.land(land);
    }

    /** To look at the land by, for one thread beside others. */
    public Sees eye() {
        return new Sees() {
            private View near;
            private int nearX, nearZ;
            @Override public int at(int x, int y, int z) {
                if (near == null || x >> 4 != nearX || z >> 4 != nearZ) { near = land(At.chunk(x >> 4, z >> 4)); nearX = x >> 4; nearZ = z >> 4; }
                return near.at(x, y, z);
            }
            @Override public boolean loose(long at) { int c = at(at); return c != 0 && of.loose(at, c, tick); }
        };
    }

    /** The land as it stood before the game's own changes of an earlier tick, or of this one: what a burst has dug since it went off is no part of what its front ran through. {@link Engine#BACK} ticks at most. */
    public Sees then(long then) {
        if (then > tick || then < tick - Engine.BACK) throw new IllegalArgumentException(then + " asked in " + tick);
        return new Sees() {
            private View near;
            private int nearX, nearZ;
            @Override public int at(int x, int y, int z) {
                if (near == null || x >> 4 != nearX || z >> 4 != nearZ) { near = land(At.chunk(x >> 4, z >> 4), then); nearX = x >> 4; nearZ = z >> 4; }
                return near.at(x, y, z);
            }
            @Override public boolean loose(long at) { int c = at(at); return c != 0 && of.loose(at, c, then); }
        };
    }
    public View land(long chunk, long then) {
        Page p = of.page(chunk, tick);
        if (p == null) throw Missing.land(List.of(chunk));
        return p.before(Page.game(then));
    }

    record Sent(long tick, Mail mail) {}
    record Moved(long deed, Holder from, Holder to, int kind, long amount) {}

    Step(Land of, long tick, Set<Long> own, List<Mail> mail) { this.of = of; this.tick = tick; this.own = own; this.mail = mail; }

    /** The same step with nothing done, when its law has failed: what flew there is over. */
    Step ended() {
        Step s = new Step(of, tick, own, mail);
        s.over(over);
        s.ends(mail);
        return s;
    }
    /** Came too, and no law is asked about it: it is over. */
    void over(List<Mail> mail) { over = mail; ends(mail); }
    private List<Mail> over = List.of();
    private void ends(List<Mail> mail) { for (Mail m : mail) for (int k = 0; k < Holder.KINDS; k++) move(m.deed(), Holder.PIECES, Holder.GAME, k, of.laws().has(m, k)); }

    @Override public int at(int x, int y, int z) {
        // whoever asks goes from block to block, mostly within one chunk
        if (near == null || x >> 4 != nearX || z >> 4 != nearZ) { near = land(At.chunk(x >> 4, z >> 4)); nearX = x >> 4; nearZ = z >> 4; }
        return near.at(x, y, z);
    }
    @Override public boolean loose(long at) { int c = at(at); return c != 0 && of.loose(at, c, tick); }
    private View near;
    private int nearX, nearZ;

    /** A chunk's blocks; nothing where the game never made it. */
    public View land(long chunk) { View b = seen.get(chunk); if (b == null) { read(Set.of(chunk)); b = seen.get(chunk); } return b; }

    /** All these chunks will be looked at. */
    public void read(Collection<Long> chunks) {
        List<Long> no = new ArrayList<>();
        for (long c : chunks) if (!seen.containsKey(c)) { Page p = of.page(c, tick); if (p == null) no.add(c); else seen.put(c, p.before(Page.ours(tick))); }
        if (!no.isEmpty()) throw Missing.land(no);
    }

    /** These chunks belong to this step: all that comes to them in this tick is answered together. */
    public void own(Collection<Long> chunks) { if (!own.containsAll(chunks) && !of.owns(own, chunks)) throw Missing.own(chunks); }
    public Set<Long> own() { return own; }

    /** Whether the deed may break these blocks or lay something there. Land away from memory cannot be asked about: the answer is yes, and it is asked when it is written. */
    public Set<Long> kept(Collection<Long> deeds, Collection<Long> places) {
        Map<Long, Collection<Long>> by = new TreeMap<>();
        for (long d : deeds) by.put(d, places);
        return kept(by);
    }
    /** The same for many deeds, each with its places: every question is a way to the world's thread and back, which takes a tick, so a step asks all it will need at once. */
    public Set<Long> kept(Map<Long, ? extends Collection<Long>> places) {
        List<Ask> ask = new ArrayList<>();
        Set<Long> keeps = new HashSet<>();
        for (var e : places.entrySet()) for (long at : e.getValue()) if (of.present(At.chunk(at), tick)) {
            long d = e.getKey();
            Boolean k = of.answer(d, at);
            if (k == null) ask.add(new Ask(d, at)); else if (k) keeps.add(at);
        }
        if (!ask.isEmpty()) throw Missing.answers(ask);
        return keeps;
    }

    /** Whether the game had kept what this piece was made of, by now. */
    public boolean lost(Write.Piece p) { return of.lost(p, tick); }

    public List<Kept> kept(long chunk) { return of.kept(chunk); }

    public void send(long in, Mail m) { if (in < 1) throw new IllegalArgumentException("nothing comes before the next tick"); sent.add(new Sent(tick + in, m)); }
    public void put(Kept k) { put.add(k); }
    public void drop(Kept k) { dropped.add(k); }
    public void move(long deed, Holder from, Holder to, int kind, long amount) { if (amount != 0) moved.add(new Moved(deed, from, to, kind, amount)); }

    /** A law that answers twice for one block fails here, before anything of it is in the account. */
    private void once(long at) { if (sets.containsKey(at)) throw new IllegalStateException("answered twice: " + At.x(at) + " " + At.y(at) + " " + At.z(at) + " in tick " + tick); }

    /** A block comes loose: it is a piece from now on. */
    public Write.Piece take(long deed, long at, long mg) {
        once(at);
        Write.Piece p = new Write.Piece(at, tick);
        writes.add(new Write(tick, at, Write.What.TAKE, p, deed, at(at), mg));
        sets.put(at, 0);
        return p;
    }
    /** A block is no more. */
    public void clear(long deed, long at, long mg) { once(at); writes.add(new Write(tick, at, Write.What.CLEAR, new Write.Piece(at, tick), deed, at(at), mg)); sets.put(at, 0); }
    public void lay(long deed, long at, Write.Piece p, int code, long mg) {
        once(at);
        writes.add(new Write(tick, at, Write.What.LAY, p, deed, code, mg));
        sets.put(at, code);
    }
    /** What was taken is flown outside from now on. */
    public void let(Loose l) { loosed.add(l); }
    /** A piece is broken to bits there: what the game gives of such a one is the game's to say. */
    public void bits(long deed, long at, Write.Piece p, int code, long mg) { writes.add(new Write(tick, at, Write.What.BITS, p, deed, code, mg)); }
    public void item(long deed, long at, Write.Piece p, int code, long mg) { writes.add(new Write(tick, at, Write.What.DROP, p, deed, code, mg)); }
}
