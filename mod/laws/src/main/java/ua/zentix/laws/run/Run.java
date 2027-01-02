package ua.zentix.laws.run;

import ua.zentix.base.api.Material;
import ua.zentix.destruction.law.Stuff;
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
    public Mail lies(long deed, long at, String substance, double kg, int way) { return lain(deed, at, substance, kg, way, true); }
    Lain lain(long deed, long at, String substance, double kg, int way, boolean given) { return new Lain(deed, at, substance, kg, (byte) way, Digs.reach(kg * facts.substance(substance).get("bursts") / 4.6e6, facts.digs()), given); }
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

    /** A push on what stands in a ball, N·s: what is loose flies, what is joined bears it or breaks. */
    public static Mail shove(long deed, double x, double y, double z, double radius, double px, double py, double pz) { return new Shove(deed, x, y, z, radius, px, py, pz); }

    @Override public void step(Step s) {
        // whoever does anything to a block has the whole building it is in for himself, or another step of this tick could answer for the same block
        Set<Long> touched = new TreeSet<>(Hangs.ORDER);
        for (Mail m : s.mail) switch (m) {
            case Rest r -> touched.add(r.at());
            case Light l -> touched.add(l.at());
            case Bell b -> touched.add(b.at());
            // it may hang together with more by now than when it was answered for
            case Goes g -> { s.own(toSet(g.chunks())); for (long c : g.chunks()) for (Kept k : s.kept(c)) if (k instanceof Awake a && a.goes(s.tick)) for (long at : a.at()) touched.add(at); }
            default -> { }
        }
        Hits hits = new Hits();
        for (Mail m : s.mail) if (m instanceof Touched t) absent(s, t, hits);
        for (long a : Buildings.stood(s, this, hits.absent.keySet())) touched.add(a);
        Buildings.own(s, touched, this);
        Fires fires = new Fires(s, this);
        Bursts bursts = new Bursts(s, this);
        Slides slides = new Slides(s, this);
        Pieces down = new Pieces(s, hits, slides, this);
        List<Rest> rests = new ArrayList<>();
        List<Slips> slips = new ArrayList<>();
        List<Lain> lain = new ArrayList<>();
        List<Lies> lies = new ArrayList<>();
        List<Burst> off = new ArrayList<>();
        List<Landed> landed = new ArrayList<>();
        for (Mail m : s.mail) switch (m) {
            case Burst b -> off.add(b);
            case Blow b -> hits.blow(b);
            case Goes g -> { }
            case Touched t -> { }
            case Fly f -> down.flies(f);
            case Dug d -> { s.own(toSet(d.chunks())); for (int k = 0; k < d.at().length; k++) { int c = s.at(d.at()[k]); if (c != 0 && (d.code()[k] == 0 || d.code()[k] == c)) hits.dig(d, k); } }
            case Lies l -> lies.add(l);
            case Landed l -> landed.add(l);
            case Knock k -> { if (At.y(k.at()) >= bottom && s.at(k.at()) != 0) hits.add(k.at(), new Hits.Hit(k.deed(), k.face(), k.peak(), k.push(), k.speed())); }
            case Shove p -> shoved(s, p, hits);
            case Rest r -> rests.add(r);
            case Slips l -> slips.add(l);
            case Lain l -> { s.own(toSet(l.chunks())); lain.add(l); }
            case Light l -> fires.light(l);
            case Bell b -> fires.bell(b, hits);
            default -> throw new IllegalStateException(m.toString());
        }
        bursts.goOff(off);
        // who comes first to one place: by the piece, never by where in the world it is
        lies.sort(Comparator.<Lies>comparingLong(l -> l.f().piece().tick()).thenComparing(l -> l.f().piece().at(), Hangs.ORDER));
        for (Lies l : lies) down.meets(l);
        new Digs(s, this).digs(lain, hits);
        Set<Long> gone = new Buildings(s, fires, slides, this).ask(hits);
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
    private void absent(Step s, Touched t, Hits hits) {
        s.own(toSet(t.chunks()));
        for (int y = Math.max(bottom, At.y(t.from())); y <= Math.min(top - 1, At.y(t.to())); y++) for (int x = At.x(t.from()); x <= At.x(t.to()); x++) for (int z = At.z(t.from()); z <= At.z(t.to()); z++) {
            long at = At.of(x, y, z);
            int was = s.was(at);
            if (was != 0 && was != s.at(at) && !built(s.at(at))) { hits.absent.merge(at, t.deed(), Math::min); }
        }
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
            for (long a : on) hits.add(a, new Hits.Hit(p.deed(), (byte) f, 1e9, Math.abs(push[k]) / on.size(), FASTEST));
        }
    }

    static Set<Long> toSet(long[] l) { Set<Long> s = new TreeSet<>(); for (long v : l) s.add(v); return s; }

    Stuff stuff(int c) { return c == 0 ? Stuff.AIR : facts.stuff(c); }
    /** What stands there; under the world's lowest block nothing gives. */
    Stuff stands(Sees s, long at) { return At.y(at) < bottom ? FIRM : stuff(s.at(at)); }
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

    @Override public long mg(int c) { return c == 0 ? 0 : Math.round(stuff(c).mass() * 1e6); }
    /** Land carries nothing from one end to the other: only what is built does. */
    @Override public boolean bare(int c) { return !built(c); }
    @Override public double store(int c) { Facts.Store e = c == 0 ? null : facts.store(c); return e == null ? 0 : reach(new Charge(e.substance(), e.kg())) + thrown(FASTEST); }

    @Override public double range(Mail m) {
        return switch (m) {
            case Burst b -> reach(b) + thrown(FASTEST);
            case Blow b -> thrown(FASTEST);
            case Knock k -> thrown(k.speed());
            case Dug d -> thrown(d.speed());
            case Lain l -> l.reach() + thrown(FASTEST);
            case Shove p -> thrown(FASTEST);
            case Touched t -> thrown(FASTEST);
            case Goes g -> thrown(FASTEST);
            // what it hits may fly on with the speed it has by then, and no quicker (Hits.Hit)
            case Lies l -> l.f().hard() ? thrown(l.f().speed()) : 1;
            case Fly f -> (f.hard() ? thrown(Math.sqrt(f.speed() * f.speed() + 2 * G * (HIGH + Math.max(0, f.y())))) : 0) + 2 + Math.hypot(f.vx(), f.vz()) * (Math.max(0, f.vy()) + Math.sqrt(f.vy() * f.vy() + 2 * G * (HIGH + Math.max(0, f.y())))) / G;
            case Bell b -> 0;
            case Slips l -> thrown(Slides.PACE) + Slides.WIDE;
            default -> 1;
        };
    }
    /** How far a piece of that speed can come. What is flown outside comes back as something said, like a player's doing: nobody waits for it. */
    private double thrown(double v) { return outside ? 1 : 2 + v / G * Math.sqrt(v * v + 2 * G * HIGH); }

    @Override public boolean said(Mail m) { return m instanceof Burst b && b.given() || m instanceof Dug d && d.given() || m instanceof Lain l && l.given() || m instanceof Shove; }

    @Override public int ahead(Mail m) { return m instanceof Burst b ? reach(b) : m instanceof Blow || m instanceof Goes || m instanceof Dug || m instanceof Lain || m instanceof Shove ? 0 : -1; }

    @Override public double head(Mail m) {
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
