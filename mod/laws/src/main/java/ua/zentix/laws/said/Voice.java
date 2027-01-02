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
    private final Set<Long> orphans = new TreeSet<>();
    private final Map<Long, Ruling> rules = new ConcurrentHashMap<>();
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
        for (byte[] b : kept) { Ruling r = Ruling.read(this, b); if (r != null) { if (r.since > 0 && r.until() > engine.world()) rules.put(r.number, r); continue; } Doing d = Doing.read(this, b); if (d != null && goesOn(d, engine.world())) { live.put(d.number, d); d.asleep = (d.spent > 0 || d.due > 0 && d.due <= engine.world()) && d.until() == Long.MAX_VALUE; if (d.due < 0) again.add(d); } }
        opened = engine.world();
        // it was ended, and the power went before the log knew
        orphans.addAll(engine.ruling());
        orphans.removeAll(rules.keySet());
        // what fire has left of blocks was never said in the language
        orphans.removeIf(d -> Run.weak(engine.rule(d)) != null);
        // what the log has told again while it was played was told before
        engine.met(false);
    }

    /** A gift as it is kept ({@link Outside#keep}): for trials of who keeps it. */
    public static byte[] said(Gift gift) { return Doing.bytes(new UUID(0, 0), 0, 0, (Values.G) gift); }
    /** Whose deed it was, by what was kept of it; null: a later version wrote it. */
    public static Cause cause(byte[] said) { Ruling r = Ruling.read(null, said); if (r != null) return r.cause; Doing d = Doing.read(null, said); return d == null ? null : d.cause; }

    /** Whether a deed kept so goes on though the engine knows nothing of it: it waits for a body, or is a force that lasts. */
    public static boolean waits(byte[] said, long tick) { Doing d = Doing.read(null, said); return d != null && (d.due < 0 || d.pushes() && goesOn(d, tick)); }
    private static boolean goesOn(Doing d, long tick) { return d.due < 0 || d.due > tick && d.due < Long.MAX_VALUE || d.due > 0 && d.lasts() && d.due < Long.MAX_VALUE && d.until() > tick; }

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

    /** Deeds that take what lies loose: that breaks nothing, so nobody is asked or told. */
    private final Set<Long> sweeps = new HashSet<>();
    /** How many have said the very same of late: who says it again each tick is not counted from the first. */
    private final Map<UUID, Integer> alike = new LinkedHashMap<>() { @Override protected boolean removeEldestEntry(Map.Entry<UUID, Integer> e) { return size() > 4096; } };
    private Doing named(Gift gift, long ticks) {
        Values.G g = (Values.G) gift;
        UUID id;
        Doing d;
        // named by whose it is and what it is, so that whoever is first among threads makes no difference; of two that say the same the second is another
        UUID same = UUID.nameUUIDFromBytes(Doing.bytes(new UUID(ticks, 0), 0, 0, g));
        int k;
        synchronized (alike) { k = alike.merge(same, 1, Integer::sum) - 1; }
        do d = new Doing(this, id = UUID.nameUUIDFromBytes(Doing.bytes(new UUID(ticks, k++), 0, 0, g)), g, 0); while (!out.keep(d.number, g.by(), Doing.bytes(id, Long.MAX_VALUE, 0, g)));
        return d;
    }

    private void begin(Doing d, long ticks) {
        d.due = engine.world() + 1 + (d.bored.length > 0 || digs(d) ? Math.max(1, ticks) : ticks);
        out.change(d.number, d.bytes());
        says(d);
    }

    /** What of it bursts digs where it lies, in the tick before its front ({@link Run#lies}); what somebody has named himself ({@link #bored}) is all it takes by touch. */
    private boolean digs(Doing d) { return !d.lasts() && d.bored.length == 0 && d.gift.put().entrySet().stream().anyMatch(e -> bursts(e.getKey(), e.getValue())); }
    private boolean bursts(String s, double kg) { Facts.Substance u = facts.substance(s); return kg > 0 && u != null && u.get("bursts") > 0; }

    /** The engine hears what is to come, or nothing if its body is not here: then it waits, and its time with it. */
    private void says(Doing d) {
        Place p = d.gift.at();
        double[] at = p.frame() == null ? new double[]{p.x(), p.y(), p.z()} : out.where(p);
        if (at == null) { d.due = engine.world() - d.due; out.change(d.number, d.bytes()); return; }
        // a push is given when it comes, for then it is known who stands there
        if (d.lasts()) return;
        d.at = block(at[0], at[1], at[2]);
        long in = d.due - engine.world() - 1;
        Values.G g = d.gift;
        if (!d.cause.may("falls")) out.hear(new Line.Holds(d.number));
        if (d.bored.length > 0) out.hear(new Line.Give(Math.max(0, in - 1), Run.bored(d.number, d.bored)));
        boolean digs = digs(d);
        g.put().forEach((s, kg) -> {
            if (digs && bursts(s, kg)) out.hear(new Line.Give(Math.max(0, in - 1), Run.lies(facts, d.number, d.at, s, kg, d.way, d.deep)));
            double comes = digs && bursts(s, kg) ? Run.vents(facts, s, kg, d.deep) : kg;
            if (kg > 0) { if (comes > 0) out.hear(new Line.Give(in, Run.burst(d.number, d.at, s, comes))); } else if (kg < 0) { sweeps.add(d.number); out.hear(new Line.Give(in, Run.sweep(d.number, at[0], at[1], at[2], g.radius(), s, -kg))); }
        });
        if (g.heat() != 0) out.hear(new Line.Give(in, Run.burst(d.number, d.at, "heat", g.heat() / TNT)));
    }
    /** A force of this tick. A body gets it tick by tick; what stands is asked each second whether it still bears it, for what held it may have gone since. */
    private void presses(Doing d, long now) {
        d.came = true;
        Place p = d.gift.at();
        double[] q = d.gift.push();
        // totals over its time, or for each second
        double a = Double.isInfinite(d.gift.over()) ? 1 : 1 / d.gift.over();
        if (p.frame() != null) {
            // what is away gets nothing, and its time stands still
            if (out.where(p) == null) { d.spent = Math.max(1, now - d.due); d.due = -1; out.change(d.number, d.bytes()); return; }
        }
        boolean second = p.frame() == null && (now - d.due) % 20 == 0;
        thrust(d, q, a, second, Math.min(20, d.until() - now) / 20.);
    }

    /** The push is shared by all that stands there, bodies and blocks alike. {@code blocks}: those get theirs now, for so many seconds; 0: at once. */
    private void thrust(Doing d, double[] q, double a, boolean blocks, double seconds) {
        Place p = d.gift.at();
        double r = d.gift.radius(), tick = seconds == 0 ? a : a / 20, all = seconds == 0 ? a : a * seconds;
        if (p.frame() != null) { out.push(p, d.cause, q[0] * tick, q[1] * tick, q[2] * tick); return; }
        List<Place> who = out.bodies(p, r);
        if (who.isEmpty()) d.stand = 1; else if (blocks || d.stand == 0) d.stand = stand(p, r);
        double n = who.size() + d.stand;
        for (Place b : who) out.push(b, d.cause, q[0] * tick / n, q[1] * tick / n, q[2] * tick / n);
        double left = (n - who.size()) / n * all;
        if (!blocks || left == 0 || !d.cause.may("blocks")) return;
        if (!d.cause.may("falls")) out.hear(new Line.Holds(d.number));
        out.hear(new Line.Give(0, seconds == 0 ? Run.shove(d.number, p.x(), p.y(), p.z(), r, q[0] * left, q[1] * left, q[2] * left) : Run.press(d.number, p.x(), p.y(), p.z(), r, q[0] * left, q[1] * left, q[2] * left, seconds)));
    }
    /** Blocks that stand in a ball, or where its middle is. Of a large one a grid of some 17 each way is looked at, and each stands for those round it: it is asked on the world's thread. */
    private int stand(Place p, double r) {
        if (r == 0) return out.at(block(p.x(), p.y(), p.z())) > 0 ? 1 : 0;
        int n = 0, k = Math.max(1, (int) Math.ceil(r / 8));
        for (int x = floor(p.x() - r); x <= p.x() + r; x += k) for (int y = floor(p.y() - r); y <= p.y() + r; y += k) for (int z = floor(p.z() - r); z <= p.z() + r; z += k)
            if (sq(x + .5 - p.x()) + sq(y + .5 - p.y()) + sq(z + .5 - p.z()) <= r * r && out.at(At.of(x, y, z)) > 0) n++;
        return n * k * k * k;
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
            if (d.due < 0 && d.spent == 0) { if (g.at().frame() != null) return; d.due = engine.world() - d.due; }
            d.spent = 0;
            // it is at work: what is new counts from now
            // and its hole comes a tick before it, also if the old one has been dug by now
            d.due = Math.max(d.due, engine.world() + (digs(d) ? 2 : 1));
            d.asleep = false;
            out.change(d.number, d.bytes());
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

    /** Not of the language: as it bursts it lies on the face of the block that way from it, 0 +x, 1 -x, 2 +y, 3 -y, 4 +z, 5 -z, or has gone so many m into it. Said of a gift in the tick it was given in. */
    public void lies(Deed deed, int way, double deep) {
        if (!(deed instanceof Doing d)) throw new IllegalArgumentException("a deed comes from give");
        if (way < 0 || way > 5 || !(deep >= 0)) throw new IllegalArgumentException("so deep in that: " + deep + " " + way);
        out.soon(() -> {
            if (d.over) return;
            d.way = way;
            d.deep = deep;
            if (d.due <= 0) { if (d.due < 0) out.change(d.number, d.bytes()); return; }
            out.hear(new Line.Off(d.number));
            d.due = Math.max(d.due, engine.world() + 2);
            out.change(d.number, d.bytes());
            says(d);
        });
    }

    /** Not of the language: a charge so deep in that ground has gone off by another way than this engine's, and its shake goes to all that stands there. TNT, kg; m. */
    public void heave(Place at, Cause by, double kg, double depth, ua.zentix.destruction.law.GroundShock.Medium in) {
        here(at);
        known(by);
        if (!by.may("blocks")) return;
        long n = named(Gift.at(at, 0, by), 0).number;
        out.soon(() -> { if (!by.may("falls")) out.hear(new Line.Holds(n)); out.hear(new Line.Give(0, Run.heave(n, block(at.x(), at.y(), at.z()), kg, depth, in))); });
    }

    void end(Doing d) {
        out.soon(() -> {
            if (d.over) return;
            d.over = true;
            live.remove(d.number);
            if (d.due == 0) return;
            out.hear(new Line.Off(d.number));
            // nobody is to find it waiting after a start
            if (d.due < 0 || d.pushes()) { d.due = 0; out.change(d.number, d.bytes()); }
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
            if (e.getValue() > 0 && !(s.get("bursts") > 0)) throw not("lays " + e.getKey());
        }
        if (g.over() != 0 && (put || g.heat() != 0)) throw not("gives matter or heat over a time");
        if (g.light() != 0) throw not("gives light");
        if (g.heat() < 0) throw not("cools");
        if (push && g.at().frame() != null && g.radius() > 0) throw not("pushes all that is round a body");
        if (put && push) throw not("throws what it puts");
        return g;
    }
    private static UnsupportedOperationException not(String what) { return new UnsupportedOperationException("this version of the engine does not do that yet: what " + what); }
    private void here(Place p) { if (!p.world().equals(out.world())) throw new IllegalArgumentException("a place in " + p.world() + ", and this is " + out.world()); }
    private static void known(Cause c) {
        if (!(c instanceof Values.C v)) throw new IllegalArgumentException("a cause comes from Cause.of");
        for (String s : v.spared()) if (!SPARED.contains(s) && s.indexOf(':') < 1) try { UUID.fromString(s); } catch (IllegalArgumentException e) { throw new IllegalArgumentException("nobody knows how to spare " + s); }
    }

    @Override public Deed hold(Rule rule) {
        Values.R r = checked(rule);
        UUID id;
        Ruling d;
        int k = 0;
        do d = new Ruling(this, id = UUID.nameUUIDFromBytes(Ruling.bytes(new UUID(0, k++), 0, r)), r, 0); while (!out.keep(d.number, r.by(), Ruling.bytes(id, 0, r)));
        Ruling it = d;
        rules.put(d.number, d);
        out.soon(() -> { if (!it.over) holds(it, it.rule); });
        return d;
    }

    /** From this tick on so, and who stands there is asked whether he still bears it. */
    private void holds(Ruling d, Values.R now) {
        Values.R was = d.since == 0 ? null : d.rule;
        d.rule = now;
        d.since = engine.world() + 1;
        out.change(d.number, d.bytes());
        // it spares blocks, and for creatures no number of these means anything
        if (!d.cause.may("blocks")) return;
        Place p = now.at();
        if (!d.cause.may("falls")) out.hear(new Line.Holds(d.number));
        out.hear(new Line.Rule(d.number, Run.rule(d.number, p.x(), p.y(), p.z(), now.radius(), now.times(), now.plus(), d.since, now.over())));
        d.judged.clear();
        if (was != null && !(was.at().equals(p) && was.radius() == now.radius())) judges(d, was);
        d.judged.clear();
        judges(d, now);
    }
    /** What is in memory of it; the rest when it comes ({@link #came}). */
    private void judges(Ruling d, Values.R r) { for (long c : out.land()) if (meets(r, c)) judge(d, r, c); }
    private static boolean meets(Values.R r, long c) {
        double x = At.cx(c) << 4, z = At.cz(c) << 4, a = Math.max(0, Math.max(x - r.at().x(), r.at().x() - x - 16)), b = Math.max(0, Math.max(z - r.at().z(), r.at().z() - z - 16));
        return a * a + b * b <= r.radius() * r.radius();
    }
    private void judge(Ruling d, Values.R r, long c) { if (d.judged.add(c)) out.hear(new Line.Give(0, Run.judge(d.number, c, r.at().x(), r.at().y(), r.at().z(), r.radius()))); }

    /** That chunk has come into memory: rules that were said while it was away are judged there, once. On the world's thread. */
    public void came(long chunk) { if (!rules.isEmpty()) here.add(chunk); }
    private final List<Long> here = new ArrayList<>();

    void change(Ruling d, Rule to) { Values.R r = checked(to); out.soon(() -> { if (d.over) return; if (d.since == 0) d.rule = r; else holds(d, r); }); }
    void end(Ruling d) {
        out.soon(() -> {
            if (d.over) return;
            d.over = true;
            rules.remove(d.number);
            if (d.since == 0) return;
            d.since = 0;
            out.change(d.number, d.bytes());
            if (!d.cause.may("blocks")) return;
            out.hear(new Line.Rule(d.number, null));
            // another rule that is left may be more than is borne without this one
            d.judged.clear();
            judges(d, d.rule);
        });
    }

    private Values.R checked(Rule rule) {
        if (!(rule instanceof Values.R r)) throw new IllegalArgumentException("a rule comes from Rule.at");
        here(r.at());
        known(r.by());
        for (String w : r.times().keySet()) {
            if (w.equals("weight") || w.equals("air")) throw not("makes " + w + " another");
            if (!Run.rules(w)) throw new IllegalArgumentException("nobody knows what " + w + " is");
            if (w.contains("/") && facts.substance(w.substring(w.indexOf('/') + 1)) == null) throw new IllegalArgumentException("nobody knows what " + w.substring(w.indexOf('/') + 1) + " is");
        }
        for (String w : r.plus().keySet()) { if (w.equals("weight")) throw not("adds to " + w); if (!Run.STIRS.contains(w)) throw new IllegalArgumentException("nobody knows what " + w + " is"); if (r.plus().get(w)[1] != 0) throw not("has a " + w + " go up and down"); }
        if (r.at().frame() != null) throw not("holds round a body");
        if (r.stick()) throw not("sticks to matter that moves");
        return r;
    }
    @Override public void touched(Place from, Place to, Cause by) {
        here(from);
        here(to);
        known(by);
        if (from.frame() != null || to.frame() != null) throw not("changes blocks of what moves");
        // he takes away what was there, and wants nothing to come of it
        if (!by.may("blocks")) return;
        long a = At.of(floor(Math.min(from.x(), to.x())), floor(Math.min(from.y(), to.y())), floor(Math.min(from.z(), to.z()))), b = At.of(floor(Math.max(from.x(), to.x())), floor(Math.max(from.y(), to.y())), floor(Math.max(from.z(), to.z())));
        long n = named(Gift.at(from, 0, by), 0).number;
        out.soon(() -> { if (!by.may("falls")) out.hear(new Line.Holds(n)); out.hear(new Line.Give(0, Run.touched(n, a, b))); });
    }
    private static int floor(double v) { return (int) Math.floor(v); }
    /** A name for what somebody does there that no word of the language says: blocks another law takes, and the like. */
    public long deed(Place at, Cause by) { here(at); known(by); return named(Gift.at(at, 0, by), 0).number; }

    @Override public List<Deed> deeds(String mod) { List<Deed> l = new ArrayList<>(); for (Doing d : live.values()) if (d.cause.mod().equals(mod)) l.add(d); for (Ruling d : rules.values()) if (d.cause.mod().equals(mod)) l.add(d); l.sort(Comparator.comparing(Deed::id)); return l; }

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
        if (what == null || !heard(what) || sweeps.contains(w.deed())) return;
        Note why = what.equals("broken") ? engine.why(w.at()).stream().filter(n -> n.tick() == w.tick() && n.why() != Note.Why.STRUCK).reduce((a, b) -> b).orElse(null) : null;
        tell(news(what, w.at(), w.tick(), w.deed(), what.equals("laid") ? 0 : value.code(), what.equals("laid") ? value.code() : 0, w.piece(), why));
    }

    /** Whether some mod's guard keeps what stands there, or keeps that place free, from the deed. Asked once for each. On the world's thread. */
    public boolean keeps(Ask q) {
        if (!out.cause(q.deed()).may("blocks")) return true;
        if (guards.isEmpty() || sweeps.contains(q.deed())) return false;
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
    public boolean waits() { return !live.isEmpty() || !rules.isEmpty(); }

    /** Whether something here goes by the engine's clock that the engine itself knows nothing of: then the clock may not stand still, whatever rests. */
    public boolean timed() {
        for (Doing d : live.values()) if (d.due > 0 && !d.asleep) return true;
        for (Ruling d : rules.values()) if (d.since > 0 && d.until() != Long.MAX_VALUE) return true;
        return !orphans.isEmpty();
    }

    /** The tick is about to be over: what comes in it has come. On the world's thread, before the engine hears that it is over. */
    public void tick() {
        long now = engine.world() + 1;
        for (long d : orphans) out.hear(new Line.Rule(d, null));
        orphans.clear();
        for (long c : here) for (Ruling d : rules.values()) if (d.since != 0 && d.cause.may("blocks") && meets(d.rule, c)) judge(d, d.rule, c);
        here.clear();
        for (Doing d : live.values()) {
            if (d.due == 0) continue;
            if (d.due < 0) {
                if (d.asleep || out.where(d.gift.at()) == null) continue;
                // it is back, and so much is left of its time as there was
                if (again.remove(d)) out.hear(new Line.Off(d.number));
                d.due = d.spent > 0 ? now - d.spent : now - 1 - d.due;
                d.spent = 0;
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
            if (d.due > now || d.asleep) continue;
            if (d.lasts() && now < d.until()) { presses(d, now); continue; }
            double[] q = d.gift.push();
            if (!d.lasts() && d.pushes()) { thrust(d, q, 1, true, 0); }
            d.came = d.over = true;
            live.remove(d.number);
            d.gift.put().forEach((s, kg) -> { double seen = kg > 0 && bursts(s, kg) ? Run.vents(facts, s, kg, d.deep) : kg; if (seen > 0) out.burst(d.number, d.cause, d.at, s, seen, true); });
            if (d.gift.heat() > 0) out.burst(d.number, d.cause, d.at, "heat", d.gift.heat() / TNT, true);
            if (heard("done")) tell(new Told("done", d.gift.at(), now, d.cause, Map.of("late", 0.), Map.of("deed", d.id.toString())));
        }
        for (Ruling d : rules.values()) if (d.since != 0 && now >= d.until()) {
            end(d);
            if (heard("done")) tell(new Told("done", d.rule.at(), now, d.cause, Map.of("late", 0.), Map.of("deed", d.id.toString())));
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
