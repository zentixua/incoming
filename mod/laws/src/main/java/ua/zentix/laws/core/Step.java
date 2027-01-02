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
    final List<Note> notes = new ArrayList<>();
    final List<Bits> bits = new ArrayList<>();
    final List<Bent> bent = new ArrayList<>();

    /** What was worked out before this step was thrown away for want of something: it hangs on what it was asked with alone, and the tick is the same. */
    Map<Object, Object> once = new HashMap<>();
    /** The answer to a question that is dear: {@code key} has to say all that it hangs on but for the land, which is that of this tick. Whatever is missing for it is asked for before. */
    @SuppressWarnings("unchecked")
    public <T> T once(Object key, java.util.function.Supplier<T> answer) {
        Object a = once.get(key);
        if (a == null) once.put(key, a = answer.get());
        return (T) a;
    }

    /** What a step begun anew with more to hear takes for no part of a building may be more than before ({@link #apart}). */
    private record Hanging(Set<Long> apart) {}
    /**
     * {@link Hangs#together}, found once for the tick, for this step or one begun anew asks it of the same houses again and again. {@code is}: what the land is made of, rubble as air; always the same of one step. Not to be changed by who has it.
     */
    public List<Long> together(java.util.function.LongFunction<ua.zentix.destruction.law.Stuff> is, Collection<Long> from) {
        Map<Long, List<Long>> known = once(new Hanging(Set.copyOf(apart)), HashMap::new);
        Set<List<Long>> all = Collections.newSetFromMap(new IdentityHashMap<>());
        for (long a : from) {
            List<Long> l = known.get(a);
            if (l == null) {
                if (!Hangs.built(is.apply(a))) continue;
                l = Collections.unmodifiableList(Hangs.together(is, List.of(a)));
                for (long b : l) known.put(b, l);
            }
            all.add(l);
        }
        if (all.size() == 1) return all.iterator().next();
        List<Long> l = new ArrayList<>();
        for (List<Long> v : all) l.addAll(v);
        l.sort(Hangs.ORDER);
        return l;
    }

    /** A dear question: its name says all that it hangs on ({@link #once}), and how long it will take, ms or so. */
    public record Question(Object key, double weight, java.util.function.Supplier<?> answer) {}

    /** All these answers at once, each a question of its own and worked by whoever is free: {@link #once} has them then. What each looks at the land by is an {@link #eye} of its own. */
    public void work(Collection<Question> questions) {
        List<Question> ask = questions.stream().filter(q -> !once.containsKey(q.key)).toList();
        if (ask.isEmpty()) return;
        Object[] said = new Object[ask.size()];
        Throwable[] no = new Throwable[ask.size()];
        List<Runnable> l = new ArrayList<>();
        for (int k = 0; k < said.length; k++) { int i = k; l.add(() -> { try { said[i] = ask.get(i).answer.get(); } catch (Throwable t) { no[i] = t; } }); }
        java.util.function.Supplier<Throwable> end = () -> {
            // what was found is kept, whatever the others lack
            for (int k = 0; k < said.length; k++) if (said[k] != null) once.put(ask.get(k).key, said[k]);
            Set<Long> land = new TreeSet<>();
            for (Throwable t : no) if (t instanceof Missing m && !m.land.isEmpty() && !m.own) land.addAll(m.land); else if (t != null) return t;
            return land.isEmpty() ? null : Missing.land(land);
        };
        double[] weight = ask.stream().mapToDouble(Question::weight).toArray();
        if (Arrays.stream(weight).sum() > SMALL) of.later(this, l, weight, end);
        of.share(l);
        Throwable t = end.get();
        if (t instanceof Error e) throw e; else if (t != null) throw (RuntimeException) t;
    }
    /** ms: less is worked where it is asked. */
    private static final double SMALL = 2;

    /** To look at the land by, for one thread beside others. */
    public Sees eye() {
        return new Sees() {
            private View near;
            private int nearX, nearZ;
            @Override public int at(int x, int y, int z) {
                if (near == null || x >> 4 != nearX || z >> 4 != nearZ) { near = land(At.chunk(x >> 4, z >> 4)); nearX = x >> 4; nearZ = z >> 4; }
                return near.at(x, y, z);
            }
            @Override public boolean loose(long at) { int c = at(at); return c != 0 && (apart.contains(at) || of.loose(at, c, tick)); }
            @Override public List<Mail> rules() { return Step.this.rules(); }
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
            @Override public List<Mail> rules() { return Step.this.rules(); }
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
    @Override public boolean loose(long at) { int c = at(at); return c != 0 && (apart.contains(at) || of.loose(at, c, tick)); }
    /** In this step that block is none of the building it touches, as if it were rubble. Said before anything is asked. */
    public void apart(long at) { apart.add(at); }
    public Set<Long> apart() { return apart; }
    private final Set<Long> apart = new TreeSet<>();
    private volatile List<Mail> rules;
    @Override public List<Mail> rules() { List<Mail> l = rules; if (l == null) rules = l = of.rules(tick); return l; }
    /** What stood there before anybody changed it in this tick. */
    public int was(long at) {
        long c = At.chunk(at);
        View v = before.get(c);
        if (v == null) { Page p = of.page(c, tick); if (p == null) throw Missing.land(Set.of(c)); before.put(c, v = p.before(Page.game(tick))); }
        return v.at(At.x(at), At.y(at), At.z(at));
    }
    private final Map<Long, View> before = new HashMap<>();
    /** The same of rubble: whether it lay there then. */
    public boolean lay(long at) { int c = was(at); return c != 0 && of.loose(at, c, tick - 1); }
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

    /** Which of these blocks the deed may not break. Land away from memory cannot be asked about: the answer is yes, and it is asked when it is written. */
    public Set<Long> kept(Collection<Long> deeds, Collection<Long> places) {
        Map<Long, Collection<Long>> by = new TreeMap<>();
        for (long d : deeds) by.put(d, places);
        return kept(by);
    }
    /** The same for many deeds, each with its places: every question is a way to the world's thread and back, which takes a tick, so a step asks all it will need at once. */
    public Set<Long> kept(Map<Long, ? extends Collection<Long>> places) { return kept(places, Map.of()); }
    /** Whether the deed may lay something there. */
    public boolean free(long deed, long at) { return kept(Map.of(), Map.of(deed, List.of(at))).isEmpty(); }
    /** All at once: what each would break, and where it would lay something. */
    public Set<Long> kept(Map<Long, ? extends Collection<Long>> breaks, Map<Long, ? extends Collection<Long>> lays) {
        List<Ask> ask = new ArrayList<>();
        Set<Long> keeps = new HashSet<>();
        for (boolean l : new boolean[]{false, true}) for (var e : (l ? lays : breaks).entrySet()) for (long at : e.getValue()) if (of.present(At.chunk(at), tick)) {
            Ask a = new Ask(e.getKey(), at, l);
            Boolean k = of.answer(a);
            if (k == null) ask.add(a); else if (k) keeps.add(at);
        }
        if (!ask.isEmpty()) throw Missing.answers(ask);
        return keeps;
    }

    /** Whether what that deed takes away lets anything come down. */
    public boolean falls(long deed) { return of.falls(deed); }

    /** Whether the game had kept what this piece was made of, by now. */
    public boolean lost(Write.Piece p) { return of.lost(p, tick); }

    public List<Kept> kept(long chunk) { return of.kept(chunk); }

    /** Nothing that comes of this mail leaves these chunks, as the land is now: whatever lies elsewhere need not wait for it. One that came or that is sent. Not said: it may go as far as the land lets it ({@link Laws#range}). */
    public void foot(Mail m, Collection<Long> chunks) { feet.put(m, chunks.stream().mapToLong(c -> c).toArray()); }
    /** Whether that has been said of it and still holds. */
    public boolean footed(Mail m) { return of.footed(m); }
    final Map<Mail, long[]> feet = new IdentityHashMap<>();

    public void send(long in, Mail m) { if (in < 1) throw new IllegalArgumentException("nothing comes before the next tick"); sent.add(new Sent(tick + in, m)); }
    /** For whoever asks why: no law hears of it. */
    public void note(Note n) { notes.add(n); }
    /** For who shows it, as a {@link #note}: this piece goes to bits where it stood, sent off so fast, blocks a tick; {@code crushed}: by what touched it. */
    public void sent(Write.Piece p, boolean crushed, double vx, double vy, double vz) { bits.add(new Bits(p, crushed, vx, vy, vz)); }
    /** For who shows it and keeps it: a block that stands has bent so far of all it can, and that is over by that tick. */
    public void bent(long deed, long at, long tick, double share) { bent.add(new Bent(deed, at, tick, share)); }
    public void put(Kept k) { put.add(k); }
    public void drop(Kept k) { dropped.add(k); }
    /** The same once: false if this step has dropped it already. */
    public boolean drops(Kept k) { for (Kept o : dropped) if (o == k) return false; dropped.add(k); return true; }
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
