package ua.zentix.destruction.law;

import ua.zentix.laws.front.OneFront;
import ua.zentix.base.api.Shock;

import java.util.*;
import java.util.concurrent.*;

/**
 * Front, air and solid together, as the foundation has them: the front (#1668) brings every face its first blow, the air (#1672) has all the heat and presses from then on, the front being an advance that its suction takes back; each
 * wall is asked by {@link Break} with the push it has had so far, goes when it has had too much, lets the air through and takes its motion from it; and what is then left is asked by {@link Stand}. Air is worked only where a roof or
 * walls shut the charge in.
 */
public final class Blown {
    private static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    static final double HEAT = 4.6e6, AFTER = 10.4e6, CALM = 300, LOW = -.9 * 101325;
    final Cells t, world;
    final int[] c;
    final double kg;
    final Stand s;
    final boolean[] broken;
    /** When each block that the push took went, s after the burst; and the last of them. What falls falls then. */
    final double[] when;
    double lastWent;
    /** Height of the land under the charge. */
    int floor;
    final Stand.Push px, pz;
    /** What the front brings to each face: peak, how long, when. */
    final double[] peak, lasts, comes;
    /** Sums beside it: J given, J paid for what flies, J the air has over what it had. */
    double given, paid, after, end;
    int byFront;
    long steps, rounds, rounds2;
    // how far it has come: it may be left at any step and gone on with
    /** How much of the first blow comes to a face: so much of the open's gas came with it, and is taken off. Where none comes, in a vault beside the burst, there is nothing to take off. */
    private final double[] part, fades, tardy, struck, hits;
    final double[] had, most, owed, asked, bore, under, pace, gap;
    /** The sides it was pressed out by: what sucks there afterwards holds it back. */
    private final int[] flew;
    private final int[] node, open, went, list;
    private final boolean[] gives;
    private final double fine;
    double last;
    private double burns, now;
    private int looks, step;
    private Air air;
    private Bare bare;
    private boolean over;

    /** What a land among others has from without ({@link Together}): the air they share, what the charge's gas does in the open at a place, what stands over a column, and who wants to know what presses. */
    interface With {
        Air air(Gas.Land shut, int[] box);
        Bare bare(double kg, int high, double fine);
        int top(int x, int z);
        int high();
        void presses(int o, double push);
    }
    private final With with;
    /** As {@link #over}, but for the others: who is calm waits for them, for the air is one. */
    boolean calm;
    Blown(Cells world, Stand s, int[] charge, double kg, double fine) { this(world, s, charge, kg, fine, true); }
    Blown(Cells world, Stand s, int[] charge, double kg, double fine, boolean through) { this(world, s, charge, kg, fine, through, null, false); }
    /** All but the time: the front, the box of air, the faces. */
    Blown(Cells world, Stand s, int[] charge, double kg, double fine, boolean through, With with) { this(world, s, charge, kg, fine, through, with, false); }
    /** dry: without the gas, for the trial of what it adds (Sure). */
    Blown(Cells world, Stand s, int[] charge, double kg, double fine, boolean through, With with, boolean dry) {
        this.with = with;
        this.fine = fine; this.s = s; this.world = world; c = charge; this.kg = kg;
        int n = s.n;
        broken = new boolean[n];
        when = new double[n];
        px = new Stand.Push(n, true, true);
        pz = new Stand.Push(n, false, true);
        int[] lo = {Integer.MAX_VALUE, Integer.MAX_VALUE}, hi = {Integer.MIN_VALUE, 0, Integer.MIN_VALUE};
        // land that was listed makes neither the building nor the worked air larger
        for (int i = 0; i < n; i++) if (!s.ground[i]) {
            lo[0] = Math.min(lo[0], s.x[i]); lo[1] = Math.min(lo[1], s.z[i]);
            hi[0] = Math.max(hi[0], s.x[i]); hi[1] = Math.max(hi[1], s.y[i]); hi[2] = Math.max(hi[2], s.z[i]);
        }
        Near t = new Near(world, lo[0] - NEXT, -2, lo[1] - NEXT, hi[0] + NEXT, hi[1] + NEXT, hi[2] + NEXT);
        int wide = hi[0] - lo[0] + 1, deep = hi[2] - lo[1] + 1;
        int[] tops = new int[wide * deep];
        Arrays.fill(tops, -1);
        for (int i = 0; i < n; i++) if (!s.ground[i]) { int k = (s.x[i] - lo[0]) * deep + s.z[i] - lo[1]; tops[k] = Math.max(tops[k], s.y[i]); }
        // the ground of bare ground is the land under the charge, listed or not
        int low = 0;
        while (low < c[1] && t.at(c[0], low, c[2]).natural()) low++;
        int lift = floor = low;
        OneFront.Wave wave = OneFront.Wave.tnt(kg);
        // a charge set into a block has that block first: its gas is shut in there with it and presses until it goes; from then on the charge stands in the room the block has left
        int in = s.at(c[0], c[1], c[2]);
        if (in >= 0 && !s.ground[in] && s.stuff[in].solid() && java.util.stream.IntStream.range(0, 6).anyMatch(k -> Break.breaks(Break.press(t, c[0], c[1], c[2], kg * HEAT * Air.G1, kg * HEAT * Air.G1 * BURNS, k)))) { broken[in] = true; t.empty(c[0], c[1], c[2]); }
        this.t = t;
        OneFront.Land land = new OneFront.Land() {
            public Stuff at(int x, int y, int z) { return t.at(x + c[0], y + c[1], z + c[2]); }
            public int top(int x, int z) { int other = with == null ? -1 : with.top(x + c[0], z + c[2]); x += c[0] - lo[0]; z += c[2] - lo[1]; return -c[1] + Math.max(other, x >= 0 && z >= 0 && x < wide && z < deep ? Math.max(tops[x * deep + z], lift - 1) : lift - 1); }
            public int low() { return lift - 4 - c[1]; }
            public int high() { return (with == null ? hi[1] : Math.max(hi[1], with.high())) + 1 - c[1]; }
        };
        OneFront front = new OneFront(land, 0, 0, 0, wave, WHOLE ? 60 : Math.max(Math.max(Math.max(c[0] - lo[0], hi[0] - c[0]), Math.max(c[2] - lo[1], hi[2] - c[2])), Math.max(c[1] + 1, hi[1] + 1 - c[1])) + 2);
// what the front takes on its way says only how much of it goes on; whether a wall is lost is asked once, here, by all the push it has had
        front.field((x, y, z, r) -> { if (s.at(x + c[0], y + c[1], z + c[2]) >= 0) byFront++; });
        peak = new double[6 * n]; lasts = new double[6 * n]; comes = new double[6 * n];
        part = new double[6 * n]; fades = new double[6 * n]; tardy = new double[6 * n]; struck = new double[6 * n]; hits = new double[6 * n];
        had = new double[6 * n]; most = new double[6 * n]; owed = new double[6 * n]; asked = new double[6 * n]; bore = new double[6 * n]; under = new double[6 * n]; pace = new double[n]; gap = new double[n];
        node = new int[6 * n]; open = new int[6 * n]; list = new int[6 * n]; went = new int[n]; flew = new int[n];
        gives = new boolean[n];
        for (int i = 0; i < n; i++) for (int k = 0; k < 6; k++) {
            int x = s.x[i] + D[k][0], y = s.y[i] + D[k][1], z = s.z[i] + D[k][2];
            if (broken[i] || s.ground[i] || t.at(x, y, z).solid() || y < 0) continue;
            double dx = x - c[0], dy = y - c[1], dz = z - c[2], r = Math.max(.5, Math.sqrt(dx * dx + dy * dy + dz * dz)), p = wave.peak(r) * front.share(x - c[0], y - c[1], z - c[2], false), im = wave.impulse(r) * front.share(x - c[0], y - c[1], z - c[2], true);
            part[6 * i + k] = whole(Math.min(1, im / wave.impulse(r)), 1e3);
            if (p < 100) continue;
            double cos = Math.max(0, -(dx * D[k][0] + dy * D[k][1] + dz * D[k][2]) / r);
            int o = 6 * i + k;
            peak[o] = Math.rint(Break.onFace(p, cos));
            lasts[o] = Math.E * whole(im / p, 1e6);
            comes[o] = whole(arrives(wave, r), 1e6);
            last = Math.max(last, comes[o] + lasts[o]);
        }
        // the front's curve has in it what the gas does in the open; the air gives only what the walls add to that: the same charge is worked twice on one grid, among the walls and on bare ground, and the second is taken off. So no rule
        // says what is "inside", and where nothing shuts the gas in the difference is nothing by itself. Past NEAR it is not worked, for so far off nothing of a house breaks, gas or no gas (Far)
        double far = Math.sqrt(sq(c[0], lo[0], hi[0]) + sq(c[2], lo[1], hi[2]) + sq(c[1], 0, hi[1])), cube = Math.cbrt(kg);
        double[] room = dry || with != null ? null : room(lift);
        boolean roof = !dry && far <= NEAR * cube && (room == null || room[1] > .5 || !holds(Math.min(1e4, SURE / room[0])));
        int edge = 3 + (int) Math.ceil(EDGE * cube);
        int[] box = {Math.min(lo[0], c[0] - 1) - edge, -1, Math.min(lo[1], c[2] - 1) - edge, Math.max(hi[0], c[0] + 1) + edge + 1, Math.max(hi[1], c[1] + 1) + edge + 1, Math.max(hi[2], c[2] + 1) + edge + 1};
        this.box = box;
        if (fine == 0) { over = true; return; }
        air = !roof ? null : with != null ? with.air(this::solid, box) : new Air(this::solid, box[0], box[1], box[2], box[3], box[4], box[5]);
        bare = !roof ? null : with != null ? with.bare(kg, c[1] - lift, fine) : Bare.of(kg, c[1] - lift, fine);
        if (air != null) {
            air.fine = fine;
            if (RIM) air.from(c[0] + .5, c[1] + .5, c[2] + .5);
            air.give(air.at(c[0], c[1], c[2]), kg * HEAT, kg);
            given = kg * HEAT;
            burns = BURNS;
        }
        if (air != null) for (int i = 0; i < n; i++) for (int k = 0; k < 6; k++) {
            int o = 6 * i + k, x = s.x[i] + D[k][0] - c[0], y = s.y[i] + D[k][1] - c[1], z = s.z[i] + D[k][2] - c[2];
            open[o] = bare.at(x, y + c[1] - lift, z);
            if (open[o] >= 0 || y + c[1] - lift < 0) continue;
            // past what was worked it goes on as a ball does: later by the way at the speed of sound, weaker by the distance
            double of = bare.within(x, y, z), r = Math.sqrt(x * x + y * y + z * z);
            open[o] = bare.at((int) Math.rint(Math.abs(x) * of), (int) Math.rint(y * of) + c[1] - lift, (int) Math.rint(Math.abs(z) * of));
            fades[o] = of; tardy[o] = r * (1 - of) / Air.SOUND;
        }
        faces(node, air);
        looks = list(node, list);
        if (through) on(Double.MAX_VALUE);
    }

    /** Whether every wall holds so many times what the front brings to it, peak and push: then what gas and echoes add cannot take one either, and the air need not be worked. */
    boolean holds(double times) {
        if (times <= 0) return false;
        for (int o = 0; o < peak.length; o++) if (peak[o] > 0 && Break.breaks(Break.press(t, s.x[o / 6], s.y[o / 6], s.z[o / 6], times * peak[o], times * peak[o] * lasts[o] / Math.E, o % 6 ^ 1))) return false;
        return true;
    }
    /**
     * How much of the room its gas would have on bare ground the charge sees round it, 0 to 1: what shuts it in presses it up by as much; and how much of it this building takes. What takes more than half of it has the gas in it: that blows out by its
     * openings, and whoever wants to see it has to have it worked, though every wall stands. Lines to all the places on a cube's sides, so it is the same turned.
     */
    double[] room(int floor) {
        int far = (int) Math.ceil(ROOM * Math.cbrt(kg));
        double has = 0, open = 0, own = 0;
        for (int a = -4; a <= 4; a++) for (int b = -4; b <= 4; b++) for (int d = -4; d <= 4; d++) {
            if (Math.max(Math.abs(a), Math.max(Math.abs(b), Math.abs(d))) < 4) continue;
            double l = Math.sqrt(a * a + b * b + d * d);
            int free = 0, bare = 0, by = -1;
            for (boolean on = true; bare < far; ) {
                int x = (int) Math.rint((bare + 1) * a / l), y = c[1] + (int) Math.rint((bare + 1) * b / l), z = (int) Math.rint((bare + 1) * d / l);
                if (y < floor) break;
                bare++;
                if (on && solid(c[0] + x, y, c[2] + z)) { on = false; by = s.at(c[0] + x, y, c[2] + z); }
                if (on) free = bare;
            }
            // a line stands for the less of the sky the nearer it is to a corner of the cube
            double of = 1 / (l * l * l);
            has += of * free * free * free;
            open += of * bare * bare * bare;
            if (by >= 0 && !s.ground[by]) own += of * (bare * bare * bare - free * free * free);
        }
        return new double[]{has / open, own / open};
    }
    /** m / kg^(1/3): twice as far as the gas of a charge goes on bare ground until it presses no more than the air does (15 MJ/kg at 1 atm: 59 m³ a kg, a half ball of 3). */
    private static final double ROOM = 6;

    /** The worked air, and if the charge is too far off for it the land it would have been. */
    private final int[] box;
    /** All an answer hangs on beside the listed blocks: what the front brings to each face, and what stands unlisted in the worked air. Where two are the same the answers are. */
    String hangs() {
        StringBuilder b = new StringBuilder().append(Arrays.toString(peak)).append(Arrays.toString(lasts)).append(Arrays.toString(comes)).append(Arrays.toString(part));
        for (int y = 0; y < box[4]; y++) for (int x = box[0]; x < box[3]; x++) for (int z = box[2]; z < box[5]; z++) if (s.at(x, y, z) < 0 && t.at(x, y, z).solid()) b.append(x).append(',').append(y).append(',').append(z).append(' ');
        return b.toString();
    }

    /** Goes on to that moment of play. @return whether nothing presses any more: then it is over, and {@link #answer} may be asked */
    boolean on(double until) {
        while (!over && now < until) {
            double h = step(now, fine), top = 0;
            int gone = 0;
            float[] free = bare == null ? null : bare.at(step);
            double[] side = new double[6];
            for (int q = 0; q < looks; ) {
                int i = list[q] / 6, sides = 0;
                double flies = 0, hard = 0;
                boolean gave = gives[i];
                int from = q;
                Arrays.fill(side, 0);
                for (int o; q < looks && (o = list[q]) / 6 == i; q++) {
                    double u = peak[o] == 0 ? -1 : (now + h / 2 - comes[o]) / lasts[o], g = air == null ? 0 : Math.rint(air.over(node[o]) - (open[o] < 0 ? 0 : part[o] * (fades[o] == 0 ? free[open[o]] : fades[o] * bare.then(now - tardy[o], open[o])))), p = g;
                    if (u >= 0 && u < 1) { p = Math.max(g, peak[o] * (1 - u) * Math.exp(-u)); owed[o] += (p - g) * h; }
                    else if (u >= 1 && u < 12) p = Math.max(LOW, g - owed[o] * Math.E * (u - 1) * Math.exp(-u) / lasts[o]);
                    top = Math.max(top, Math.abs(p));
                    side[o - 6 * i] = p;
                    if (with != null) with.presses(o, p * h);
                }
                for (int w = from; w < q; w++) {
                    int o = list[w], k = o - 6 * i;
                    // equal pushes on both sides hold each other, and what sucks behind a wall helps what presses before it
                    double p = side[k] - side[k ^ 1];
                    if (!gave && struck[o] > 0) { had[o] += struck[o]; most[o] = Math.max(most[o], hits[o]); asked[o] = 0; p = Math.max(p, 1e-9); }
                    struck[o] = hits[o] = 0;
                    if (gave) { if ((flew[i] >> k & 1) != 0) hard = sides == 0 ? p : Math.max(hard, p); if ((flew[i] >> k & 1) != 0) sides |= 1 << k; continue; }
                    // what sucks it takes back what has pressed it, never below rest: else a wall goes by how long a room rings
                    if (p <= 0) { had[o] = Math.max(0, had[o] + p * h); continue; }
                    had[o] += p * h;
                    most[o] = Math.max(most[o], p);
                    // far from its limit it is asked again when it has had a tenth more; near it at every step, for the moment it goes lets the air out
                    if (most[o] < 300 || had[o] < asked[o] || had[o] <= bore[o] && most[o] == under[o]) continue;
                    // what it has borne it bears again: a room that rings brings the same push many times
                    bore[o] = had[o]; under[o] = most[o];
                    long a = Break.press(t, s.x[i], s.y[i], s.z[i], most[o], had[o], k ^ 1);
                    if (Break.breaks(a)) { flies = Math.max(flies, Break.speed(a)); sides |= 1 << k; continue; }
                    asked[o] = Break.strain(a) < .4 ? 1.1 * had[o] : 0;
                }
                // what has given is pressed on and flies; the gap round it is as large as its face when it has gone a quarter of a metre, and only then the gas is out and the block away: who gives first does not spare its neighbours at once
                if (gave) {
                    pace[i] = Math.max(0, pace[i] + hard / s.stuff[i].mass() * h);
                    gap[i] += pace[i] * h;
                    if (gap[i] >= .25) { when[i] = lastWent = now + h; goes(i, air, pace[i], sides, node, i); flies(i, pace[i], sides, now + h); went[gone++] = i; }
                } else if (sides != 0) { gives[i] = true; pace[i] = flies; flew[i] = sides; }
            }
            pays();
            for (int j = 0; j < gone; j++) opens(went[j], node, air);
            strikes(now + h);
            if (gone > 0) looks = list(node, list);
            if (air != null) {
                if (now < burns) given += air.burn(kg * AFTER * Math.min(h, burns - now) / burns);
                air.carries = now < burns; air.tau = SWING * step(now, 1); air.on(h);
            }
            now += h;
            step++;
            calm = now > last && now > burns && top < CALM && flights.isEmpty();
            over = now >= 4 || calm && with == null;
        }
        if (over && end == 0) ends();
        return over;
    }
    /** A piece in flight: from where, which way, how quick, N s, Pa, since when. */
    private record Flight(int x, int y, int z, int way, double speed, double blow, double peak, double since) {}
    private final List<Flight> flights = new ArrayList<>();
    private void flies(int i, double speed, int sides, double when) {
        double m = s.stuff[i].mass() * speed / Math.max(1, Integer.bitCount(sides)), thick = Math.max(.001, s.stuff[i].thickness());
        for (int k = 0; k < 6; k++) if ((sides >> k & 1) != 0) flights.add(new Flight(s.x[i], s.y[i], s.z[i], k ^ 1, speed, m, m * speed / thick, when));
    }
    /** What has been thrown out gives its motion to the first thing in its way, as long as that stands within the metre it falls by then. What breaks by it flies on in its turn. */
    private void strikes(double now) {
        for (Iterator<Flight> l = flights.iterator(); l.hasNext(); ) {
            Flight f = l.next();
            double gone = f.speed * (now - f.since), most = f.speed * FALLS;
            int far = (int) Math.min(gone, most) + 1;
            boolean ends = gone > most;
            for (int d = 1; d <= far; d++) {
                int x = f.x + d * D[f.way][0], y = f.y + d * D[f.way][1], z = f.z + d * D[f.way][2];
                if (!solid(x, y, z)) continue;
                int q = s.at(x, y, z);
                if (q >= 0 && !s.ground[q]) { int o = 6 * q + (f.way ^ 1); struck[o] += Math.rint(f.blow); hits[o] = Math.max(hits[o], Math.rint(f.peak)); }
                ends = true;
                break;
            }
            if (ends) l.remove();
        }
    }
    /** s in which a thing falls a metre. */
    private static final double FALLS = Math.sqrt(2 / 9.81);
    /** All are calm: it is over. */
    void close() { over = true; if (end == 0) ends(); }
    /** The moment of play it has come to, s. */
    double now() { return now; }

    private void ends() {
        int n = s.n;
        end = now;
        if (air != null) { steps = air.steps; rounds = air.again; rounds2 = 0; }
        for (int i = 0; i < n; i++) if (gives[i] && !broken[i]) { broken[i] = true; when[i] = lastWent = end; }
        if (air != null) { after = air.energy(); }
        for (int i = 0; i < n; i++) for (int k = 0; k < 6; k++) if (had[6 * i + k] > 0 && k / 2 != 1) {
            double m = most[6 * i + k], im = had[6 * i + k];
            if (broken[i]) { double b = Bore.bore(t, s.x[i], s.y[i], s.z[i], m, im, k ^ 1); m *= b; im *= b; }
            Stand.Push to = k < 2 ? px : pz;
            to.force[i] += (k & 1) == 0 ? -Math.round(m) : Math.round(m);
            to.blow[i] += (k & 1) == 0 ? -Math.round(im) : Math.round(im);
        }
    }

    /** A share of the time gone by since the charge went off: what presses changes the slower the later it is. */
    static double step(double now, double fine) { return fine * Math.clamp(now * SHARE, FIRST, LAST); }
    static final boolean WHOLE = Boolean.getBoolean("whole");
    static double SWING = Double.parseDouble(System.getProperty("swing", ".05"));
    static double SHARE = Double.parseDouble(System.getProperty("share", ".01")), FIRST = Double.parseDouble(System.getProperty("first", "1e-4")), LAST = Double.parseDouble(System.getProperty("last", "2e-3"));

    /** The gas of a charge on bare ground, on the grid and in the steps of the building's: worked once for a weight and a height and kept, an eighth of it, for the rest is the same turned. */
    static class Bare {
        /** The last few asked for: some 10 MB each. */
        private static final Map<String, FutureTask<Bare>> KEPT = new LinkedHashMap<>(16, .75f, true) { protected boolean removeEldestEntry(Map.Entry<String, FutureTask<Bare>> e) { return size() > 8; } };
        static void forget() { synchronized (KEPT) { KEPT.clear(); } }
        final int wide, high;
        /** What is worked of it so far, by step; read without the lock. */
        private record Steps(float[][] at, double[] whens, int n) {}
        private volatile Steps worked = new Steps(new float[256][], new double[256], 0);
        private final float[] rest;
        /** For who answers otherwise. */
        Bare() { wide = high = 0; rest = null; }
        static Bare of(double kg, int y, double fine) {
            String k = kg + " " + y + " " + fine + " " + REACH;
            FutureTask<Bare> mine = new FutureTask<>(() -> new Bare(kg, y, fine, false)), b;
            synchronized (KEPT) { b = KEPT.get(k); if (b == null) KEPT.put(k, mine); }
            // who asks first works it, the others wait for it: twenty houses with one weight of charge need it once
            if (b == null) { mine.run(); b = mine; }
            try { return b.get(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
            catch (ExecutionException e) { synchronized (KEPT) { KEPT.remove(k); } throw new IllegalStateException(e.getCause()); }
        }
        Bare(double kg, int y, double fine, boolean full) {
            double cube = Math.cbrt(kg);
            wide = (int) Math.ceil(REACH * cube) + 1; high = y + wide;
            rest = new float[(wide + 1) * (wide + 2) / 2 * (high + 1)];
            OneFront.Wave w = OneFront.Wave.tnt(kg);
            till = arrives(w, wide) + Math.E * w.impulse(wide) / w.peak(wide);
            int from = full ? -wide : -3;
            r = new Air((a, b, c) -> b < 0, from, -1, from, wide + 1, high + 1, wide + 1);
            if (!full) r.mirrored();
            r.fine = fine; this.fine = fine; this.kg = kg;
            if (RIM) r.from(.5, y + .5, .5);
            r.give(r.at(0, y, 0), kg * HEAT, kg);
        }
        private double kg, till, fine, now, most = 1e9;
        private Air r;
        /** Worked as far as it is asked, by whoever asks first: who has come to a tenth of a second has no use for the last one. Whether there is such a step. */
        private synchronized boolean has(int step, double until) {
            Steps w = worked;
            while (r != null && (w.n <= step || w.n == 0 || w.whens[w.n - 1] <= until)) {
                if (!(now < till || most > CALM && now < 1)) { r = null; break; }
                most = 0;
                float[] f = new float[(wide + 1) * (wide + 2) / 2 * (high + 1)];
                for (int b = 0; b <= high; b++) for (int a = 0; a <= wide; a++) for (int c = 0; c <= a; c++) { float q = (float) r.over(r.at(a, b, c)); f[b * (wide + 1) * (wide + 2) / 2 + a * (a + 1) / 2 + c] = q; most = Math.max(most, Math.abs(q)); }
                if (w.n == w.at.length) w = new Steps(Arrays.copyOf(w.at, 2 * w.n), Arrays.copyOf(w.whens, 2 * w.n), w.n);
                w.at[w.n] = f; w.whens[w.n] = now;
                worked = w = new Steps(w.at, w.whens, w.n + 1);
                double h = step(now, fine);
                if (now < BURNS) r.burn(kg * AFTER * Math.min(h, BURNS - now) / BURNS);
                r.carries = now < BURNS; r.tau = SWING * step(now, 1); r.on(h);
                now += h;
            }
            return step < w.n;
        }
        /** The next step of it, for a thread that has nothing better to do; false: there is none. */
        boolean ahead() { return has(worked.n, -1); }
        /** All of it at once, for a clock. */
        Bare whole() { has(Integer.MAX_VALUE, 0); return this; }
        String says() { whole(); return worked.n + " steps of play, a ball of " + wide + " blocks, " + worked.n * (long) rest.length * 4 / 1000000 + " MB kept"; }
        String apart(Bare o) { has(Integer.MAX_VALUE, 0); o.has(Integer.MAX_VALUE, 0); float m = 0; for (int i = 0; i < worked.n; i++) for (int j = 0; j < worked.at[i].length; j++) m = Math.max(m, Math.abs(worked.at[i][j] - o.worked.at[i][j])); return worked.n + " and " + o.worked.n + " steps, " + m + " Pa apart"; }
        int at(int x, int y, int z) { int a = Math.max(Math.abs(x), Math.abs(z)), c = Math.min(Math.abs(x), Math.abs(z)); return y < 0 || y > high || a > wide ? -1 : y * (wide + 1) * (wide + 2) / 2 + a * (a + 1) / 2 + c; }
        /** How far along the way from the charge to there the worked ball ends, of the whole. */
        double within(int x, int y, int z) { return (wide - 1.) / Math.max(Math.max(Math.abs(x), Math.abs(z)), Math.abs(y)); }
        /** Over, at a moment, between the two steps beside it. */
        double then(double now, int node) {
            if (now < 0) return 0;
            Steps w = worked;
            if (w.n == 0 || w.whens[w.n - 1] <= now) { has(-1, now); w = worked; }
            int k = Arrays.binarySearch(w.whens, 0, w.n, now);
            if (k < 0) k = -k - 2;
            if (k >= w.n - 1) return at(k)[node] * (k == w.n - 1 ? 1 : 0);
            double t = (now - w.whens[k]) / (w.whens[k + 1] - w.whens[k]);
            return w.at[k][node] * (1 - t) + w.at[k + 1][node] * t;
        }
        /** Pressure at that step by place; none once it has rested. */
        float[] at(int step) { Steps w = worked; return step < w.n ? w.at[step] : has(step, -1) ? worked.at[step] : rest; }
    }

    /** What the blocks that go at this moment ask of the air, by its blocks: each block of air is asked once, for all of them together. So no one of them is first. */
    private final List<double[]> asks = new ArrayList<>();
    private void pays() {
        asks.sort(Comparator.<double[]>comparingDouble(p -> p[0]).thenComparingDouble(p -> p[1]));
        for (int k = 0; k < asks.size(); ) {
            int of = (int) asks.get(k)[0];
            double all = 0;
            for (; k < asks.size() && asks.get(k)[0] == of; k++) all += asks.get(k)[1];
            all = Math.min(all, air.can(of));
            air.pays(of, all);
            paid += all;
        }
        asks.clear();
    }
    private void goes(int i, Air air, double speed, int sides, int[] node, int b) {
        broken[i] = true;
        if (air == null || speed <= 0) return;
        // no more than the air there has: what it cannot pay the piece does not get, and flies the slower
        double j = .5 * s.stuff[i].mass() * speed * speed / Math.max(1, Integer.bitCount(sides));
        if (sides == 0) { air.pays(-1, j); paid += j; }
        for (int k = 0; k < 6; k++) if ((sides >> k & 1) != 0) asks.add(new double[]{node[6 * b + k], j});
    }
    private static final int NEXT = 3;
    /** The blocks beside the building read once into plain memory: they are asked some hundred thousand times. Farther off the world is asked. */
    private static final class Near implements Cells {
        private final Cells world;
        private final int x0, y0, z0, w, h, d;
        private final Stuff[] what;
        Near(Cells world, int x0, int y0, int z0, int x1, int y1, int z1) {
            this.world = world; this.x0 = x0; this.y0 = y0; this.z0 = z0; w = x1 - x0 + 1; h = y1 - y0 + 1; d = z1 - z0 + 1;
            what = new Stuff[w * h * d];
            for (int y = 0, i = 0; y < h; y++) for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) what[i++] = world.at(x + x0, y + y0, z + z0);
        }
        void empty(int x, int y, int z) { int a = x - x0, b = y - y0, e = z - z0; what[(b * w + a) * d + e] = Stuff.AIR; }
        @Override public Stuff at(int x, int y, int z) { int a = x - x0, b = y - y0, e = z - z0; return a < 0 || b < 0 || e < 0 || a >= w || b >= h || e >= d ? world.at(x, y, z) : what[(b * w + a) * d + e]; }
        @Override public double strain(int x, int y, int z) { return world.strain(x, y, z); }
        @Override public boolean loosened(int x, int y, int z) { return world.loosened(x, y, z); }
        @Override public boolean gone(int x, int y, int z) { return world.gone(x, y, z); }
    }

    /** What burns on after the burst takes as long as its gas needs to find air: a wave four and a half times across some 8 m (after Oswald 2018; est.). Measured along lines through the charge, one log before the door changed it. */
    static final double BURNS = .08;
    /** In units of a charge's own size, m / kg^(1/3): past this from all that is asked the gas is not worked. At 4 a fence post that came nearer than the house turned it on for the house too. */
    static final boolean RIM = !Boolean.getBoolean("still");
    static double EDGE = Double.parseDouble(System.getProperty("edge", "1"));
    /** How large a ball of bare ground is worked, in the same units; past it its gas goes on as a ball does ({@link Bare#within}). At 3, 4 and 5 the same ruins, at 2 no longer (Balls); its price goes with the cube. */
    static double REACH = Double.parseDouble(System.getProperty("reach", "3"));
    /** So many times what the front brings a house holds in every wall when its gas is left out. In 855 runs the gas changed the answer of none that held more than 2.3 times (Sure); a house with panes seldom holds that much, and there it is worked. */
    /** So many times what the front brings a house holds in every wall when its gas is left out, and as many times more as the charge is shut in ({@link #room}). Of a thousand houses whose answer the gas changed none held more than 3.2 times (Sure). */
    static double SURE = Double.parseDouble(System.getProperty("sure", "5"));
    static final double NEAR = Double.parseDouble(System.getProperty("near", "16"));
    private static double sq(int v, int lo, int hi) { double d = Math.max(0, Math.max(lo - v, v - hi)); return d * d; }
    private static double whole(double v, double of) { return Math.rint(v * of) / of; }
    /** To the air: what covers less than half of its face, a fence or a rail, shuts nothing in. */
    private boolean solid(int x, int y, int z) { if (y < 0) return true; int i = s.at(x, y, z); if (i < 0) return t.at(x, y, z).solid(); return !broken[i] && s.stuff[i].solid() && s.stuff[i].cover() >= .5; }
    /** Where a block was there is air now: it has no faces, and those beside it that looked at it look into the open. */
    private void opens(int i, int[] node, Air air) {
        if (air != null) air.opens(s.x[i], s.y[i], s.z[i]);
        for (int k = 0; k < 6; k++) {
            node[6 * i + k] = -2;
            int q = s.at(s.x[i] + D[k][0], s.y[i] + D[k][1], s.z[i] + D[k][2]);
            if (q >= 0 && !broken[q] && !s.ground[q]) node[6 * q + (k ^ 1)] = air == null ? -1 : air.at(s.x[i], s.y[i], s.z[i]);
        }
    }
    /** The faces that look into air, in the order of the blocks. */
    private static int list(int[] node, int[] to) { int m = 0; for (int o = 0; o < node.length; o++) if (node[o] != -2) to[m++] = o; return m; }
    private void faces(int[] node, Air air) { for (int i = 0; i < s.n; i++) for (int k = 0; k < 6; k++) { int x = s.x[i] + D[k][0], y = s.y[i] + D[k][1], z = s.z[i] + D[k][2]; node[6 * i + k] = broken[i] || s.ground[i] || solid(x, y, z) ? -2 : air == null ? -1 : air.at(x, y, z); } }
    private static double arrives(OneFront.Wave w, double r) { double s = 0; for (double x = .05; x < r; x += .1) s += .1 / Shock.front(w.peak(x)); return s; }

    /** The building in one order, by height, then x, then z, whoever listed it: blocks that go in one step pay from one cell of air after each other, and in numbers of 32 bits that order shows. */
    static Stand stand(Cells world, Collection<int[]> blocks) {
        List<int[]> l = new ArrayList<>(blocks);
        l.sort(Comparator.<int[]>comparingInt(p -> p[1]).thenComparingInt(p -> p[0]).thenComparingInt(p -> p[2]));
        // a block listed twice is one block
        for (int i = l.size() - 1; i > 0; i--) if (Arrays.equals(l.get(i), l.get(i - 1))) l.remove(i);
        int[][] at = new int[3][l.size()];
        for (int i = 0; i < l.size(); i++) for (int k = 0; k < 3; k++) at[k][i] = l.get(i)[k];
        return new Stand(world, at[0], at[1], at[2]);
    }

    /** One block that is gone: where, when (s after the burst), and whether the push took it or it lost its hold. */
    public record Gone(int x, int y, int z, double when, boolean fell) {}

    /**
     * The whole law behind one call. Any thread; nothing is kept but the answer of bare ground. {@code blocks}: all that hangs together and might be reached, air left out, ground (y below the charge's floor, here y < 0) left out;
     * {@code world} answers for any place, and is asked from this thread alone. A charge set into a solid block has that block first if it is listed; in one that is not, its gas stays shut in. The same call gives the same blocks, whoever asks and in whatever order they are listed.
     */
    public static List<Gone> burst(Cells world, List<int[]> blocks, int x, int y, int z, double kg) {
        Blown b = begin(world, blocks, x, y, z, kg);
        b.on(Double.MAX_VALUE);
        return b.answer();
    }
    /** The same to be worked a little at a time, among others: {@link #on} until it is over, then {@link #answer}. One thread at a time. */
    static Blown begin(Cells world, List<int[]> blocks, int x, int y, int z, double kg) { return new Blown(world, stand(world, blocks), new int[]{x, y, z}, kg, 1, false); }
    /**
     * When each block goes: what the push took at its own moment, and what falls when its own last hold has gone. Which blocks fall is settled once, by all that is lost; when is asked afterwards, of the building as it stood at some of the
     * moments between, so it changes the picture and never the ruin. Sixteen moments are as many as an eye tells apart (est.).
     */
    private double[] falls() {
        double[] when = this.when.clone();
        int left = 0;
        for (int i = 0; i < s.n; i++) if (!s.here[i] && !broken[i]) { when[i] = Double.NaN; left++; }
        double[] at = left == 0 ? new double[0] : java.util.stream.IntStream.range(0, s.n).filter(i -> broken[i]).mapToDouble(i -> this.when[i]).sorted().distinct().toArray();
        // the first of the moments at which it does not hold is its own, so the later ones are not asked once all have theirs
        for (int k = 0, m = Math.min(16, at.length); k < m && left > 0; k++) {
            double now = at[(int) ((long) k * (at.length - 1) / Math.max(1, m - 1))];
            Stand then = new Stand(world, s.x, s.y, s.z);
            for (int i = 0; i < s.n; i++) if (broken[i] && this.when[i] <= now) then.lose(s.x[i], s.y[i], s.z[i]);
            then.settle();
            for (int i = 0; i < s.n; i++) if (Double.isNaN(when[i]) && !then.here[i]) { when[i] = now; left--; }
        }
        for (int i = 0; i < s.n; i++) if (Double.isNaN(when[i])) when[i] = lastWent;
        return when;
    }

    List<Gone> answer() {
        if (!over) throw new IllegalStateException("asked at " + now + " s, before it was over");
        s.blow(broken, px, pz);
        air = null; bare = null;
        double[] when = falls();
        List<Gone> l = new ArrayList<>();
        for (int i = 0; i < s.n; i++) if (!s.here[i]) l.add(new Gone(s.x[i], s.y[i], s.z[i], when[i], !broken[i]));
        l.sort(Comparator.comparingDouble(Gone::when));
        return l;
    }

    /** m/s of a block the push took, by what it has had on each of its faces. */
    double[] speed(int i) {
        double[] v = new double[3];
        for (int k = 0; k < 6; k++) v[k / 2] += (k & 1) == 0 ? -had[6 * i + k] : had[6 * i + k];
        double all = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        for (int k = 0; k < 3; k++) v[k] = all == 0 ? 0 : v[k] / all * pace[i];
        return v;
    }

    /** The worked air, to be looked at and not touched; null: there is none, or the answer has been given. */
    Air air() { return air; }
}
