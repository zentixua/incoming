package ua.zentix.laws.run;

import ua.zentix.base.api.Material;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.destruction.law.Under;
import ua.zentix.laws.core.*;
import ua.zentix.laws.run.Mails.*;
import ua.zentix.laws.seam.*;

import java.io.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** The solvers behind the account's door: what comes to some land in a tick goes to the one whose matter it is, and what he says is given and taken on the account. */
public final class Run implements Laws {
    /** Blocks a tick, squared: 9.81 m/s². */
    static final double G = 9.81 / 400;
    /** No piece flies quicker than this, 60 m/s, as {@code Break} has it. */
    static final double FASTEST = 3;
    /** Blocks above the ground a piece is thought to fall at most, when it is asked how far it can come. */
    private static final double HIGH = 40;

    /** What a guard keeps, and what is under the world: it holds and never breaks. Not {@link Stuff#UNKNOWN}: the front goes through that as through air. */
    static final Stuff FIRM = Stuff.of(Material.FIRM, 1).even();

    final Solvers solvers;
    public final Facts facts;
    /** The world's lowest block and the one over its highest. */
    final int bottom, top;
    /** One for all worlds of a server is enough, for an answer says nothing of where it is. */
    final Answers answers;
    public Run(Solvers solvers, int bottom, int top) { this(solvers, bottom, top, new Answers()); }
    public Run(Solvers solvers, int bottom, int top, Answers answers) { this(solvers, bottom, top, answers, false); }
    /** Whether what comes loose is flown by somebody outside, who is told by {@link Engine#aloft} and tells {@link #landed} and {@link #knock}. */
    final boolean outside;
    public Run(Solvers solvers, int bottom, int top, Answers answers, boolean outside) { this.outside = outside; this.answers = answers; this.solvers = solvers; this.facts = solvers.facts(); this.bottom = bottom; this.top = top; }

    public static Mail burst(long deed, long at, String substance, double kg) { return new Burst(deed, at, substance, kg, true); }
    /**
     * It lies there as it goes off: what it digs and cuts by touch, by the land as it is then. To be given for the tick before its burst.
     *
     * @param way the face it lies on is that of the block this way from it, 0 +x, 1 -x, 2 +y, 3 -y, 4 +z, 5 -z; -1: natural ground under it, if that is near enough
     */
    public static Mail lies(Facts f, long deed, long at, String substance, double kg, int way) { return lies(f, deed, at, substance, kg, way, 0); }
    /** The same gone {@code deep} m into that face, which it has to have: of it only {@link #vents} bursts where it went in, and that is to be given as its burst. */
    public static Mail lies(Facts f, long deed, long at, String substance, double kg, int way, double deep) { return lain(f, deed, at, substance, kg, way, deep, true); }
    static Lain lain(Facts f, long deed, long at, String substance, double kg, int way, double deep, boolean given) { return new Lain(deed, at, substance, kg, (byte) way, deep, Digs.reach(tnt(f, substance, kg), f.digs(), deep), given); }
    /** Of so many kg that deep in the ground, what comes out again. */
    public static double vents(Facts f, String substance, double kg, double deep) { if (!(deep > 0)) return kg; double v = kg * Under.vents(tnt(f, substance, kg), deep); return tnt(f, substance, v) < Under.LEAST ? 0 : v; }
    /** What touch cuts is known by the weight of TNT, J a kilogram. */
    static double tnt(Facts f, String substance, double kg) { return kg * f.substance(substance).get("bursts") / 4.6e6; }
    /** See {@link Heave}: for a charge whose burst goes another way than {@link #burst}, which sends its own shake. */
    public static Mail heave(long deed, long at, double kg, double depth, ua.zentix.destruction.law.GroundShock.Medium in) { return new Heave(deed, at, kg, depth, in); }
    public static Mail light(long deed, long at) { return new Light(deed, at); }

    /** A charge has crushed these blocks where it touched them: they are in bits. To be given for the tick before its burst, whose front then finds the hole. Land among them goes too. */
    public static Mail bored(long deed, long[] at) { boolean[] b = new boolean[at.length]; Arrays.fill(b, true); return new Dug(deed, at, new int[at.length], new float[3 * at.length], b, true); }
    /** The same where some of it is thrown out whole: {@code way} m/s, three numbers a block; {@code bits}: these are crushed. */
    public static Mail dug(long deed, long[] at, double[] way, boolean[] bits) { return new Dug(deed, at, new int[at.length], ways(way), bits.clone(), true); }
    static float[] ways(double[] v) {
        float[] w = new float[v.length];
        for (int k = 0; k < v.length; k += 3) { double l = Math.sqrt(v[k] * v[k] + v[k + 1] * v[k + 1] + v[k + 2] * v[k + 2]) / 20, less = (l > FASTEST ? FASTEST / l : 1) / 20; for (int q = 0; q < 3; q++) w[k + q] = (float) (v[k + q] * less); }
        return w;
    }
    /** It lies there now as a block, or over it if that place is taken; on the third it is an item. */
    public static Mail landed(Loose l, long place) { return landed(l, place, l.code()); }
    /** The same, and it is that block now: turned, or what is left of it. */
    public static Mail landed(Loose l, long place, int as) { return new Landed(l, place, Mails.How.LIES, as); }
    public static Mail dropped(Loose l, long place) { return new Landed(l, place, Mails.How.ITEM, l.code()); }
    /** It broke to bits there. */
    public static Mail shattered(Loose l, long place) { return new Landed(l, place, Mails.How.BITS, l.code()); }
    /** Something of that deed that is flown outside hits that face of a block: Pa and N·s, and its speed, m/s, which is the most that anything it breaks loose gets; what it does there the laws say. */
    public static Mail knock(long deed, long at, int face, double peak, double push, double speed) { return new Knock(deed, at, (byte) face, peak, push, speed / 20); }

    /** Pa on its face that a block bears for long: as one of a wall three wide held all round, by the strip of {@link ua.zentix.destruction.law.Break}. To tell people; the laws go by the spans there are, and a short blow has to be harder. */
    public static double bears(Stuff s) {
        double pane = 16 / 6. * 2 * s.bend() * s.thickness() * s.thickness();
        return switch (s.form()) { case VOID -> 0; case LOOSE, CROWN -> s.bend(); case PANE -> pane; case PLATE -> pane / 9; case FIRM -> Double.POSITIVE_INFINITY; };
    }

    /** Blocks between these corners, both included, were changed in this tick by whoever says so: what those bore that are gone is judged. What he has put there stands until something comes to it. */
    public static Mail touched(long deed, long from, long to) { return new Touched(deed, from, to); }
    /** The same of these blocks alone, which another law or the game has taken in this tick. */
    public static Mail took(long deed, long[] at, boolean slow) { return new Took(deed, at, slow); }
    /** Ticks: what comes to one building bit by bit, rubble and fire, is one question for so many (G): in each tick a tower would be asked anew. Counted by the world's clock, so that all of it meets. */
    public static final int EVERY = 10;
    /** From that tick to the next such question. */
    public static long next(long tick) { return EVERY - Math.floorMod(tick, EVERY); }
    /** So much of its strength each of these blocks of one chunk has left, 0 to 1, by what it is: to be heard as a {@link Line.Rule}. */
    public static Mail weak(long deed, long[] at, int[] code, float[] left) { return new Weak(deed, at, code, left); }
    /** Whether these still bear what they have to: after a {@link #weak} that says something new. */
    public static Mail asks(long deed, long[] at) { return new Asks(deed, at, new long[0]); }
    /** What {@link #weak} has said, by place: code and share; null: it is another rule. */
    public static Map<Long, Map.Entry<Integer, Float>> weak(Mail rule) {
        if (!(rule instanceof Weak w)) return null;
        Map<Long, Map.Entry<Integer, Float>> m = new TreeMap<>();
        for (int k = 0; k < w.at().length; k++) m.put(w.at()[k], Map.entry(w.code()[k], w.left()[k]));
        return m;
    }

    /** "density", "bears" and its three ways "pull", "crush", "shear", each of all there or, as "bears/iron", of one substance. */
    public static boolean rules(String word) { String w = word.contains("/") ? word.substring(0, word.indexOf('/')) : word; return List.of("density", "bears", "pull", "crush", "shear").contains(w); }
    /** What holds in a ball: to be heard as a {@link Line.Rule}, and {@link #judge} with it. */
    public static Mail rule(long deed, double x, double y, double z, double radius, Map<String, Double> times) { return rule(deed, x, y, z, radius, times, Map.of(), 0, 0); }
    /** What is added in a ball, by its three ways: {@link #STIRS}; from that tick on, for so many seconds, or endless. */
    public static final Set<String> STIRS = Set.of("wind", "ground");
    public static Mail rule(long deed, double x, double y, double z, double radius, Map<String, Double> times, Map<String, double[]> plus, long since, double seconds) { return new Ruled(deed, x, y, z, radius, new TreeMap<>(times), new TreeMap<>(plus), since, seconds); }
    /** A rule of that deed has begun, changed or ended in that chunk. */
    public static Mail judge(long deed, long chunk, double x, double y, double z, double radius) { return new Judge(deed, chunk, x, y, z, radius); }
    /** What lies loose there of that substance is taken away, whole blocks, at most so many kg. */
    public static Mail sweep(long deed, double x, double y, double z, double radius, String substance, double kg) { return new Sweep(deed, x, y, z, radius, substance, Math.round(Math.min(kg, 1e12) * 1e6)); }

    /** A push on what stands in a ball, N·s: what is loose flies, what is joined bears it or breaks. */
    public static Mail shove(long deed, double x, double y, double z, double radius, double px, double py, double pz) { return new Shove(deed, x, y, z, radius, px, py, pz, 0); }
    /** The same by a force that lasts so many seconds: its pressure counts, which a strong thing bears for ever. */
    public static Mail press(long deed, double x, double y, double z, double radius, double px, double py, double pz, double seconds) { return new Shove(deed, x, y, z, radius, px, py, pz, seconds); }

    @Override public void step(Step s) {
        // whoever does anything to a block has the whole building it is in for himself, or another step of this tick could answer for the same block
        Set<Long> touched = new TreeSet<>(Hangs.ORDER);
        for (Mail m : s.mail) switch (m) {
            case Rest r -> touched.add(r.at());
            case Light l -> touched.add(l.at());
            case Bell b -> touched.add(b.at());
            // it may hang together with more by now than when it was answered for
            case Goes g -> { s.own(toSet(g.chunks())); for (long c : g.chunks()) for (Kept k : s.kept(c)) if (k instanceof Awake a && a.goes(s.tick)) for (long at : a.at()) touched.add(at); }
            case Tremor t -> { for (long at : t.at()) touched.add(at); }
            default -> { }
        }
        Hits hits = new Hits();
        for (Mail m : s.mail) if (m instanceof Touched t) absent(s, t, hits); else if (m instanceof Took t) took(s, t, hits);
        for (Mail m : s.mail) if (m instanceof Look l) looks(s, l, hits);
        for (Mail m : s.mail) if (m instanceof Asks a) { s.own(toSet(a.chunks())); for (long at : a.fresh()) hits.fresh.add(at); for (long at : a.at()) if (At.y(at) >= bottom && built(s.at(at)) && !s.loose(at)) hits.ruled.merge(at, a.deed(), Math::min); }
        for (Mail m : s.mail) if (m instanceof Judge j) judged(s, j, hits);
        touched.addAll(hits.ruled.keySet());
        for (long a : Buildings.stood(s, this, hits.absent.keySet())) touched.add(a);
        Buildings.own(s, touched, this);
        Fires fires = new Fires(s, this);
        Slides slides = new Slides(s, this);
        Bursts bursts = new Bursts(s, slides, this);
        Pieces down = new Pieces(s, hits, slides, this);
        List<Rest> rests = new ArrayList<>();
        List<Slips> slips = new ArrayList<>();
        List<Lain> lain = new ArrayList<>();
        List<Lies> lies = new ArrayList<>();
        List<Burst> off = new ArrayList<>();
        List<Heave> heaves = new ArrayList<>();
        List<Landed> landed = new ArrayList<>();
        List<Sweep> sweeps = new ArrayList<>();
        for (Mail m : s.mail) switch (m) {
            case Burst b -> off.add(b);
            case Heave h -> heaves.add(h);
            case Blow b -> hits.blow(b);
            case Goes g -> { }
            case Touched t -> { }
            case Took t -> { }
            case Look l -> { }
            case Asks a -> { }
            case Judge j -> { }
            case Shed t -> { s.own(toSet(t.chunks())); for (long at : t.at()) if (s.at(at) != 0 && !built(s.at(at))) hits.shed.merge(at, t.deed(), Math::min); }
            case Tremor t -> { for (long at : t.at()) if (built(s.at(at)) && !s.loose(at)) hits.shakes.computeIfAbsent(at, a -> new ArrayList<>()).add(t); }
            case Sweep w -> sweeps.add(w);
            case Fly f -> down.flies(f);
            case Dug d -> { s.own(toSet(d.chunks())); for (int k = 0; k < d.at().length; k++) { int c = s.at(d.at()[k]); if (c != 0 && (d.code()[k] == 0 || d.code()[k] == c)) hits.dig(d, k); } }
            case Lies l -> lies.add(l);
            case Landed l -> landed.add(l);
            case Knock k -> { if (At.y(k.at()) >= bottom && s.at(k.at()) != 0) hits.add(k.at(), new Hits.Hit(k.deed(), k.face(), k.peak(), k.push(), k.speed())); }
            case Shove p -> shoved(s, p, hits);
            case Rest r -> rests.add(r);
            case Slips l -> slips.add(l);
            case Stays k -> {
                double j = facts.substance(k.substance()).get("bursts") * 100;
                // what it has turned into seeps out
                if (facts.substance(k.substance()).get("density") > 0) s.move(k.deed(), Holder.GIVEN, Holder.SKY, Holder.KG, Math.round(k.left() * 1e6) - Math.round(k.in() * 1e6));
                s.move(k.deed(), Holder.GIVEN, Holder.GROUND, Holder.J, Math.round(k.left() * j) - Math.round(k.in() * j));
                if (k.in() > 0) s.note(new Note(k.at(), s.tick, k.deed(), Note.Why.WENT_OFF, 0, 0, 0, k.at(), k.substance(), k.in()));
            }
            case Lain l -> { s.own(toSet(l.chunks())); lain.add(l); }
            case Light l -> fires.light(l);
            case Bell b -> fires.bell(b, hits);
            default -> throw new IllegalStateException(m.toString());
        }
        bursts.goOff(off);
        bursts.heave(heaves);
        // who comes first to one place: by the piece, never by where in the world it is
        lies.sort(Comparator.<Lies>comparingLong(l -> l.f().piece().tick()).thenComparing(l -> l.f().piece().at(), Hangs.ORDER));
        for (Lies l : lies) down.meets(l);
        new Digs(s, this).digs(lain, hits);
        Set<Long> gone = new Buildings(s, fires, slides, this).ask(hits);
        for (Sweep w : sweeps) {
            SortedSet<Long> lie = new TreeSet<>(Hangs.ORDER);
            for (long c : w.chunks()) each(s, c, w.x(), w.y(), w.z(), w.r(), at -> { if (s.loose(at) && !gone.contains(at) && facts.holds(s.at(at)).containsKey(w.substance())) lie.add(at); });
            long left = w.mg();
            for (long at : lie) { long mg = mg(s.at(at)) - fires.out(at); if (mg > left) continue; left -= mg; gone.add(at); slides.opens(w.deed(), at); down.swept(w.deed(), at, mg); }
        }
        landed.sort(Comparator.comparingLong((Landed l) -> l.piece().piece().tick()).thenComparing(l -> l.piece().piece().at(), Hangs.ORDER));
        down.asks(lies, landed, rests, gone);
        for (Lies l : lies) down.lies(l, gone);
        for (Landed l : landed) down.landed(l, gone, fires);
        for (Rest r : rests) down.rests(r, gone, fires);
        slides.slips(slips, gone, down.laid);
        slides.sends();
        fires.keep();
    }
    /** A whole block leaves its place with that speed, blocks a tick: from now on it is a piece. */
    void loosens(Step s, long deed, long at, int c, long mg, double vx, double vy, double vz) {
        Write.Piece p = s.take(deed, at, mg);
        s.move(deed, Holder.BLOCKS, Holder.PIECES, Holder.KG, mg);
        if (outside) {
            Loose l = new Loose(deed, p, c, mg, vx, vy, vz);
            for (int k = Holder.J; k < Holder.KINDS; k++) s.move(deed, k == Holder.J ? Holder.SKY : Holder.GROUND, Holder.PIECES, k, has(l, k));
            s.let(l);
            return;
        }
        Fly f = new Fly(deed, p, c, mg, .5, .5, .5, vx, vy, vz, false);
        Pieces.gets(s, f, 0, 0, 0, Holder.SKY, Holder.GROUND);
        s.send(1, f);
    }
    private void judged(Step s, Judge j, Hits hits) {
        Index l = index(s.rules());
        // with nothing said of it, all there is as it was found
        if (l.all.isEmpty()) return;
        each(s, j.chunk(), j.x(), j.y(), j.z(), j.r(), at -> { if (built(s.at(at)) && !s.loose(at) && l.any(at)) hits.ruled.put(at, j.deed()); });
    }
    /** All that stands in a ball within one chunk. */
    private void each(Step s, long chunk, double x, double y, double z, double r, java.util.function.LongConsumer to) {
        s.own(List.of(chunk));
        View v = s.land(chunk);
        int bx = At.cx(chunk) << 4, bz = At.cz(chunk) << 4, x0 = Math.max(bx, (int) Math.floor(x - r)), x1 = (int) Math.min(bx + 15, Math.floor(x + r)), z0 = Math.max(bz, (int) Math.floor(z - r)), z1 = (int) Math.min(bz + 15, Math.floor(z + r));
        int y0 = (int) Math.max(Math.max(bottom, v.low << 4), Math.floor(y - r)), y1 = (int) Math.min(Math.min(top, v.high << 4) - 1, Math.floor(y + r));
        for (int b = y0; b <= y1; b++) { if (v.empty(b >> 4)) { b |= 15; continue; } for (int a = x0; a <= x1; a++) for (int c = z0; c <= z1; c++) { long at = At.of(a, b, c); if (v.at(a, b, c) != 0 && Mails.in(at, x, y, z, r)) to.accept(at); } }
    }

    /** The rules of a tick, those of one block by their place: a mod may have one for each board of a house. */
    private static final class Index {
        final List<Mail> all;
        /** Those by which it blows or shakes. */
        final List<Ruled> stirs = new ArrayList<>();
        final List<Ruled> balls = new ArrayList<>();
        final Map<Long, List<Ruled>> one = new HashMap<>();
        /** Share of its strength, and what the block was. */
        final Map<Long, double[]> weak = new HashMap<>();
        Index(List<Mail> all) { this.all = all; for (Mail m : all) if (m instanceof Weak w) { for (int k = 0; k < w.at().length; k++) { double l = w.left()[k]; int c = w.code()[k]; weak.merge(w.at()[k], new double[]{l, c}, (a, b) -> a[1] == b[1] ? new double[]{Math.min(a[0], b[0]), c} : b); } } else if (m instanceof Ruled r) { if (!r.plus().isEmpty()) stirs.add(r); if (r.r() > 0) balls.add(r); else one.computeIfAbsent(At.of((int) Math.floor(r.x()), (int) Math.floor(r.y()), (int) Math.floor(r.z())), k -> new ArrayList<>()).add(r); } }
        boolean any(long at) { return one.containsKey(at) || weak.containsKey(at) || balls.stream().anyMatch(r -> r.holds(at)); }
    }
    private volatile Index last = new Index(List.of());
    private Index index(List<Mail> l) { Index i = last; if (i.all != l) last = i = new Index(l); return i; }

    boolean stirring(Step s, Hits h) { return !h.shakes.isEmpty() || !index(s.rules()).stirs.isEmpty(); }
    /** What goes by or under these blocks, and by whose deeds. */
    record Stirs(List<Long> at, Struck.Came came, List<Long> deeds) {}
    /**
     * What goes by or under a building that stands there, in s from now. Of several winds the air has one speed, their sum, and so has the ground; a building that reaches out of a ball is in it whole.
     * @param at all that hangs together
     */
    List<Stirs> stirs(Step s, List<Long> at, Collection<Tremor> under) {
        List<Stirs> l = new ArrayList<>();
        List<Ruled> here = index(s.rules()).stirs.stream().filter(r -> at.stream().anyMatch(r::holds)).toList();
        for (String w : List.of("ground", "wind")) {
            double x = 0, z = 0, ends = 0;
            long since = Long.MIN_VALUE;
            List<Long> deeds = new ArrayList<>();
            for (Ruled r : here) if (r.plus().containsKey(w)) { deeds.add(r.deed()); x += r.plus().get(w)[0]; z += r.plus().get(w)[2]; since = Math.max(since, r.since()); ends = Math.max(ends, r.since() / 20. + r.seconds()); }
            if (x == 0 && z == 0) continue;
            double when = (since - s.tick) / 20., lasts = Double.isInfinite(ends) ? Struck.STAYS : ends - since / 20., all = Math.sqrt(x * x + z * z);
            if (!(lasts > 0)) continue;
            if (w.equals("wind")) { l.add(new Stirs(at, new Struck.Wind(when, .6 * all * all, x / all, z / all, lasts), deeds)); continue; }
            if (x != 0) l.add(new Stirs(at, new Struck.Shake(when, Math.abs(x) / 9.81, 0, BEAT, lasts), deeds));
            if (z != 0) l.add(new Stirs(at, new Struck.Shake(when, Math.abs(z) / 9.81, 4, BEAT, lasts), deeds));
        }
        for (Tremor t : under) l.add(new Stirs(at, new Struck.Shake(-t.seconds(), t.g(), t.way(), t.beat(), t.seconds()), List.of(t.deed())));
        return l;
    }
    /** So often a second the ground goes to and fro when nobody says how often: where an earthquake is strongest. */
    private static final double BEAT = 2;

    /** What that block is here and now: by every rule that holds there. Without one the very same object. */
    Stuff ruled(Sees s, long at, int code, Stuff plain) {
        List<Mail> l = s.rules();
        if (l.isEmpty() || code == 0) return plain;
        double d = 1, pull = 1, crush = 1, shear = 1;
        Index all = index(l);
        List<Ruled> here = all.one.getOrDefault(at, List.of());
        if (!all.balls.isEmpty()) { here = new ArrayList<>(here); for (Ruled r : all.balls) if (r.holds(at)) here.add(r); }
        for (Ruled r : here) for (var e : r.times().entrySet()) {
            String word = e.getKey();
            int cut = word.indexOf('/');
            if (cut > 0 && !facts.holds(code).containsKey(word.substring(cut + 1))) continue;
            switch (cut > 0 ? word.substring(0, cut) : word) {
                case "density" -> d *= e.getValue();
                case "pull" -> pull *= e.getValue();
                case "crush" -> crush *= e.getValue();
                case "shear" -> shear *= e.getValue();
                case "bears" -> { pull *= e.getValue(); crush *= e.getValue(); shear *= e.getValue(); }
                default -> { }
            }
        }
        double[] w = all.weak.get(at);
        if (w != null && w[1] == code) { pull *= w[0]; crush *= w[0]; shear *= w[0]; }
        if (d == 1 && pull == 1 && crush == 1 && shear == 1) return plain;
        Stuff.Hold h = plain.hold();
        return new Stuff(plain.name(), plain.form(), plain.density() * d, plain.thickness(), plain.bend() * pull, plain.turn(), plain.opens(), plain.cover(), plain.cut(), plain.natural(), plain.rubble(),
            new Stuff.Hold(h.weight() * d, h.shear() * shear, h.pull() * pull, h.crush() * crush, h.stiffUp(), h.stiffSide()), plain.uneven());
    }

    private void absent(Step s, Touched t, Hits hits) {
        s.own(toSet(t.chunks()));
        boolean falls = s.falls(t.deed());
        List<Long> mine = new ArrayList<>();
        for (int y = Math.max(bottom, At.y(t.from())); y <= Math.min(top - 1, At.y(t.to())); y++) for (int x = At.x(t.from()); x <= At.x(t.to()); x++) for (int z = At.z(t.from()); z <= At.z(t.to()); z++) {
            long at = At.of(x, y, z);
            int was = s.was(at);
            if (!falls) { if (was != 0 && !built(s.at(at))) spares(s, at); continue; }
            if (was != 0 && was != s.at(at) && !built(s.at(at))) { hits.absent.merge(at, t.deed(), Math::min); }
            // what he has put on top of something weighs on it, and is none of it yet; what has anything over it may be a hold he gave it
            else if (!stuff(was).solid() && built(s.at(at)) && tops(s, at, t)) { s.apart(at); mine.add(at); }
        }
        for (long at : mine) { hits.fresh.add(at); long b = Loads.bears(s, this, at); if (At.y(b) >= bottom && built(s.at(b))) hits.ruled.merge(b, t.deed(), Math::min); }
    }
    /** It stands on something built, and nothing stands on it but what came with it. */
    private boolean tops(Step s, long at, Touched t) {
        int x = At.x(at), z = At.z(at), y = At.y(at);
        for (; y < top && built(s.at(x, y, z)); y++) if (y > At.y(t.to()) || stuff(s.was(At.of(x, y, z))).solid()) return false;
        for (y = At.y(at) - 1; y >= bottom && y >= At.y(t.from()) && built(s.at(x, y, z)) && !stuff(s.was(At.of(x, y, z))).solid(); ) y--;
        return y >= bottom && built(s.at(x, y, z));
    }

    private void took(Step s, Took t, Hits hits) {
        s.own(toSet(t.chunks()));
        // blocks beside those of a building that will remember them
        Set<Long> later = new TreeSet<>(Hangs.ORDER);
        if (!s.falls(t.deed())) { for (long at : t.at()) spares(s, at); return; }
        for (long at : t.at()) {
            int was = s.was(at);
            if (was == 0 || was == s.at(at) || built(s.at(at))) continue;
            Awake up = t.slow() ? of(s, at) : null;
            long d = t.deed();
            if (up != null && up.shaken() && up.until() > s.tick + EVERY) {
                Buildings.over(s, d, at);
                beside(s, at, later::add);
                continue;
            }
            hits.absent.merge(at, d, Math::min);
            hits.lost.add(at);
        }
        if (!later.isEmpty()) s.send(next(s.tick), new Asks(t.deed(), later.stream().mapToLong(a -> a).toArray(), new long[0]));
    }
    /** What is built beside that place. */
    private void beside(Step s, long at, java.util.function.LongConsumer to) {
        for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
            long b = At.of(At.x(at) + dx, At.y(at) + dy, At.z(at) + dz);
            if (dx * dx + dy * dy + dz * dz <= 2 && At.y(b) >= bottom && At.y(b) < top && built(s.at(b)) && !s.loose(b)) to.accept(b);
        }
    }

    /** A building that is shaken looks whether somebody has taken a hold of it: who mines a post out of a falling bridge has it fall. Each half second, for as long as it is awake, so it hangs on ticks alone. */
    private void looks(Step s, Look l, Hits hits) {
        s.own(toSet(l.chunks()));
        Awake a = null;
        for (Kept k : s.kept(At.chunk(l.at()))) if (k instanceof Awake b && b.at()[0] == l.at() && b.until() == l.until()) a = b;
        // it has been asked since, and looks by what was said then
        if (a == null || !hits.looked.add(l.at())) return;
        int asked = hits.ruled.size();
        long deed = a.deed();
        for (int k = 0; k < a.at().length; k++) if (a.stands(k, s.tick) && a.code()[k] != 0 && !built(s.at(a.at()[k])) && !hits.absent.containsKey(a.at()[k])) {
            Buildings.over(s, deed, a.at()[k]);
            beside(s, a.at()[k], b -> { if (hits.ruled.putIfAbsent(b, deed) == null) hits.hand.add(b); });
        }
        if (hits.ruled.size() == asked) look(s, a, s.footed(l));
    }
    static void look(Step s, Awake a, boolean closed) {
        long in = next(s.tick);
        if (!a.shaken() || s.tick + in > a.until()) return;
        Look l = new Look(a.at()[0], a.until(), a.chunks());
        if (closed) s.foot(l, toSet(a.chunks()));
        s.send(in, l);
    }

    /** Who wants nothing to come down has taken that block: what is left hangs, as found from now on. What is to go by an earlier answer still goes. */
    private static void spares(Step s, long at) {
        Awake a = of(s, at);
        if (a == null || s.was(at) == s.at(at) || a.next(s.tick - 1) != 0) return;
        s.own(toSet(a.chunks()));
        s.drop(a);
    }
    /** The building that is awake and had that block till now. */
    static Awake of(Step s, long at) {
        for (Kept k : s.kept(At.chunk(at))) if (k instanceof Awake a && a.until() >= s.tick) for (int i = 0; i < a.at().length; i++) if (a.at()[i] == at) { if (a.stands(i, s.tick)) return a; break; }
        return null;
    }

    private static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    /** Each way of it goes to the faces that look against it, evenly; where none does, to all there. */
    private void shoved(Step s, Shove p, Hits hits) {
        s.own(toSet(p.chunks()));
        List<Long> in = new ArrayList<>();
        if (p.r() == 0) { long at = At.of((int) Math.floor(p.x()), (int) Math.floor(p.y()), (int) Math.floor(p.z())); if (At.y(at) >= bottom && s.at(at) != 0) in.add(at); }
        else for (int x = (int) Math.floor(p.x() - p.r()); x <= p.x() + p.r(); x++) for (int y = Math.max(bottom, (int) Math.floor(p.y() - p.r())); y <= Math.min(top - 1, p.y() + p.r()); y++) for (int z = (int) Math.floor(p.z() - p.r()); z <= p.z() + p.r(); z++) {
            double a = x + .5 - p.x(), b = y + .5 - p.y(), c = z + .5 - p.z();
            if (a * a + b * b + c * c <= p.r() * p.r() && s.at(x, y, z) != 0) in.add(At.of(x, y, z));
        }
        double[] push = {p.px(), p.py(), p.pz()};
        for (int k = 0; k < 3; k++) if (push[k] != 0 && !in.isEmpty()) {
            int f = 2 * k + (push[k] > 0 ? 1 : 0);
            List<Long> faces = in.stream().filter(a -> !stands(s, At.of(At.x(a) + D[f][0], At.y(a) + D[f][1], At.z(a) + D[f][2])).solid()).toList(), on = faces.isEmpty() ? in : faces;
            s.move(p.deed(), Holder.GIVEN, Holder.GROUND, Holder.NX + k, Math.round(push[k] * 1000));
            for (long a : on) hits.add(a, new Hits.Hit(p.deed(), (byte) f, p.lasts() == 0 ? 1e9 : Math.abs(push[k]) / on.size() / p.lasts(), Math.abs(push[k]) / on.size(), FASTEST));
        }
    }

    static Set<Long> toSet(long[] l) { Set<Long> s = new TreeSet<>(); for (long v : l) s.add(v); return s; }

    Stuff stuff(int c) { return c == 0 ? Stuff.AIR : facts.stuff(c); }
    /** What stands there; under the world's lowest block nothing gives. */
    Stuff stands(Sees s, long at) { if (At.y(at) < bottom) return FIRM; int c = s.at(at); return ruled(s, at, c, stuff(c)); }
    boolean built(int c) { return c != 0 && Hangs.built(facts.stuff(c)); }
    /** By itself: it is in no building, and the push tears it off where it is. */
    boolean loose(int c) { return c != 0 && facts.stuff(c).form() == Stuff.Form.LOOSE; }
    /** Of what is built; rubble lies on it and is none of it. */
    int part(Sees s, long at) { int c = s.at(at); return c != 0 && built(c) && s.loose(at) ? 0 : c; }
    List<Long> together(Sees s, Collection<Long> from) { return Hangs.together(a -> stuff(part(s, a)), from); }
    boolean leaf(int c) { return c != 0 && facts.stuff(c).form() == Stuff.Form.CROWN; }
    boolean burns(int c) { return facts.turned(c, "burnt") != c; }
    /** What so many mg of that block give as they burn. */
    double joules(int c, long mg) {
        double j = 0, kg = 0;
        for (var e : facts.holds(c).entrySet()) { double b = facts.substance(e.getKey()) == null ? 0 : facts.substance(e.getKey()).get("burns"); kg += e.getValue(); if (b > 0) j += b * e.getValue(); }
        return kg == 0 ? 0 : mg / 1e6 * j / kg;
    }
    double joules(Burst b) { return b.kg() * facts.substance(b.substance()).get("bursts"); }

    // ---- answers that hang on a weight alone are kept: the waiting asks for them at every look ----

    private record Charge(String substance, double kg) { Charge(Burst b) { this(b.substance(), b.kg()); } }
    private final Map<Charge, Integer> reaches = new ConcurrentHashMap<>();
    private final Map<Charge, Double> heads = new ConcurrentHashMap<>();
    Front.Curve curve(Burst b) { return curve(new Charge(b)); }
    Front.Curve curve(String substance, double kg) { return curve(new Charge(substance, kg)); }
    private Front.Curve curve(Charge c) {
        Facts.Substance s = facts.substance(c.substance);
        Front.Curve v = s == null ? null : s.curve(c.kg);
        if (v == null) throw new IllegalArgumentException("does not burst: " + c);
        return v;
    }
    int reach(Burst b) { return reach(new Charge(b)); }
    private int reach(Charge b) { return reaches.computeIfAbsent(b, c -> solvers.front().reach(curve(c))); }

    /** A gift's front comes by its own curve. What the laws set off themselves comes no quicker than anything else of theirs. */
    long ticks(Burst b, double r) { return Math.max(b.given() ? 1 : (long) Math.ceil(r / 20), Math.max(1, (long) Math.ceil(solvers.front().arrives(curve(b), r) * 20))); }

    @Override public boolean looks(Mail m) { return m instanceof Look; }
    @Override public boolean sleeps(Kept k) { return k instanceof Awake; }

    @Override public long mg(int c) { return c == 0 ? 0 : Math.round(stuff(c).mass() * 1e6); }
    /** Land carries nothing from one end to the other: only what is built does. */
    @Override public boolean bare(int c) { return !built(c); }
    @Override public double store(int c) { Facts.Store e = c == 0 ? null : facts.store(c); return e == null ? 0 : reach(new Charge(e.substance(), e.kg())) + thrown(FASTEST); }

    @Override public double range(Mail m) {
        return switch (m) {
            case Burst b -> reach(b) + thrown(FASTEST);
            case Heave h -> Tremors.reach(h.source()) + thrown(FASTEST);
            case Blow b -> thrown(FASTEST);
            case Knock k -> thrown(k.speed());
            case Dug d -> thrown(d.speed());
            // what goes on into a cave bursts there
            case Lain l -> l.reach() + thrown(FASTEST) + (l.deep() > 0 ? Math.max(reach(new Charge(l.substance(), l.kg())), Tremors.reach(new ua.zentix.destruction.law.GroundShock.Source(tnt(facts, l.substance(), l.kg()), l.deep(), ua.zentix.destruction.law.GroundShock.Medium.ROCK))) : 0);
            case Shove p -> thrown(FASTEST);
            case Touched t -> thrown(FASTEST);
            case Took t -> thrown(FASTEST);
            case Look l -> thrown(FASTEST);
            case Asks a -> thrown(FASTEST);
            case Judge j -> thrown(FASTEST);
            case Tremor t -> thrown(FASTEST);
            case Shed t -> thrown(FASTEST);
            case Sweep w -> 1;
            case Goes g -> thrown(FASTEST);
            // what it hits may fly on with the speed it has by then, and no quicker (Hits.Hit)
            case Lies l -> l.f().hard() ? thrown(l.f().speed()) : 1;
            case Fly f -> (f.hard() ? thrown(Math.sqrt(f.speed() * f.speed() + 2 * G * (HIGH + Math.max(0, f.y())))) : 0) + 2 + Math.hypot(f.vx(), f.vz()) * (Math.max(0, f.vy()) + Math.sqrt(f.vy() * f.vy() + 2 * G * (HIGH + Math.max(0, f.y())))) / G;
            case Bell b -> 0;
            case Slips l -> thrown(Slides.PACE) + Slides.WIDE;
            default -> 1;
        };
    }
    /** Blocks past what is taken out from which sand slides after it and a tree's leaves come down: a hole ten deep draws in so much. Each slip sets out anew from where it is. */
    private static final int SPILLS = 16;
    /** How far a piece of that speed can come. What is flown outside comes back as something said, like a player's doing: nobody waits for it. */
    private double thrown(double v) { return outside ? SPILLS : 2 + v / G * Math.sqrt(v * v + 2 * G * HIGH); }

    @Override public boolean said(Mail m) { return m instanceof Burst b && b.given() || m instanceof Dug d && d.given() || m instanceof Lain l && l.given() || m instanceof Stays || m instanceof Heave || m instanceof Shove || m instanceof Sweep; }

    @Override public int ahead(Mail m) { return m instanceof Burst b ? reach(b) : m instanceof Heave h ? Tremors.reach(h.source()) : m instanceof Blow || m instanceof Tremor || m instanceof Shed || m instanceof Goes || m instanceof Dug || m instanceof Lain || m instanceof Shove ? 0 : -1; }

    @Override public double head(Mail m) {
        // one that bursts in a cave is as quick as one that was given there
        if (m instanceof Lain l && l.deep() > 0) return head(new Burst(l.deed(), l.at(), l.substance(), l.kg(), true));
        return !(m instanceof Burst b) || !b.given() ? 0 : heads.computeIfAbsent(new Charge(b), c -> {
            double h = 0;
            for (double r = 1; r <= reach(c); r++) h = Math.max(h, r - ticks(b, r) * 20);
            return h;
        });
    }

    @Override public Mail mail(DataInput i) throws IOException { return Mails.mail(i); }
    @Override public Kept kept(DataInput i) throws IOException { return Mails.kept(i); }

    @Override public long has(Mail m, int kind) { if (m instanceof Landed l) return has(l.piece(), kind); Fly f = m instanceof Fly g ? g : m instanceof Lies l ? l.f() : null; return f == null ? 0 : kind == Holder.KG ? f.mg() : Pieces.has(f.mg(), f.vx(), f.vy(), f.vz(), kind); }
    @Override public long has(Loose l, int kind) { return kind == Holder.KG ? l.mg() : Pieces.has(l.mg(), l.vx(), l.vy(), l.vz(), kind); }
    @Override public Write.Piece lands(Mail m) { return m instanceof Landed l ? l.piece().piece() : null; }
    @Override public long lacks(Kept k) { return k instanceof Fire f ? f.burnt() : 0; }
}
