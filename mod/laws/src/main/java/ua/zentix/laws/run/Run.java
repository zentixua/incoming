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
    final Facts facts;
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
    public static Mail landed(Loose l, long place) { return new Landed(l, place, Mails.How.LIES); }
    public static Mail dropped(Loose l, long place) { return new Landed(l, place, Mails.How.ITEM); }
    /** It broke to bits there. */
    public static Mail shattered(Loose l, long place) { return new Landed(l, place, Mails.How.BITS); }
    /** Something of that deed that is flown outside hits that face of a block: Pa and N·s, and its speed, m/s, which is the most that anything it breaks loose gets; what it does there the laws say. */
    public static Mail knock(long deed, long at, int face, double peak, double push, double speed) { return new Knock(deed, at, (byte) face, peak, push, speed / 20); }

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
        Buildings.own(s, touched, this);
        Fires fires = new Fires(s, this);
        Hits hits = new Hits();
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
            case Fly f -> down.flies(f);
            case Dug d -> { s.own(toSet(d.chunks())); for (int k = 0; k < d.at().length; k++) { int c = s.at(d.at()[k]); if (c != 0 && (d.code()[k] == 0 || d.code()[k] == c)) hits.dig(d, k); } }
            case Lies l -> lies.add(l);
            case Landed l -> landed.add(l);
            case Knock k -> { if (At.y(k.at()) >= bottom && s.at(k.at()) != 0) hits.add(k.at(), new Hits.Hit(k.deed(), k.face(), k.peak(), k.push(), k.speed())); }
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
        for (Landed l : landed) down.landed(l);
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
    static Set<Long> toSet(long[] l) { Set<Long> s = new TreeSet<>(); for (long v : l) s.add(v); return s; }

    Stuff stuff(int c) { return c == 0 ? Stuff.AIR : facts.stuff(c); }
    /** What stands there; under the world's lowest block nothing gives. */
    Stuff stands(Sees s, long at) { return At.y(at) < bottom ? FIRM : stuff(s.at(at)); }
    boolean built(int c) { return c != 0 && Hangs.built(facts.stuff(c)); }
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

    @Override public boolean said(Mail m) { return m instanceof Burst b && b.given() || m instanceof Dug d && d.given() || m instanceof Lain l && l.given(); }

    @Override public int ahead(Mail m) { return m instanceof Burst b ? reach(b) : m instanceof Blow || m instanceof Goes || m instanceof Dug || m instanceof Lain ? 0 : -1; }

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
