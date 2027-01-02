package ua.zentix.laws.run;

import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.laws.core.*;
import ua.zentix.laws.run.Mails.*;
import ua.zentix.laws.seam.*;

import java.util.*;
import java.util.function.LongPredicate;
import java.util.stream.IntStream;

/**
 * Whole buildings: what hangs together with the blocks that were hit is asked once, with all that came to it in this tick, and the answer says of each block whether and when it goes, seconds ahead if gas presses so long. What goes later
 * is kept with the building ({@link Awake#goes}) and goes in its own tick.
 */
final class Buildings {
    /** Ticks without a question after which a building sleeps: what it is then counts as found. */
    static final int SLEEPS = 200;
    /** mg: a blade of grass or a torch that is torn off is in bits, and nobody flies it (est.). */
    private static final long LIGHT = 2_000_000;
    private final Step s;
    private final Fires fires;
    private final Run by;
    private final Set<Long> gone = new HashSet<>();

    Buildings(Step s, Fires fires, Run by) { this.s = s; this.fires = fires; this.by = by; }

    /** @return what has gone */
    Set<Long> ask(Hits h) {
        Set<Long> all = new TreeSet<>(Hangs.ORDER);
        all.addAll(h.on.keySet());
        all.addAll(h.blows.keySet());
        all.addAll(h.taken.keySet());
        all.addAll(h.bored.keySet());
        all.addAll(h.ruled.keySet());
        all.addAll(h.shakes.keySet());
        for (long a : h.absent.keySet()) over(s, h.absent.get(a), a);
        List<Collection<Long>> done = new ArrayList<>();
        List<One> todo = new ArrayList<>();
        List<Long> alone = new ArrayList<>();
        Map<Long, Set<Long>> land = new TreeMap<>();
        for (var e : h.bored.entrySet()) if (!by.built(s.at(e.getKey())) && by.stuff(s.at(e.getKey())).form() != Stuff.Form.FIRM) land.computeIfAbsent(e.getValue(), d -> new TreeSet<>(Hangs.ORDER)).add(e.getKey());
        for (var e : h.shed.entrySet()) if (!h.bored.containsKey(e.getKey()) && by.stuff(s.at(e.getKey())).form() != Stuff.Form.FIRM) land.computeIfAbsent(e.getValue(), d -> new TreeSet<>(Hangs.ORDER)).add(e.getKey());
        Set<Long> no = s.kept(land);
        land.forEach((d, l) -> { for (long a : l) if (!no.contains(a)) { new Came(List.of(a), List.of(), h).note(a, d, s.tick, h.bored.containsKey(a) ? Note.Why.CRUSHED : Note.Why.FELL); goes(d, a, 0, 0, 0, Set.of(), h); } });
        // what one's own hands have taken: the building as it stood with it, whatever it falls into without. Two that were one when they were last found, or are one now, are one question
        List<Hand> hands = new ArrayList<>();
        for (long a : h.absent.keySet()) if (hands.stream().noneMatch(o -> o.was.contains(a)) && bore(s, by, a)) {
            Hand n = new Hand();
            n.was.addAll(before(s, by, a, h.absent.keySet()));
            for (long b : n.was) if (by.part(s, b) != 0 && !n.now.contains(b)) { n.now.addAll(building(b, h)); n.up.addAll(awake); }
            for (var i = hands.iterator(); i.hasNext(); ) {
                Hand o = i.next();
                if (Collections.disjoint(o.now, n.now) && Collections.disjoint(o.was, n.was) && Collections.disjoint(o.up, n.up)) continue;
                i.remove();
                n.was.addAll(o.was);
                n.now.addAll(o.now);
                n.up.addAll(o.up);
            }
            hands.add(n);
        }
        for (Hand o : hands) {
            done.add(o.was);
            done.add(o.now);
            awake.clear();
            awake.addAll(o.up);
            if (!o.now.isEmpty()) todo.add(new One(Places.of(o.now), h, o.was));
        }
        for (long a : all) if (!among(done, a) && (by.built(s.at(a)) || by.loose(s.at(a)) && !h.bored.containsKey(a))) { if (s.loose(a)) { alone.add(a); continue; }
            // a fence or a lantern that hangs together with no wall is asked as it stands there, one with a wall is that house's, whichever of it was hit first
            if (by.loose(s.at(a)) && (!by.built(s.at(a)) || by.together(s, List.of(a)).stream().noneMatch(p -> Hangs.house(by.stands(s, p))))) { alone.add(a); continue; }
            Places l = building(a, h); done.add(l); todo.add(new One(l, h));
        }
        lone(alone, h);
        Set<Long> round = new TreeSet<>();
        for (One o : todo) o.round(round);
        s.read(round);
        answers(todo);
        for (One o : todo) o.goes();
        // those nobody asks anything go on by what was said before. Only where it was sent: of land this step came to otherwise the tick may be over already, and the plan that lies there now carried out
        Set<Awake> on = new LinkedHashSet<>();
        for (Laws.Mail m : s.mail) if (m instanceof Goes g) for (long c : g.chunks()) for (Laws.Kept k : s.kept(c)) if (k instanceof Awake a && !asked.contains(a) && a.goes(s.tick)) on.add(a);
        on.stream().sorted(Comparator.comparing(a -> a.at()[0], Hangs.ORDER)).forEach(a -> leave(a, h, s.mail.stream().allMatch(m -> !(m instanceof Goes) || s.footed(m))));
        return gone;
    }

    /** A building somebody has laid hands on: as it stood before, what stands of it, and how it was found if it is awake. */
    private static final class Hand { final Set<Long> was = new TreeSet<>(Hangs.ORDER), now = new TreeSet<>(Hangs.ORDER); final Set<Awake> up = Collections.newSetFromMap(new IdentityHashMap<>()); }

    private static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}}, WAY = IntStream.range(0, 6).mapToObj(Places::way).toArray(int[][]::new);
    /** What hung together with that block before the hands of this tick came to it, or stood on it if it was land; the land they took from under it is listed with it. */
    private static List<Long> before(Step s, Run by, long at, Set<Long> absent) {
        List<Long> from = new ArrayList<>(List.of(at));
        if (!by.built(s.was(at))) for (int[] d : D) { long a = At.of(At.x(at) + d[0], At.y(at) + d[1], At.z(at) + d[2]); if (At.y(a) >= by.bottom) from.add(a); }
        List<Long> l = Hangs.together(a -> At.y(a) < by.bottom ? Run.FIRM : by.stuff(by.built(s.was(a)) && s.lay(a) ? 0 : s.was(a)), from);
        Set<Long> in = new HashSet<>(l), land = new TreeSet<>(Hangs.ORDER);
        for (long a : absent) if (!by.built(s.was(a)) && by.stuff(s.was(a)).solid()) for (int[] d : D) if (in.contains(At.of(At.x(a) + d[0], At.y(a) + d[1], At.z(a) + d[2]))) land.add(a);
        l.addAll(land);
        return l;
    }
    /** Something could hang on it or stand on it. */
    private static boolean bore(Step s, Run by, long at) { return by.stuff(s.was(at)).solid() && !(by.built(s.was(at)) && s.lay(at)); }

    /** Of the buildings these were part of, a block of each part that stands. */
    static Set<Long> stood(Step s, Run by, Set<Long> absent) {
        Set<Long> l = new TreeSet<>(Hangs.ORDER), done = new HashSet<>();
        for (long a : absent) if (!done.contains(a) && bore(s, by, a)) { List<Long> was = before(s, by, a, absent); done.addAll(was); for (long b : was) if (by.part(s, b) != 0) l.add(b); }
        return l;
    }

    /** These blocks' buildings belong to the step. */
    static void own(Step s, Set<Long> blocks, Run by) {
        Buildings b = new Buildings(s, null, by);
        List<Collection<Long>> done = new ArrayList<>();
        for (long a : blocks) if (!among(done, a) && by.built(s.at(a))) { if (s.loose(a)) s.own(List.of(At.chunk(a))); else done.add(b.building(a, new Hits())); }
    }
    private static boolean among(List<Collection<Long>> l, long at) { for (Collection<Long> c : l) if (c.contains(at)) return true; return false; }

    private final List<Awake> awake = new ArrayList<>();
    private final Set<Awake> asked = Collections.newSetFromMap(new IdentityHashMap<>());

    /** What hangs together with this block now, and with whatever was one building with it when that was last found; and all others that share the gas of a charge with it. */
    private Places building(long at, Hits h) {
        awake.clear();
        Set<Blow> shared = Collections.newSetFromMap(new IdentityHashMap<>());
        Places l = by.together(s, List.of(at));
        while (true) {
            Set<Long> chunks = Run.toSet(Mails.chunks(l.at())), more = new HashSet<>();
            for (Awake a : awake) chunks.addAll(Run.toSet(a.chunks()));
            s.own(chunks);
            // what has gone of it ties nothing together any more
            for (long c : chunks) for (Laws.Kept k : s.kept(c)) if (k instanceof Awake a && !awake.contains(a) && a.until() >= s.tick && touches(a.places(), l)) { awake.add(a); for (long b : a.at()) if (!l.has(b) && by.built(by.part(s, b))) more.add(b); }
            if (!h.blows.isEmpty()) for (long a : l.at()) for (Blow b : h.blows.getOrDefault(a, Set.of())) if (b.gas() && shared.add(b)) for (long c : b.at()) if (!l.has(c)) more.add(c);
            if (more.isEmpty()) return l;
            more.add(l.at()[0]);
            Places n = by.together(s, more);
            if (n.size() == l.size()) return l;
            l = n;
        }
    }

    private static boolean touches(Places a, Places b) { for (long p : a.at()) if (b.has(p)) return true; return false; }

    /** One building of this step, with all that comes to it. */
    private final class One {
        private final Places now;
        private final Hits h;
        private final List<Awake> awake;
        private final long[] at, goes, whose;
        private final int[] code;
        private final float[] way;
        /** What lies on each, as it was found and now ({@link Loads}). */
        private final float[] lay, on;
        private final boolean[] lost, taken;
        /** {@link #at}, and where in it each is. */
        private final Places index;
        private final List<Blow> burst;
        private final List<Run.Stirs> stirs = new ArrayList<>();
        private final Map<Long, Double> doing = new TreeMap<>();
        private final long deed;
        private final boolean shaken;
        private final Object what;
        private final Set<Long> firm = new HashSet<>();
        private int[] of;
        private List<Struck.Gone> w;
        private List<Struck.Bent> bent;

        One(Places now, Hits h) { this(now, h, List.of()); }
        /** @param before as it stood before this tick's hands; empty: nobody has laid hands on it */
        One(Places now, Hits h, Collection<Long> before) {
            this.now = now; this.h = h;
            awake = new ArrayList<>(Buildings.this.awake);
            awake.sort(Comparator.comparing(a -> a.at()[0], Hangs.ORDER));
            asked.addAll(awake);
            // as it was found, if it is awake and nothing was added to it: the solid takes no new block into a building
            Awake all = together(awake, now), was = all != null && covers(all, now) ? all : null;
            if (was != null && !was.places().containsAll(before)) was = null;
            if (was != null) index = was.places(); else if (now.containsAll(before)) index = now; else { List<Long> whole = new ArrayList<>(now); whole.addAll(before); index = Places.of(whole); }
            at = index.at();
            int n = at.length;
            code = new int[n];
            goes = new long[n];
            whose = new long[n];
            way = new float[3 * n];
            lay = new float[2 * n];
            on = new float[2 * n];
            for (int i = 0; i < n; i++) { int c = by.part(s, at[i]); boolean hand = c == 0 && h.absent.containsKey(at[i]) && !(was != null && was.goes()[i] != 0); code[i] = was != null ? was.code()[i] : hand ? s.was(at[i]) : c; if (c == 0 && !hand) goes[i] = was != null && was.goes()[i] != 0 ? was.goes()[i] : s.tick - 1; }
            // what is to go by earlier answers and stands yet
            for (Awake a : awake) for (int k = 0; k < a.at().length; k++) {
                int i = a.goes()[k] >= s.tick ? index.of(a.at()[k]) : -1;
                if (i < 0 || goes[i] != 0 || by.part(s, at[i]) != a.code()[k]) continue;
                goes[i] = a.goes()[k];
                whose[i] = a.by()[k];
                System.arraycopy(a.way(), 3 * k, way, 3 * i, 3);
            }
            for (int i = 0; i < n; i++) if (by.part(s, at[i]) != 0) { Loads.on(s, by, at[i], Set.of(), on, i); Loads.on(s, by, at[i], h.fresh, lay, i); }
            for (Awake a : awake) for (int k = 0; k < a.at().length; k++) { int i = a.places() == index ? k : index.of(a.at()[k]); if (i >= 0 && code[i] == a.code()[k]) { lay[2 * i] = a.on()[2 * k]; lay[2 * i + 1] = a.on()[2 * k + 1]; } }
            lost = new boolean[n];
            for (int i = 0; i < n; i++) lost[i] = goes[i] != 0;

            Set<Blow> blows = Collections.newSetFromMap(new IdentityHashMap<>());
            if (!h.blows.isEmpty()) for (long a : now.at()) blows.addAll(h.blows.getOrDefault(a, Set.of()));
            // in the order in which they came to the step, which hangs on what they say alone
            burst = s.mail.stream().filter(m -> m instanceof Blow b && blows.contains(b)).map(m -> (Blow) m).toList();
            Map<Long, Double> felt = new HashMap<>();
            for (Blow b : burst) for (int k = 0; k < b.at().length; k++) if (index.has(b.at()[k])) { double p = b.brings()[Blow.OF * k + 1]; doing.merge(b.deed(), p, Double::sum); felt.merge(b.at()[k], p, Double::sum); pushed(b, k, p); }
            if (!h.on.isEmpty()) for (long a : now.at()) for (Hits.Hit p : h.on.getOrDefault(a, List.of())) { doing.merge(p.deed(), p.push(), Double::sum); felt.merge(a, p.push(), Double::sum); }
            for (long a : h.takes()) if (now.has(a)) doing.merge(h.takes(a), 0., Double::sum);
            h.absent.forEach((a, d) -> { if (index.has(a)) doing.merge(d, 0., Double::sum); });
            h.ruled.forEach((a, d) -> { if (now.has(a)) doing.merge(d, 0., Double::sum); });
            if (!h.shakes.isEmpty()) for (long a : now.at()) for (Tremor t : h.shakes.getOrDefault(a, List.of())) doing.merge(t.deed(), 0., Double::sum);
            // each house that is asked here has its own ground and its own wind
            if (by.stirring(s, h)) for (int[] p : index.parts()) {
                List<Long> own = Arrays.stream(p).mapToObj(i -> at[i]).toList();
                Set<Tremor> under = Collections.newSetFromMap(new IdentityHashMap<>());
                for (long a : own) under.addAll(h.shakes.getOrDefault(a, List.of()));
                stirs.addAll(by.stirs(s, own, s.mail.stream().filter(m -> m instanceof Tremor t && under.contains(t)).map(m -> (Tremor) m).toList()));
            }
            deed = most(doing);
            shaken = !burst.isEmpty() || awake.stream().anyMatch(Awake::shaken) || any(now, h.on.keySet()) || any(now, h.ruled.keySet()) || any(now, h.taken.keySet()) || any(now, h.shakes.keySet()) || any(index, h.lost);

            // what goes by another law than the push: burnt through, or a store that was struck hard enough
            taken = new boolean[n];
            boolean takes = !h.takes().isEmpty();
            for (int i = 0; i < n; i++) if (!lost[i]) { Facts.Store e = by.part(s, at[i]) == 0 ? null : by.facts.store(s.at(at[i])); taken[i] = takes && h.takes(at[i]) != null || e != null && felt.getOrDefault(at[i], 0.) >= e.feels(); }
            what = new What(index, bits(lost), bits(taken), new Floats(lay), new Floats(on), burst, stirs, any(now, h.ruled.keySet()), h.on.isEmpty() ? List.of() : now.stream().map(a -> h.on.getOrDefault(a, List.of())).toList());
        }

        Object key() { return List.of(what, Set.copyOf(firm)); }
        Answers.Said asks() { return ask(at, code, lay, on, lost, taken, open(), index, burst, stirs.stream().map(this::came).toList(), h); }
        /** The land its law will look at: all of it is asked for before, or a dear question would begin anew for each chunk that it finds missing. */
        private void round(Set<Long> chunks) {
            int[] lo = {Integer.MAX_VALUE, Integer.MAX_VALUE}, hi = {Integer.MIN_VALUE, Integer.MIN_VALUE};
            for (long a : at) { lo[0] = Math.min(lo[0], At.x(a)); hi[0] = Math.max(hi[0], At.x(a)); lo[1] = Math.min(lo[1], At.z(a)); hi[1] = Math.max(hi[1], At.z(a)); }
            int edge = 3, low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
            for (long a : at) { low = Math.min(low, At.y(a)); high = Math.max(high, At.y(a)); }
            add(chunks, lo[0] - edge, lo[1] - edge, hi[0] + edge, hi[1] + edge);
            // the front of each charge among them is run anew as far as they go, by cells that stand out over that by an eighth; and the air it can fill round itself
            for (Blow b : burst) if (b.gas()) {
                int x = At.x(b.from()), y = At.y(b.from()), z = At.z(b.from()), far = Math.max(Math.max(Math.max(x - lo[0], hi[0] - x), Math.max(z - lo[1], hi[1] - z)), Math.max(y + 1 - low, high + 1 - y)) + 2;
                int air = 8 + (int) Math.ceil(Math.cbrt(b.kg())), r = Math.max(far + far / 8 + 4, 3 + (int) Math.ceil(6 * Math.cbrt(b.kg())));
                add(chunks, x - r, z - r, x + r, z + r);
                add(chunks, lo[0] - air, lo[1] - air, hi[0] + air, hi[1] + air);
            }
        }
        private static void add(Set<Long> chunks, int x0, int z0, int x1, int z1) { for (int cx = x0 >> 4; cx <= x1 >> 4; cx++) for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) chunks.add(At.chunk(cx, cz)); }
        private double weight() { return at.length * (.01 + .03 * stirs.size() + .2 * burst.stream().filter(Blow::gas).count()); }

        /** For whom the guards are asked: whose doing it is, and whoever did a quarter of it or more. In a raid a house is shaken by dozens, and each block would be asked about for each of them. */
        private Set<Long> whose() {
            double all = 0;
            for (double p : doing.values()) all += p;
            Set<Long> w = new TreeSet<>(Set.of(deed));
            for (var e : doing.entrySet()) if (e.getValue() >= all / 4) w.add(e.getKey());
            return w;
        }

        /** A wind or a shake as the law is told of it, with the blocks it comes to. */
        private Struck.Came came(Run.Stirs u) {
            Map<Long, Integer> k = new HashMap<>();
            int[] now = open();
            for (int i = 0; i < now.length; i++) k.put(at[now[i]], i);
            List<Integer> on = u.at().size() == at.length ? null : u.at().stream().map(k::get).filter(Objects::nonNull).toList();
            return switch (u.came()) { case Struck.Shake q -> new Struck.Shake(q.when(), q.g(), q.way(), q.beat(), q.seconds(), on); case Struck.Wind q -> new Struck.Wind(q.when(), q.pa(), q.wx(), q.wz(), q.seconds(), on); default -> throw new IllegalStateException(); };
        }
        /** Who blew or shook away what of it, whoever else touches it meanwhile. */
        private Map<Long, List<Long>> stirred() {
            if (w.stream().allMatch(g -> g.by() == null)) return Map.of();
            Map<Struck.Came, List<Long>> whose = new HashMap<>();
            for (Run.Stirs u : stirs) whose.merge(came(u), u.deeds(), (a, b) -> { List<Long> l = new ArrayList<>(a); l.addAll(b); return l; });
            Map<Long, List<Long>> m = new TreeMap<>(Hangs.ORDER);
            for (Struck.Gone g : w) if (g.by() != null) m.put(at[of[g.block()]], whose.get(g.by()));
            return m;
        }

        /** What another law takes of it, and by whose doing: he is asked for it, however little he has pushed. Who has taken it himself asks nobody. */
        private Map<Long, Long> takers() {
            Map<Long, Long> m = new TreeMap<>(Hangs.ORDER);
            for (int i : of) if (taken[i] && !h.absent.containsKey(at[i])) { Long d = h.takes(at[i]); if (d != null) m.put(at[i], d); }
            return m;
        }

        /** Where a guard has just kept something of it. */
        private int[] round;
        /** What of it stands in that box: nobody has taken it and nothing has sent it off yet. */
        private List<Long> stands(int[] in) { return IntStream.range(0, at.length).filter(i -> !lost[i] && !taken[i] && At.x(at[i]) >= in[0] && At.y(at[i]) >= in[1] && At.z(at[i]) >= in[2] && At.x(at[i]) <= in[3] && At.y(at[i]) <= in[4] && At.z(at[i]) <= in[5]).mapToObj(i -> at[i]).toList(); }

        /** What goes of it, by what has been said last. */
        List<Long> go() {
            // the same as long as no guard keeps more of it
            if (going != null && kept == firm.size()) return going;
            kept = firm.size();
            of = open();
            Answers.Said said = s.once(key(), null);
            w = said.gone();
            bent = said.bent();
            // who wants nothing to come down leaves hanging what has lost its hold
            if (!s.falls(deed)) w = w.stream().filter(g -> !g.fell()).toList(); else w = held(w);
            List<Long> go = new ArrayList<>();
            for (Struck.Gone g : w) go.add(at[of[g.block()]]);
            // who has taken it himself asks nobody
            for (int i : of) if (taken[i] && !h.absent.containsKey(at[i])) go.add(at[i]);
            return going = go;
        }
        private List<Long> going;
        private int kept;
        /** All but what guards keep. */
        private int[] open() { return firm.isEmpty() ? IntStream.range(0, at.length).toArray() : IntStream.range(0, at.length).filter(i -> !firm.contains(at[i])).toArray(); }

        /** The same, and nothing of it waits in the air for its own moment ({@link Holds}). */
        private List<Struck.Gone> held(List<Struck.Gone> w) {
            long[] when = new long[at.length];
            for (int i = 0; i < at.length; i++) when[i] = goes[i] == 0 ? Holds.EVER : goes[i];
            for (Struck.Gone g : w) when[of[g.block()]] = tick(g.when());
            for (int i : of) if (taken[i]) when[i] = h.absent.containsKey(at[i]) ? s.tick - 1 : s.tick;
            long[] until = Holds.until(index, when, i -> firm.contains(at[i]) || stands(i), i -> by.loose(code[i]));
            Map<Integer, Struck.Gone> by = new TreeMap<>();
            for (Struck.Gone g : w) by.put(g.block(), g);
            for (int k = 0; k < of.length; k++) {
                int i = of[k];
                if (when[i] < s.tick || taken[i] || until[i] == Holds.NONE || until[i] >= when[i]) continue;
                by.put(k, new Struck.Gone(k, (Math.max(s.tick, until[i]) - s.tick + .5) / 20, true, 0, 0, 0));
            }
            return List.copyOf(by.values());
        }
        private long tick(double when) { return s.tick + Math.max(0, (long) Math.floor(when * 20)); }
        /** On land, or beside or under it: nothing else that is solid touches a building and is no part of it. */
        private boolean stands(int i) {
            int[] beside = index.beside();
            for (int o = 0; o < 6; o++) if (beside[18 * i + o] < 0) { int[] d = WAY[o]; long b = At.of(At.x(at[i]) + d[0], At.y(at[i]) + d[1], At.z(at[i]) + d[2]); if (by.stands(s, b).solid() && !(At.y(b) >= by.bottom && s.loose(b))) return true; }
            return false;
        }

        void goes() {
            Map<Long, List<Long>> by = stirred();
            double most = burst.isEmpty() && by.isEmpty() ? quickest(now, h) : Run.FASTEST;
            Map<Long, Long> leads = leads(deed, doing, whose(), go());
            by.forEach((a, l) -> leads.put(a, l.stream().filter(d -> s.kept(List.of(d), List.of(a)).isEmpty()).findFirst().orElse(l.getFirst())));
            for (Struck.Gone g : w) {
                int i = of[g.block()];
                goes[i] = tick(g.when());
                whose[i] = leads.getOrDefault(at[i], deed);
                double v = Math.sqrt(g.vx() * g.vx() + g.vy() * g.vy() + g.vz() * g.vz()) / 20, less = v > most ? most / v : 1;
                way[3 * i] = (float) (g.vx() / 20 * less);
                way[3 * i + 1] = (float) (g.vy() / 20 * less);
                way[3 * i + 2] = (float) (g.vz() / 20 * less);
            }
            for (int i : of) if (taken[i]) { goes[i] = h.absent.containsKey(at[i]) ? s.tick - 1 : s.tick; Long d = h.takes(at[i]); whose[i] = d != null ? d : leads.getOrDefault(at[i], deed); }
            for (Struck.Bent b : bent) { int i = of[b.block()]; if (goes[i] == 0) s.bent(deed, at[i], s.tick + Math.max(0, (long) Math.floor(b.when() * 20)), b.share()); }
            boolean weaker = h.fresh.isEmpty() && h.ruled.keySet().stream().anyMatch(a -> now.has(a) && Buildings.this.by.ruled(s, a, s.at(a), Buildings.this.by.stuff(s.at(a))) != Buildings.this.by.stuff(s.at(a)));
            Came came = new Came(now, burst, h);
            Map<Long, Struck.Gone> went = new HashMap<>();
            for (Struck.Gone g : w) went.put(at[of[g.block()]], g);
            for (long a : now.at()) {
                Struck.Gone g = went.get(a);
                int i = index.of(a);
                if (taken[i] && !firm.contains(a)) came.note(a, whose[i], s.tick, came.taken(a));
                else if (g != null) came.note(a, whose[i], goes[i], !g.fell() ? Note.Why.PUSHED : weaker && burst.isEmpty() && g.by() == null && came.on.isEmpty() ? Note.Why.WEAKENED : Note.Why.FELL);
                came.met(a, deed);
            }
            long last = s.tick;
            for (long g : goes) last = Math.max(last, g);
            // who works on a house that stands it does not keep it awake: it sleeps when it would have
            boolean hand = w.isEmpty() && burst.isEmpty() && !awake.isEmpty() && !any(now, h.on.keySet()) && !any(now, h.takes()) && h.ruled.keySet().stream().noneMatch(a -> now.has(a) && !h.hand.contains(a)) && !any(index, h.absent.keySet());
            long until = hand ? awake.stream().mapToLong(Awake::until).max().orElse(0) : last + SLEEPS;
            for (Awake o : awake) s.drop(o);
            // houses that were asked together for a charge between them are two again: whatever comes next comes to one of them
            for (int[] part : index.parts()) {
                int k = part.length;
                if (k == at.length) { leaves(new Awake(deed, index, code, goes, whose, way, lay, shaken, until)); continue; }
                long[] pa = new long[k], pg = new long[k], pw = new long[k];
                int[] pc = new int[k];
                float[] pv = new float[3 * k], po = new float[2 * k];
                for (int i = 0; i < k; i++) { int j = part[i]; pa[i] = at[j]; pc[i] = code[j]; pg[i] = goes[j]; pw[i] = whose[j]; System.arraycopy(way, 3 * j, pv, 3 * i, 3); System.arraycopy(lay, 2 * j, po, 2 * i, 2); }
                leaves(new Awake(deed, new Places(pa), pc, pg, pw, pv, po, shaken, until));
            }
        }
        private void leaves(Awake a) { s.put(a); leave(a, h, true); Run.look(s, a, by.outside); }
    }

    /**
     * What a guard keeps is ground to all the others, from the start: all are asked, the guards about what goes, and those of whom they keep something once more, till nobody has anything new to say. Before its law is asked again
     * they are asked about what stands round that as well: each answer of the law is seconds, and would only name the next few blocks that are kept.
     */
    private void answers(List<One> all) {
        for (List<One> open = all; !open.isEmpty(); ) {
            List<Step.Question> ask = new ArrayList<>();
            for (One o : open) ask.add(new Step.Question(o.key(), o.weight(), o::asks));
            s.work(ask);
            Map<Long, Set<Long>> places = new TreeMap<>();
            for (One o : open) { List<Long> go = o.go(); for (long d : o.whose()) places.computeIfAbsent(d, x -> new TreeSet<>(Hangs.ORDER)).addAll(go); o.stirred().forEach((a, l) -> { for (long d : l) places.computeIfAbsent(d, x -> new TreeSet<>(Hangs.ORDER)).add(a); }); o.takers().forEach((a, d) -> places.computeIfAbsent(d, x -> new TreeSet<>(Hangs.ORDER)).add(a)); }
            s.kept(places);
            open = open.stream().filter(o -> {
                // what a wind or a shake takes is theirs to be asked for, whoever else touches the house meanwhile
                Map<Long, List<Long>> stirred = o.stirred();
                Set<Long> no = new HashSet<>(refused(o.whose(), o.go().stream().filter(a -> !stirred.containsKey(a)).toList()));
                o.takers().forEach((a, d) -> no.addAll(s.kept(List.of(d), List.of(a))));
                stirred.forEach((a, l) -> no.addAll(refused(l, List.of(a))));
                no.removeAll(o.h.absent.keySet());
                o.round = round(no);
                return o.firm.addAll(no);
            }).toList();
            places.clear();
            List<One> struck = open.stream().filter(o -> o.stirs.isEmpty()).toList();
            for (One o : struck) for (long d : o.whose()) places.computeIfAbsent(d, x -> new TreeSet<>(Hangs.ORDER)).addAll(o.stands(o.round));
            s.kept(places);
            for (One o : struck) o.firm.addAll(refused(o.whose(), o.stands(o.round)));
        }
    }

    /**
     * Blocks round what was kept that are asked about with it: a small house. Of all of a great building it would be a question for each of its blocks in one tick of the world's: 17,000 of them took the engine alone 10 to 29 ms.
     */
    private static final int ROUND = 8;
    private static int[] round(Collection<Long> l) {
        int[] b = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (long a : l) { int[] p = {At.x(a), At.y(a), At.z(a)}; for (int k = 0; k < 3; k++) { b[k] = Math.min(b[k], p[k] - ROUND); b[k + 3] = Math.max(b[k + 3], p[k] + ROUND); } }
        return b;
    }

    /** What of it all of these are refused. What one of them may take goes, in his name ({@link #leads}): a charge that is refused here beside one that is not never saves a wall from him. */
    private Set<Long> refused(Collection<Long> deeds, Collection<Long> places) {
        Set<Long> no = null;
        for (long d : deeds) { Set<Long> k = s.kept(List.of(d), places); if (no == null) no = new HashSet<>(k); else no.retainAll(k); }
        return no == null ? Set.of() : no;
    }

    /** By block whose doing it is that it goes, where that is not {@code first}, who did most: of those who may take it whoever did most. */
    private Map<Long, Long> leads(long first, Map<Long, Double> doing, Collection<Long> deeds, Collection<Long> places) {
        Map<Long, Long> by = new HashMap<>();
        Set<Long> left = new HashSet<>(s.kept(List.of(first), places));
        Map<Long, Double> others = new TreeMap<>();
        for (long d : deeds) if (d != first) others.put(d, doing.get(d));
        while (!left.isEmpty() && !others.isEmpty()) {
            long d = most(others);
            others.remove(d);
            Set<Long> no = s.kept(List.of(d), left);
            for (long a : left) if (!no.contains(a)) by.put(a, d);
            left.retainAll(no);
        }
        return by;
    }

    /** What came to some blocks in this step, for whoever asks why ({@link Note}). */
    private final class Came {
        private final Map<Long, double[]> on = new HashMap<>();
        private final Hits h;
        /** The charge that did most to all of them together. */
        private Blow most;
        Came(Collection<Long> at, Collection<Blow> burst, Hits h) {
            this.h = h;
            Collection<Long> in = at instanceof Set<Long> || at instanceof Places ? at : new HashSet<>(at);
            double best = -1;
            for (Blow b : burst) {
                double all = 0;
                for (int k = 0; k < b.at().length; k++) if (in.contains(b.at()[k])) { double p = b.brings()[Blow.OF * k + 1]; all += p; add(b.at()[k], b.brings()[Blow.OF * k], p); }
                if (all > best) { best = all; most = b; }
            }
            if (!h.on.isEmpty()) for (long a : in) for (Hits.Hit p : h.on.getOrDefault(a, List.of())) add(a, p.peak(), p.push());
        }
        private void add(long at, double peak, double push) { double[] v = on.computeIfAbsent(at, a -> new double[2]); v[0] = Math.max(v[0], peak); v[1] += push; }
        Note.Why taken(long at) { return h.bored.containsKey(at) ? Note.Why.CRUSHED : h.taken.containsKey(at) ? Note.Why.BURNT : Note.Why.WENT_OFF; }
        void note(long at, long deed, long tick, Note.Why why) {
            double[] v = on.getOrDefault(at, new double[2]);
            Facts.Store own = why == Note.Why.WENT_OFF ? by.facts.store(s.at(at)) : null;
            if (own != null) { s.note(new Note(at, tick, deed, why, v[0], v[1], Run.bears(by.stands(s, at)), at, own.substance(), own.kg())); return; }
            s.note(new Note(at, tick, deed, why, v[0], v[1], Run.bears(by.stands(s, at)), most == null ? 0 : most.from(), most == null ? "" : most.substance(), most == null ? 0 : most.kg()));
        }
        void met(long at, long deed) { double[] v = on.get(at); if (v != null && v[0] > 0 && v[0] >= Run.bears(by.stands(s, at))) note(at, deed, s.tick, Note.Why.STRUCK); }
    }

    private static boolean any(Places of, Collection<Long> l) { for (long a : l) if (of.has(a)) return true; return false; }
    /** All a question about a building hangs on ({@link Step#once}). */
    private record What(Places places, BitSet lost, BitSet taken, Floats lay, Floats on, List<Blow> burst, List<Run.Stirs> stirs, boolean ruled, List<List<Hits.Hit>> hits) {}
    private record Floats(float[] v) {
        @Override public boolean equals(Object o) { return o instanceof Floats f && Arrays.equals(v, f.v); }
        @Override public int hashCode() { return Arrays.hashCode(v); }
    }
    private static BitSet bits(boolean[] b) { BitSet s = new BitSet(); for (int i = 0; i < b.length; i++) s.set(i, b[i]); return s; }

    /** All that goes of it in this tick; and when it has to be looked at again. {@code closed}: nothing has been built on to it since it was found. */
    private void leave(Awake a, Hits h, boolean closed) {
        Places own = a.places();
        for (int i = 0; i < a.at().length; i++) if (a.goes()[i] == s.tick && by.part(s, a.at()[i]) == a.code()[i]) goes(a.by()[i], a.at()[i], a.way()[3 * i], a.way()[3 * i + 1], a.way()[3 * i + 2], own, h);
        long next = a.next(s.tick);
        if (next == 0) return;
        Goes g = new Goes(a.deed(), a.chunks());
        if (by.outside && closed) s.foot(g, Run.toSet(a.chunks()));
        s.send(next - s.tick, g);
    }

    /**
     * Houses asked as one for a charge between them, or that have become one: each stays as it was found, or what is left of them would count as built so; one nobody has shaken yet is found now. Null: none is awake, or something
     * was built on to one that is.
     */
    private Awake together(List<Awake> l, Places now) {
        if (l.isEmpty()) return null;
        List<Awake> all = l;
        LongPredicate known = b -> { for (Awake a : all) if (a.places().has(b)) return true; return false; };
        long[] fresh = Arrays.stream(now.at()).filter(b -> !known.test(b)).toArray();
        for (long b : fresh) for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
            long o = At.of(At.x(b) + dx, At.y(b) + dy, At.z(b) + dz);
            if (dx * dx + dy * dy + dz * dz <= 2 && known.test(o) && now.has(o)) return null;
        }
        if (fresh.length > 0) {
            int m = fresh.length;
            l = new ArrayList<>(l);
            l.add(new Awake(0, new Places(fresh), Arrays.stream(fresh).mapToInt(s::at).toArray(), new long[m], new long[m], new float[3 * m], new float[2 * m], false, 0));
        }
        if (l.size() < 2) return l.getFirst();
        // of a place that two of them know the one counts in whose word it stands yet
        SortedMap<Long, int[]> by = new TreeMap<>(Hangs.ORDER);
        for (int a = 0; a < l.size(); a++) for (int k = 0; k < l.get(a).at().length; k++) {
            int[] o = by.get(l.get(a).at()[k]);
            if (o == null || went(l.get(o[0]).goes()[o[1]]) && !went(l.get(a).goes()[k])) by.put(l.get(a).at()[k], new int[]{a, k});
        }
        int n = by.size(), i = 0;
        long[] at = new long[n], goes = new long[n], whose = new long[n];
        int[] code = new int[n];
        float[] way = new float[3 * n], on = new float[2 * n];
        for (var e : by.entrySet()) {
            Awake a = l.get(e.getValue()[0]);
            int k = e.getValue()[1];
            at[i] = e.getKey(); code[i] = a.code()[k]; goes[i] = a.goes()[k]; whose[i] = a.by()[k];
            System.arraycopy(a.on(), 2 * k, on, 2 * i, 2);
            System.arraycopy(a.way(), 3 * k, way, 3 * i++, 3);
        }
        return new Awake(l.getFirst().deed(), new Places(at), code, goes, whose, way, on, l.stream().anyMatch(Awake::shaken), l.stream().mapToLong(Awake::until).max().orElse(0));
    }
    private boolean went(long goes) { return goes != 0 && goes < s.tick; }

    /** Whether it is the building that was found, with nothing added: of what goes in this tick or later all still stands. */
    private boolean covers(Awake a, Places now) {
        for (long b : now.at()) { int i = a.places().of(b); if (i < 0 || !a.stands(i, s.tick) || s.at(b) != a.code()[i]) return false; }
        return true;
    }

    private Answers.Said ask(long[] at, int[] code, float[] lay, float[] on, boolean[] lost, boolean[] taken, int[] of, Places index, List<Blow> burst, List<Struck.Came> stirs, Hits h) {
        int m = of.length, ox = Arrays.stream(at).mapToInt(At::x).min().orElse(0), oy = Arrays.stream(at).mapToInt(At::y).min().orElse(0), oz = Arrays.stream(at).mapToInt(At::z).min().orElse(0);
        int[] x = new int[m], y = new int[m], z = new int[m];
        boolean[] before = new boolean[m];
        boolean[] own = new boolean[at.length];
        List<Struck.Came> came = new ArrayList<>(stirs);
        Stuff[] is = new Stuff[m];
        boolean other = false;
        for (int k = 0; k < m; k++) {
            long a = at[of[k]];
            own[of[k]] = true;
            Stuff plain = by.stuff(code[of[k]]);
            other |= (is[k] = by.ruled(s, a, code[of[k]], plain)) != plain || on[2 * of[k]] != lay[2 * of[k]];
            // who is asked whether it still bears is asked of all it has lost, whatever weighs on it
            other |= h.ruled.containsKey(a);
            is[k] = Loads.under(is[k], on, of[k]);
            x[k] = At.x(a) - ox; y[k] = At.y(a) - oy; z[k] = At.z(a) - oz;
            before[k] = lost[of[k]];
            if (taken[of[k]]) came.add(new Struck.Taken(0, k));
            // what hits one face in one tick is one push: the greatest peak, all the N·s
            double[][] f = new double[6][2];
            for (Hits.Hit p : h.on.getOrDefault(a, List.of())) { f[p.face()][0] = Math.max(f[p.face()][0], p.peak()); f[p.face()][1] += Math.rint(p.push() * 1000); }
            for (int q = 0; q < 6; q++) if (f[q][1] > 0) came.add(new Struck.Hit(0, k, q, f[q][0], f[q][1] / 1000));
        }
        if (other) came.add(new Struck.Becomes(List.of(is)));
        for (Blow b : burst) {
            record Face(long at, int face) {}
            Map<Face, Integer> faces = new HashMap<>();
            for (int k = 0; k < b.at().length; k++) faces.put(new Face(b.at()[k], b.face()[k]), k);
            Front.Field field = new Front.Field() {
                @Override public void breaks(Front.Each each) { throw new UnsupportedOperationException("asked when the front ran"); }
                @Override public Front.Brings brings(int p, int q, int r, int face) {
                    Integer k = faces.get(new Face(At.of(p + ox, q + oy, r + oz), face));
                    float[] v = b.brings();
                    return k == null ? null : new Front.Brings(v[Blow.OF * k], v[Blow.OF * k + 1], v[Blow.OF * k + 2], v[Blow.OF * k + 3], v[Blow.OF * k + 4]);
                }
            };
            Facts.Substance u = by.facts.substance(b.substance());
            double burns = u.get("burns");
            came.add(new Struck.Burst((b.since() - s.tick) / 20., At.x(b.from()) - ox, At.y(b.from()) - oy, At.z(b.from()) - oz, b.gas() ? b.kg() * u.get("bursts") : 0, b.gas() && burns > 0 ? b.kg() * burns : 0, b.kg(), u.curve(b.kg()), field));
        }
        Sees e = s.eye(), t = burst.isEmpty() ? e : s.then(Math.max(s.tick - REMEMBERS, burst.stream().mapToLong(Blow::since).max().orElseThrow()));
        // what of it a guard keeps holds like the ground, and nothing moves it
        Map<Long, Float> weak = weak(at);
        Cells stands = (a, b, c) -> { long p = At.of(a + ox, b + oy, c + oz); int i = index.of(p); return i < 0 ? around(e, t, p) : own[i] ? Loads.under(by.stuff(code[i]), lay, i) : lost[i] ? Stuff.AIR : Run.FIRM; };
        Cells found = weak.isEmpty() ? stands : new Cells() {
            @Override public Stuff at(int a, int b, int c) { return stands.at(a, b, c); }
            @Override public double strain(int a, int b, int c) { return weak.getOrDefault(At.of(a + ox, b + oy, c + oz), 0f); }
        };
        return by.answers.ask(by.solvers.struck(), new Building(found, x, y, z), before, came);
    }

    /** How far what of these has bent before. Of several steps' words in one tick each holds for a chunk of its own. */
    private Map<Long, Float> weak(long[] at) {
        Map<Long, Float> m = new HashMap<>();
        for (long c : Mails.chunks(at)) for (Laws.Kept k : s.kept(c)) if (k instanceof Bowed w && w.until() >= s.tick) for (int i = 0; i < w.at().length; i++) m.put(w.at()[i], w.share()[i]);
        return m;
    }

    /** Ticks: no blow is on its way for longer, a front has gone 1.5 km by then. */
    private static final int REMEMBERS = 90;

    /** What is no part of any building: as the front found it. What that burst has dug or swept away itself by now was there when it went off, and how much of it is gone in this very tick is chance. */
    private Stuff around(Sees now, Sees then, long p) {
        if (now.loose(p)) return Stuff.AIR;
        Stuff is = by.stands(now, p);
        if (then == now || Hangs.built(is)) return is;
        Stuff was = by.stands(then, p);
        return Hangs.built(was) ? is : was;
    }

    /** A piece that lies there by itself: what comes to it finds nothing of a building in it, so it is asked as it lies, and no gas is worked for it. */
    private void lone(List<Long> all, Hits h) {
        Set<Long> chunks = new TreeSet<>();
        for (long at : all) chunks.add(At.chunk(at));
        s.own(chunks);
        List<Lone> go = new ArrayList<>();
        for (long at : all) { Lone l = lone(at, h); if (l != null) go.add(l); }
        Map<Long, Set<Long>> places = new TreeMap<>();
        for (Lone l : go) for (long d : l.doing.keySet()) places.computeIfAbsent(d, x -> new TreeSet<>(Hangs.ORDER)).add(l.at);
        s.kept(places);
        for (Lone l : go) if (refused(h.takes(l.at) != null ? List.of(h.takes(l.at)) : l.doing.keySet(), List.of(l.at)).isEmpty()) {
            long deed = leads(most(l.doing), l.doing, l.doing.keySet(), List.of(l.at)).getOrDefault(l.at, most(l.doing));
            Came came = new Came(List.of(l.at), h.blows.getOrDefault(l.at, Set.of()), h);
            came.note(l.at, deed, s.tick, h.takes(l.at) != null || l.vx == 0 && l.vy == 0 && l.vz == 0 && by.facts.store(s.at(l.at)) != null ? came.taken(l.at) : Note.Why.PUSHED);
            goes(deed, l.at, l.vx, l.vy, l.vz, Set.of(), h);
        }
    }
    private record Lone(long at, Map<Long, Double> doing, double vx, double vy, double vz) {}

    /** Null: it stays. */
    private Lone lone(long at, Hits h) {
        Map<Long, Double> doing = new TreeMap<>();
        List<Solid.Press> press = new ArrayList<>();
        double felt = 0;
        Set<Blow> blows = h.blows.getOrDefault(at, Set.of());
        for (Laws.Mail m : s.mail) if (m instanceof Blow b && blows.contains(b)) for (int k = 0; k < b.at().length; k++) if (b.at()[k] == at) {
            double p = b.brings()[Blow.OF * k + 1];
            doing.merge(b.deed(), p, Double::sum);
            felt += p;
            pushed(b, k, p);
            press.add(new Solid.Press(0, b.face()[k], b.brings()[Blow.OF * k], p));
        }
        for (Hits.Hit p : h.on.getOrDefault(at, List.of())) { doing.merge(p.deed(), p.push(), Double::sum); felt += p.push(); press.add(new Solid.Press(0, p.face(), p.peak(), p.push())); }
        Long lit = h.takes(at);
        if (lit != null) doing.merge(lit, 0., Double::sum);
        Facts.Store e = by.facts.store(s.at(at));
        boolean taken = lit != null || e != null && felt >= e.feels();
        Solid.Answer a = by.solvers.solid().ask(new Building((x, y, z) -> by.stands(s, At.of(At.x(at) + x, At.y(at) + y, At.z(at) + z)), new int[1], new int[1], new int[1]), new boolean[1], new boolean[1], press);
        // what is torn off goes by the push alone: how it holds otherwise, on a wall or under a roof, the game knows
        if (!taken && (by.loose(s.at(at)) ? a.goes()[0] != Solid.Goes.BREAKS : a.goes()[0] == Solid.Goes.STANDS)) return null;
        double v = Math.sqrt(a.vx()[0] * a.vx()[0] + a.vy()[0] * a.vy()[0] + a.vz()[0] * a.vz()[0]) / 20, most = blows.isEmpty() ? quickest(List.of(at), h) : Run.FASTEST, less = (v > most ? most / v : 1) / 20;
        return new Lone(at, doing, a.vx()[0] * less, a.vy()[0] * less, a.vz()[0] * less);
    }

    /** Whose doing it is: who pushed most; of two alike the earlier. */
    private static long most(Map<Long, Double> doing) { return doing.entrySet().stream().max(Map.Entry.<Long, Double>comparingByValue().thenComparing(Map.Entry.comparingByKey(Comparator.reverseOrder()))).orElseThrow().getKey(); }

    /** The speed of the quickest piece that struck there: the waiting counts on it. */
    private static double quickest(List<Long> at, Hits h) { double v = 0; for (long a : at) for (Hits.Hit p : h.on.getOrDefault(a, List.of())) v = Math.max(v, p.speed()); return Math.min(v, Run.FASTEST); }

    /** What lay on this block has to look for its hold again. */
    static void over(Step s, long deed, long at) { long up = At.of(At.x(at), At.y(at) + 1, At.z(at)); for (int k = 1; s.apart().contains(up); k++) { s.send(k, new Rest(deed, up, false)); up = At.of(At.x(at), At.y(up) + 1, At.z(at)); } if (s.loose(up)) s.send(1, new Rest(deed, up, false)); }

    private void goes(long deed, long at, double vx, double vy, double vz, Collection<Long> own, Hits h) {
        int c = s.at(at);
        Facts.Store store = by.facts.store(c);
        long mg = by.mg(c) - fires.out(at);
        gone.add(at);
        over(s, deed, at);
        if (store != null || h.taken.containsKey(at)) {
            s.clear(deed, at, mg);
            s.move(deed, Holder.BLOCKS, Holder.SKY, Holder.KG, mg);
            // the last of it burns too
            if (store == null) s.move(deed, Holder.FUEL, Holder.SKY, Holder.J, Math.round(by.joules(c, mg) * 100));
            else s.send(1, new Burst(deed, at, store.substance(), store.kg(), false));
            return;
        }
        Write.Piece p = s.take(deed, at, mg);
        s.move(deed, Holder.BLOCKS, Holder.PIECES, Holder.KG, mg);
        if (h.bored.containsKey(at) || by.loose(c) && mg < LIGHT) { s.sent(p, h.bored.containsKey(at), vx, vy, vz); s.bits(deed, at, p, c, mg); s.move(deed, Holder.PIECES, Holder.GROUND, Holder.KG, mg); return; }
        if (by.outside) {
            Loose l = new Loose(deed, p, c, mg, vx, vy, vz);
            for (int k = Holder.J; k < Holder.KINDS; k++) s.move(deed, k == Holder.J ? Holder.SKY : Holder.GROUND, Holder.PIECES, k, by.has(l, k));
            s.let(l);
            return;
        }
        Fly f = new Fly(deed, p, c, mg, .5, .5, .5, vx, vy, vz, vx != 0 || vy != 0 || vz != 0 || !over(at, own));
        Pieces.gets(s, f, 0, 0, 0, Holder.SKY, Holder.GROUND);
        s.send(1, f);
    }

    /** Whether its own building is under it: what it breaks there the solid has said already. */
    private boolean over(long at, Collection<Long> own) { for (int y = At.y(at) - 1; y >= by.bottom; y--) if (s.at(At.x(at), y, At.z(at)) != 0) return own.contains(At.of(At.x(at), y, At.z(at))); return false; }

    /** What the front pushed on faces has gone into the ground, and from there into the pieces that flew. */
    private void pushed(Blow b, int k, double push) { int f = b.face()[k]; s.move(b.deed(), Holder.SKY, Holder.GROUND, f < 2 ? Holder.NX : f < 4 ? Holder.NY : Holder.NZ, (f & 1) == 0 ? -Math.round(push * 1000) : Math.round(push * 1000)); }
}
