package ua.zentix.laws.said;

import ua.zentix.destruction.law.Stuff;
import ua.zentix.laws.core.*;
import ua.zentix.laws.core.Laws.Ask;
import ua.zentix.laws.run.Run;
import ua.zentix.laws.seam.Facts;
import ua.zentix.laws.v1.*;
import ua.zentix.laws.v1.Laws;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/**
 * Who answers the language in one world. What a mod says becomes lines of the engine's log, and what the engine has done becomes news: no law is here, and nothing is kept that the log or the list of deeds does not keep.
 * <p>A charge or heat that is given to a ball goes off in its middle: to what it meets outside the ball that is the same.
 * <p>What the engine has no law for yet is refused in the call that asks for it ({@link UnsupportedOperationException}), never taken and forgotten.
 */
public final class Voice implements Laws {
    private static final Set<String> TOLD = Set.of("broken", "laid", "turned", "struck", "done"), SPARED = Set.of("blocks", "creatures", "fire", "falls");
    private static final double TNT = ua.zentix.destruction.law.Doors.TNT;
    /** A blow all at once has no pressure that anybody could name ({@link Run}). */
    private static final double ALL_AT_ONCE = 1e9;

    private final Outside out;
    private final Engine engine;
    private final Facts facts;
    /** Given, and not over. */
    private final Map<Long, Doing> live = new ConcurrentHashMap<>();
    /** They waited for a body when the world was closed: whether the engine has heard that is not sure after a cut. */
    private final Set<Doing> again = new HashSet<>();
    /** The last tick before this start. */
    private final long opened;
    private final Map<String, List<Consumer<News>>> ears = new ConcurrentHashMap<>();
    private record Asked(Guard guard, Set<String> words) {}
    private final List<Asked> guards = new CopyOnWriteArrayList<>();

    /** @param kept what was written down of deeds that may still be to come ({@link Outside#keep}) */
    public Voice(Outside out, Engine engine, Facts facts, Collection<byte[]> kept) {
        this.out = out; this.engine = engine; this.facts = facts;
        for (byte[] b : kept) { Doing d = Doing.read(this, b); if (d != null && (d.due > engine.world() || d.due < 0)) live.put(d.number, d); if (d != null && d.due < 0) again.add(d); }
        opened = engine.world();
        // what the log has told again while it was played was told before
        engine.met(false);
    }

    /** Whose deed it was, by what was kept of it; null: a later version wrote it. */
    public static Cause cause(byte[] said) { Doing d = Doing.read(null, said); return d == null ? null : d.cause; }

    /** Whether a deed kept so goes on though the engine knows nothing of it: it waits for a body. */
    public static boolean waits(byte[] said) { Doing d = Doing.read(null, said); return d != null && d.due < 0; }

    // ---- what is said ----

    @Override public Deed give(Gift gift, double in) {
        if (!(in >= 0) || in > 1e9) throw new IllegalArgumentException("seconds from now: " + in);
        Values.G g = checked(gift);
        long ticks = Math.round(in * 20);
        Doing it = named(g, ticks);
        live.put(it.number, it);
        out.soon(() -> { if (!it.over) begin(it, ticks); });
        return it;
    }

    /** How many have said the very same of late: who says it again each tick is not counted from the first. */
    private final Map<UUID, Integer> alike = new LinkedHashMap<>() { @Override protected boolean removeEldestEntry(Map.Entry<UUID, Integer> e) { return size() > 4096; } };
    private Doing named(Gift gift, long ticks) {
        Values.G g = (Values.G) gift;
        UUID id;
        Doing d;
        // named by whose it is and what it is, so that whoever is first among threads makes no difference; of two that say the same the second is another
        UUID same = UUID.nameUUIDFromBytes(Doing.bytes(new UUID(ticks, 0), 0, g));
        int k;
        synchronized (alike) { k = alike.merge(same, 1, Integer::sum) - 1; }
        do d = new Doing(this, id = UUID.nameUUIDFromBytes(Doing.bytes(new UUID(ticks, k++), 0, g)), g, 0); while (!out.keep(d.number, g.by(), Doing.bytes(id, Long.MAX_VALUE, g)));
        return d;
    }

    private void begin(Doing d, long ticks) {
        d.due = engine.world() + 1 + (d.bored.length > 0 ? Math.max(1, ticks) : ticks);
        out.change(d.number, d.bytes());
        says(d);
    }

    /** The engine hears what is to come, or nothing if its body is not here: then it waits, and its time with it. */
    private void says(Doing d) {
        Place p = d.gift.at();
        double[] at = p.frame() == null ? new double[]{p.x(), p.y(), p.z()} : out.where(p);
        if (at == null) { d.due = engine.world() - d.due; out.change(d.number, d.bytes()); return; }
        d.at = block(at[0], at[1], at[2]);
        long in = d.due - engine.world() - 1;
        Values.G g = d.gift;
        if (d.bored.length > 0) out.hear(new Line.Give(Math.max(0, in - 1), Run.bored(d.number, d.bored)));
        g.put().forEach((s, kg) -> { if (kg != 0) out.hear(new Line.Give(in, Run.burst(d.number, d.at, s, kg))); });
        if (g.heat() != 0) out.hear(new Line.Give(in, Run.burst(d.number, d.at, "heat", g.heat() / TNT)));
        double[] q = g.push();
        if (q[0] != 0 || q[1] != 0 || q[2] != 0) out.hear(new Line.Give(in, Run.shove(d.number, at[0], at[1], at[2], g.radius(), q[0], q[1], q[2])));
    }
    static long block(double x, double y, double z) { return At.of((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z)); }

    /** That body is no more: what it carried ends with it. On the world's thread. */
    public void gone(UUID frame) { for (Doing d : live.values()) if (frame.equals(d.gift.at().frame())) end(d); }

    void change(Doing d, Gift to) {
        Values.G g = checked(to);
        out.soon(() -> {
            if (d.over) return;
            d.gift = g;
            // it has not begun yet, and will begin so
            if (d.due == 0) return;
            out.hear(new Line.Off(d.number));
            out.change(d.number, d.bytes());
            // it waits for its body, and may belong to another now
            if (d.due < 0) { if (g.at().frame() != null) return; d.due = engine.world() - d.due; }
            says(d);
        });
    }

    /** Not of the language: these blocks are in the way of what is given, or are crushed where it touches them. They go in the tick before it, and are called off with it. A gift that was to come at once comes a tick later. */
    public void bored(Deed deed, long[] at) {
        if (!(deed instanceof Doing d)) throw new IllegalArgumentException("a deed comes from give");
        out.soon(() -> {
            if (d.over) return;
            d.bored = at.clone();
            if (d.due <= 0) { if (d.due < 0) out.change(d.number, d.bytes()); return; }
            out.hear(new Line.Off(d.number));
            d.due = Math.max(d.due, engine.world() + 2);
            out.change(d.number, d.bytes());
            says(d);
        });
    }

    /** Not of the language: what blocks there have bent so far already, 0 to 1, by what came before; the next blow finds them the weaker. In the name of that deed. */
    public void worn(Deed deed, Map<Long, Float> share) {
        if (!(deed instanceof Doing d)) throw new IllegalArgumentException("a deed comes from give");
        Map<Long, List<Long>> by = new TreeMap<>();
        for (long a : new TreeSet<>(share.keySet())) by.computeIfAbsent(At.chunk(a), c -> new ArrayList<>()).add(a);
        out.soon(() -> by.values().forEach(l -> {
            float[] f = new float[l.size()];
            for (int k = 0; k < f.length; k++) f[k] = share.get(l.get(k));
            out.hear(new Line.Give(0, Run.worn(d.number, l.stream().mapToLong(a -> a).toArray(), f)));
        }));
    }

    /** By which the engine knows it. */
    public static long number(Deed deed) { return ((Doing) deed).number; }

    void end(Doing d) {
        out.soon(() -> {
            if (d.over) return;
            d.over = true;
            live.remove(d.number);
            if (d.due == 0) return;
            out.hear(new Line.Off(d.number));
            // nobody is to find it waiting after a start
            if (d.due < 0) { d.due = 0; out.change(d.number, d.bytes()); }
        });
    }

    private Values.G checked(Gift gift) {
        if (!(gift instanceof Values.G g)) throw new IllegalArgumentException("a gift comes from Gift.at");
        here(g.at());
        known(g.by());
        boolean push = Arrays.stream(g.push()).anyMatch(v -> v != 0), put = false;
        for (var e : g.put().entrySet()) {
            Facts.Substance s = e.getKey().equals("heat") ? null : facts.substance(e.getKey());
            if (s == null) throw new IllegalArgumentException("nobody knows what " + e.getKey() + " is");
            if (e.getValue() == 0) continue;
            put = true;
            if (!(s.get("bursts") > 0) || e.getValue() < 0) throw not("lays or takes away " + e.getKey());
        }
        if (g.over() != 0) throw not("gives anything over a time");
        if (g.light() != 0) throw not("gives light");
        if (g.heat() < 0) throw not("cools");
        if (push && g.at().frame() != null) throw not("pushes a body");
        if (put && push) throw not("throws what it puts");
        return g;
    }
    private static UnsupportedOperationException not(String what) { return new UnsupportedOperationException("this version of the engine does not do that yet: what " + what); }
    private void here(Place p) { if (!p.world().equals(out.world())) throw new IllegalArgumentException("a place in " + p.world() + ", and this is " + out.world()); }
    private static void known(Cause c) {
        if (!(c instanceof Values.C v)) throw new IllegalArgumentException("a cause comes from Cause.of");
        for (String s : v.spared()) if (!SPARED.contains(s) && s.indexOf(':') < 1) try { UUID.fromString(s); } catch (IllegalArgumentException e) { throw new IllegalArgumentException("nobody knows how to spare " + s); }
    }

    @Override public Deed hold(Rule rule) { throw new UnsupportedOperationException("this version of the engine does not do that yet: a rule"); }
    @Override public void touched(Place from, Place to, Cause by) {
        here(from);
        here(to);
        known(by);
        if (from.frame() != null || to.frame() != null) throw not("changes blocks of what moves");
        // he takes away what was there, and wants nothing to come of it
        if (!by.may("falls") || !by.may("blocks")) return;
        long a = At.of(floor(Math.min(from.x(), to.x())), floor(Math.min(from.y(), to.y())), floor(Math.min(from.z(), to.z()))), b = At.of(floor(Math.max(from.x(), to.x())), floor(Math.max(from.y(), to.y())), floor(Math.max(from.z(), to.z())));
        long n = named(Gift.at(from, 0, by), 0).number;
        out.soon(() -> out.hear(new Line.Give(0, Run.touched(n, a, b))));
    }
    private static int floor(double v) { return (int) Math.floor(v); }

    @Override public List<Deed> deeds(String mod) { List<Deed> l = new ArrayList<>(); for (Doing d : live.values()) if (d.cause.mod().equals(mod)) l.add(d); l.sort(Comparator.comparing(Deed::id)); return l; }

    // ---- what is told ----

    private static void word(String w) { if (!TOLD.contains(w) && w.indexOf(':') < 1) throw new IllegalArgumentException("nobody tells of " + w); }

    @Override public Handle told(String what, Consumer<News> ear) {
        word(what);
        List<Consumer<News>> l = ears.computeIfAbsent(what, w -> new CopyOnWriteArrayList<>());
        // each time another, or one ear given twice could not be taken away once
        Consumer<News> e = ear::accept;
        l.add(e);
        return () -> l.remove(e);
    }
    @Override public Handle guard(Guard guard, String... what) {
        if (what.length == 0) throw new IllegalArgumentException("a guard is asked about the words it names, and it names none");
        for (String w : what) word(w);
        Asked a = new Asked(guard, Set.of(what));
        guards.add(a);
        return () -> guards.remove(a);
    }

    private boolean heard(String what) { List<?> l = ears.get(what); return l != null && !l.isEmpty(); }
    private void tell(News n) { for (Consumer<News> e : ears.getOrDefault(n.what(), List.of())) try { e.accept(n); } catch (RuntimeException | LinkageError x) { out.failed("who listens to \"" + n.what() + "\"", x); } }

    /** That has been written into the world just now. On its thread. */
    public void did(Write w, Held value) {
        String what = switch (w.what()) { case TAKE, CLEAR -> "broken"; case LAY -> "laid"; default -> null; };
        if (what == null || !heard(what)) return;
        Note why = what.equals("broken") ? engine.why(w.at()).stream().filter(n -> n.tick() == w.tick() && n.why() != Note.Why.STRUCK).reduce((a, b) -> b).orElse(null) : null;
        tell(news(what, w.at(), w.tick(), w.deed(), what.equals("laid") ? 0 : value.code(), what.equals("laid") ? value.code() : 0, w.piece(), why));
    }

    /** Whether some mod's guard keeps what stands there, or keeps that place free, from the deed. Asked once for each. On the world's thread. */
    public boolean keeps(Ask q) {
        if (!out.cause(q.deed()).may("blocks")) return true;
        if (guards.isEmpty()) return false;
        int there = out.at(q.at()), code = q.lays() ? 0 : Math.max(0, there >= 0 ? there : engine.stood(q.at()));
        String what = q.lays() ? "laid" : "broken";
        News n = null;
        for (Asked a : guards) if (a.words.contains(what)) {
            if (n == null) n = news(what, q.at(), engine.world() + 1, q.deed(), code, 0, null, null);
            try { if (a.guard.keeps(n)) return true; } catch (RuntimeException | LinkageError x) { out.failed("a guard of \"" + what + "\"", x); }
        }
        return false;
    }

    private News news(String what, long at, long tick, long deed, int was, int now, Write.Piece piece, Note why) {
        Map<String, Double> n = new HashMap<>();
        Map<String, String> t = new HashMap<>();
        n.put("late", (double) Math.max(0, engine.world() + 1 - tick));
        if (was != 0) t.put("was", facts.name(was));
        if (now != 0) t.put("now", facts.name(now));
        if (piece != null) t.put("piece", new UUID(piece.tick(), piece.at()).toString());
        if (why != null) {
            n.put("push", why.push());
            n.put("bears", why.bears());
            if (why.pressure() < ALL_AT_ONCE) n.put("pressure", why.pressure());
            if (why.pressure() < ALL_AT_ONCE && why.pressure() > 0) n.put("bore", why.pressure());
            t.put("why", why.why().name().toLowerCase(Locale.ROOT).replace('_', ' '));
            if (!why.substance().isEmpty()) {
                t.put("substance", why.substance());
                n.put(why.substance().equals("heat") ? "heat" : "kg", why.substance().equals("heat") ? why.kg() * TNT : why.kg());
                n.put("away", Math.sqrt(sq(At.x(why.from()) - At.x(at)) + sq(At.y(why.from()) - At.y(at)) + sq(At.z(why.from()) - At.z(at))));
            }
        }
        return new Told(what, spot(at), tick, out.cause(deed), n, t);
    }
    private static double sq(double v) { return v * v; }
    private Place spot(long at) { return Place.of(out.world(), null, At.x(at) + .5, At.y(at) + .5, At.z(at) + .5); }

    /** Whether anything is waited for here. */
    public boolean waits() { return !live.isEmpty(); }

    /** The tick is about to be over: what comes in it has come. On the world's thread, before the engine hears that it is over. */
    public void tick() {
        long now = engine.world() + 1;
        for (Doing d : live.values()) {
            if (d.due == 0) continue;
            if (d.due < 0) {
                if (out.where(d.gift.at()) == null) continue;
                // it is back, and so much is left of its time as there was
                if (again.remove(d)) out.hear(new Line.Off(d.number));
                d.due = now - 1 - d.due;
                out.change(d.number, d.bytes());
                says(d);
                continue;
            }
            // the body that carries it has moved, or is not here any more
            if (d.gift.at().frame() != null && d.due > now) {
                double[] at = out.where(d.gift.at());
                if (at != null && block(at[0], at[1], at[2]) == d.at) continue;
                out.hear(new Line.Off(d.number));
                says(d);
                continue;
            }
            if (d.due > now) continue;
            d.came = d.over = true;
            live.remove(d.number);
            d.gift.put().forEach((s, kg) -> { if (kg > 0) out.burst(d.number, d.cause, d.at, s, kg, true); });
            if (d.gift.heat() > 0) out.burst(d.number, d.cause, d.at, "heat", d.gift.heat() / TNT, true);
            if (heard("done")) tell(new Told("done", d.gift.at(), now, d.cause, Map.of("late", 0.), Map.of("deed", d.id.toString())));
        }
        boolean listens = heard("struck");
        for (Note n : engine.met(listens)) if (n.why() == Note.Why.WENT_OFF) { if (n.tick() > opened) out.burst(n.deed(), out.cause(n.deed()), n.at(), n.substance(), n.kg(), false); } else if (listens) tell(news("struck", n.at(), n.tick(), n.deed(), Math.max(0, out.at(n.at())), 0, null, n));
    }

    // ---- what is asked ----

    @Override public Reading read(Place p) {
        here(p);
        if (p.frame() != null && out.where(p) == null) return Read.no("not in memory");
        if (p.frame() != null) return new Read(true, Map.of(), Map.of(), w -> out.get(p, w), w -> out.way(p, w));
        long at = block(p.x(), p.y(), p.z());
        int known = engine.stood(at), c = known >= 0 ? known : out.at(at);
        if (c < 0) return Read.no("not in memory");
        Map<String, Double> n = new HashMap<>();
        Map<String, String> t = new HashMap<>();
        Stuff s = c == 0 ? Stuff.AIR : facts.stuff(c);
        n.put("kg", s.mass());
        n.put("weight", 9.81);
        if (c != 0) {
            n.put("bears", Run.bears(s));
            facts.holds(c).entrySet().stream().max(Map.Entry.comparingByValue()).ifPresent(e -> t.put("matter", e.getKey()));
        }
        engine.why(at).stream().filter(v -> v.tick() > engine.world() - 20 && v.tick() <= engine.world() && v.pressure() < ALL_AT_ONCE).mapToDouble(Note::pressure).max().ifPresent(v -> n.put("peak", v));
        return new Read(true, n, t, w -> out.get(p, w), w -> w.equals("weight") ? new double[]{0, -9.81, 0} : out.way(p, w));
    }

    @Override public List<News> why(Place p) {
        here(p);
        if (p.frame() != null) return List.of();
        long at = block(p.x(), p.y(), p.z());
        List<News> l = new ArrayList<>();
        for (Note n : engine.why(at)) if (n.tick() <= engine.world()) l.add(news(n.why() == Note.Why.STRUCK ? "struck" : "broken", at, n.tick(), n.deed(), 0, 0, null, n));
        return l;
    }
}
