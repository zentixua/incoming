package ua.zentix.laws.here;

import ua.zentix.destruction.law.Front;
import ua.zentix.laws.core.*;
import ua.zentix.laws.here.Mails.*;

import java.io.*;
import java.util.*;

/** The laws of this trial behind the account's door: the real front, the real solid; a plain flight of pieces; a fire in slow steps. No gas and no light. */
public final class Here implements Laws {
    /** Blocks a tick, squared: 9.81 m/s². */
    static final double G = 9.81 / 400;
    /** Blocks of the made-up world from its ground up; nothing is laid over its top. */
    public static final int HIGH = 24;
    /** No piece flies quicker than this, 60 m/s, as {@code Break} has it. */
    static final double FASTEST = 3;

    public static Mail burst(long deed, long at, double kg) { return new Burst(deed, at, kg, true); }
    public static Mail light(long deed, long at) { return new Light(deed, at); }

    @Override public void step(Step s) {
        // whoever does anything to a block has the whole building it is in for himself, or another step of this tick could answer for the same block
        Set<Long> touched = new TreeSet<>(Buildings.ORDER);
        for (Mail m : s.mail) switch (m) { case Rest r -> touched.add(r.at()); case Light l -> touched.add(l.at()); case Bell b -> touched.add(b.at()); default -> { } }
        Buildings.own(s, touched);
        Fires fires = new Fires(s);
        Hits hits = new Hits();
        List<Rest> rests = new ArrayList<>();
        List<Lies> lies = new ArrayList<>();
        for (Mail m : s.mail) switch (m) {
            case Burst b -> Bursts.goesOff(s, b);
            case Blow b -> hits.blow(b);
            case Fly f -> Pieces.flies(s, f);
            case Lies l -> lies.add(l);
            case Rest r -> rests.add(r);
            case Light l -> fires.light(l);
            case Bell b -> fires.bell(b, hits);
            default -> throw new IllegalStateException(m.toString());
        }
        // who comes first to one place: by the piece, never by where in the world it is
        lies.sort(Comparator.<Lies>comparingLong(l -> l.f().piece().tick()).thenComparing(l -> l.f().piece().at(), Buildings.ORDER));
        Pieces down = new Pieces(s, hits);
        for (Lies l : lies) down.meets(l);
        Set<Long> gone = new Buildings(s, fires).ask(hits);
        for (Lies l : lies) down.lies(l, gone);
        for (Rest r : rests) down.rests(r, gone, fires);
        fires.keep();
    }
    static Set<Long> toSet(long[] l) { Set<Long> s = new TreeSet<>(); for (long v : l) s.add(v); return s; }

    @Override public long mg(short c) { return Matter.mg(c); }
    @Override public boolean bare(short c) { return c == Matter.AIR; }
    @Override public double store(short c) { return c == Matter.STORE ? reach(Matter.STORE_KG) + thrown(FASTEST) : 0; }

    @Override public double range(Mail m) {
        return switch (m) {
            case Burst b -> reach(b.kg()) + thrown(FASTEST);
            case Blow b -> thrown(b.throwsAt());
            case Fly f -> 2 + Math.hypot(f.vx(), f.vz()) * (Math.max(0, f.vy()) + Math.sqrt(f.vy() * f.vy() + 2 * G * (40 + f.y()))) / G;
            case Bell b -> 0;
            default -> 1;
        };
    }
    /** How far a piece of that speed can come from a height of 40 blocks. */
    private static double thrown(double v) { return 2 + v / G * Math.sqrt(v * v + 2 * G * 40); }

    @Override public double head(Mail m) {
        return !(m instanceof Burst b) || !b.given() ? 0 : heads.computeIfAbsent(b.kg(), kg -> {
            double h = 0;
            for (double r = 1; r <= reach(kg); r++) h = Math.max(h, r - Bursts.ticks(b, r) * 20);
            return h;
        });
    }
    /** Answers that hang on a weight alone, kept: they are asked at every look. */
    private final Map<Double, Double> heads = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<Double, Integer> reaches = new java.util.concurrent.ConcurrentHashMap<>();
    private int reach(double kg) { return reaches.computeIfAbsent(kg, Front::reach); }

    @Override public Mail mail(DataInput i) throws IOException { return Mails.mail(i); }
    @Override public Kept kept(DataInput i) throws IOException { return Mails.kept(i); }

    @Override public long has(Mail m, int kind) { Fly f = m instanceof Fly g ? g : m instanceof Lies l ? l.f() : null; return f == null ? 0 : kind == Holder.KG ? f.mg() : Pieces.has(f.mg(), f.vx(), f.vy(), f.vz(), kind); }
    @Override public long lacks(Kept k) { return k instanceof Fire f ? f.burnt() : 0; }
    /** For the trial's own questions. */
    public static String what(Mail m) { return m.getClass().getSimpleName(); }
    public static boolean store(Mail m) { return m instanceof Burst b && !b.given(); }
}
