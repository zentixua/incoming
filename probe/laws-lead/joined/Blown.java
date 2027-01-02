package ua.zentix.destruction.law;

import front.OneFront;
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
    private final double[] had, most, owed, asked, net, got, top, next, far, bore, under, pace, gap;
    /** The sides it was pressed out by: what sucks there afterwards holds it back. */
    private final int[] flew;
    private final int[] node, open, went, list;
    /** What presses on the faces of the list; the face across the same wall, by its place in the list or the place past the last; where each wall begins in it; whether something was thrown at it. */
    private final double[] press;
    private final int[] mate, wall, reached;
    private final boolean[] hit;
    private final Break.Plate[] plates;
    private int walls;
    /** From then on the open has nothing to say at any face, and the front nothing. */
    private double loud, passed;
    /** In the order of the list: till when the open has; from when and till when the front has. */
    private final double[] till, from, to;
    /** And where in the air it looks; of the open: where in the worked ball, what share of it, how much weaker and later past the ball; and the faces within the ball and past it, by their places in the list. */
    private final int[] looksAt, place, near, past;
    private final double[] share, fade, late;
    private int nears, fars;
    /** When a face has nothing more to get from the front, and nothing more to take off for the open. */
    private final double[] ends, quiet;
    private final boolean[] gives;
    private final double fine;
    private double last, burns, now;
    private int looks, step;
    private Air air;
    private Bare bare;
    private boolean over, rests;
    private double noise;
    /** The building's lowest corner, and past its highest. */
    private final int[][] house;
    /** A house full of air swings there and back in some .2 to .4 s, and is calm for a moment twice in that: it has to have been calm for longer (est.). */
    private static final double REST = Double.parseDouble(System.getProperty("rest", ".2"));

    Blown(Cells world, Stand s, int[] charge, double kg, double fine) { this(world, s, charge, kg, fine, true); }
    /** All but the time: the front, the box of air, the faces. */
    Blown(Cells world, Stand s, int[] charge, double kg, double fine, boolean through) {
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
        int lift = low;
        OneFront.Wave wave = OneFront.Wave.tnt(kg);
        // a charge set into a block has that block first: its gas is shut in there with it and presses until it goes; from then on the charge stands in the room the block has left
        int in = s.at(c[0], c[1], c[2]);
        if (in >= 0 && !s.ground[in] && s.stuff[in].solid() && java.util.stream.IntStream.range(0, 6).anyMatch(k -> Break.breaks(Break.press(t, c[0], c[1], c[2], kg * HEAT * Air.G1, kg * HEAT * Air.G1 * BURNS, k)))) { broken[in] = true; t.empty(c[0], c[1], c[2]); }
        this.t = t;
        OneFront.Land land = new OneFront.Land() {
            public Stuff at(int x, int y, int z) { return t.at(x + c[0], y + c[1], z + c[2]); }
            public int top(int x, int z) { x += c[0] - lo[0]; z += c[2] - lo[1]; return -c[1] + (x >= 0 && z >= 0 && x < wide && z < deep ? Math.max(tops[x * deep + z], lift - 1) : lift - 1); }
            public int low() { return lift - 4 - c[1]; }
            public int high() { return hi[1] + 1 - c[1]; }
        };
        OneFront front = new OneFront(land, 0, 0, 0, wave, WHOLE ? 60 : Math.max(Math.max(Math.max(c[0] - lo[0], hi[0] - c[0]), Math.max(c[2] - lo[1], hi[2] - c[2])), Math.max(c[1] + 1, hi[1] + 1 - c[1])) + 2);
// what the front takes on its way says only how much of it goes on; whether a wall is lost is asked once, here, by all the push it has had
        front.field((x, y, z, r) -> { if (s.at(x + c[0], y + c[1], z + c[2]) >= 0) byFront++; });
        peak = new double[6 * n]; lasts = new double[6 * n]; comes = new double[6 * n];
        part = new double[6 * n]; fades = new double[6 * n]; tardy = new double[6 * n]; struck = new double[6 * n]; hits = new double[6 * n];
        had = new double[6 * n]; most = new double[6 * n]; owed = new double[6 * n]; asked = new double[6 * n]; net = new double[6 * n]; got = new double[6 * n]; top = new double[6 * n]; next = new double[6 * n]; far = new double[6 * n]; looksAt = new int[6 * n]; place = new int[6 * n]; near = new int[6 * n]; past = new int[6 * n]; share = new double[6 * n]; fade = new double[6 * n]; late = new double[6 * n]; till = new double[6 * n]; from = new double[6 * n]; to = new double[6 * n]; bore = new double[6 * n]; under = new double[6 * n]; pace = new double[n]; gap = new double[n];
        node = new int[6 * n]; open = new int[6 * n]; list = new int[6 * n]; went = new int[n]; flew = new int[n];
        gives = new boolean[n];
        ends = new double[6 * n]; quiet = new double[6 * n];
        press = new double[6 * n + 1]; mate = new int[6 * n]; wall = new int[n + 1]; reached = new int[6 * n]; hit = new boolean[n]; plates = new Break.Plate[6 * n];
        Road road = new Road(wave);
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
            comes[o] = whole(road.to(r), 1e6);
            ends[o] = comes[o] + 12 * lasts[o];
            last = Math.max(last, comes[o] + lasts[o]);
        }
        // the front's curve has in it what the gas does in the open; the air gives only what the walls add to that: the same charge is worked twice on one grid, among the walls and on bare ground, and the second is taken off. So no rule
        // says what is "inside", and where nothing shuts the gas in the difference is nothing by itself. Past NEAR it is not worked, for so far off nothing of a house breaks, gas or no gas (Far)
        double far = Math.sqrt(sq(c[0], lo[0], hi[0]) + sq(c[2], lo[1], hi[2]) + sq(c[1], 0, hi[1])), cube = Math.cbrt(kg);
        boolean roof = far <= NEAR * cube;
        house = new int[][]{{lo[0], 0, lo[1]}, {hi[0] + 1, hi[1] + 1, hi[2] + 1}};
        hand = Math.max(BURNS, HAND * longest(house) / Air.SOUND);
        int edge = 3 + (int) Math.ceil(EDGE * cube);
        int[] box = {Math.min(lo[0], c[0] - 1) - edge, -1, Math.min(lo[1], c[2] - 1) - edge, Math.max(hi[0], c[0] + 1) + edge + 1, Math.max(hi[1], c[1] + 1) + edge + 1, Math.max(hi[2], c[2] + 1) + edge + 1};
        this.box = box;
        if (fine == 0) { over = true; return; }
        air = roof ? new Air(this::solid, box[0], box[1], box[2], box[3], box[4], box[5]) : null;
        bare = roof ? Bare.of(kg, c[1] - lift, fine) : null;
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
        if (air != null) for (int o = 0; o < open.length; o++) quiet[o] = open[o] < 0 ? 0 : bare.over() + tardy[o];
        for (int o = 0; o < quiet.length; o++) { loud = Math.max(loud, quiet[o]); passed = Math.max(passed, ends[o]); }
        faces(node, air);
        lists();
        if (through) on(Double.MAX_VALUE);
    }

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
            double h = step(now, fine), top = presses(h);
            int gone = bears(h);
            pays();
            for (int j = 0; j < gone; j++) opens(went[j], node, air);
            strikes(now + h);
            if (gone > 0) lists();
            if (air != null) {
                if (now < burns) given += air.burn(kg * AFTER * Math.min(h, burns - now) / burns);
                air.carries = now < burns; air.tau = SWING * Math.clamp(now * SHARE, FIRST, RINGS); if (now >= hand / fine) air.settles(house[0], house[1]); if (!rests) air.on(h);
            }
            now += h;
            step++;
            if (top >= CALM || now <= last || now <= burns) noise = now;
            // what is calm stays so: what is still in the air flies on and falls, and the air is no more asked
            rests = now - noise > REST;
            over = now >= 4 || now > last && now > burns && top < CALM && flights.isEmpty();
        }
        if (over && end == 0) ends();
        return over;
    }
    /** What presses on each face that looks into air, Pa, in the order of the list. @return the most of it. */
    private double presses(double h) {
        double mid = now + h / 2;
        if (air == null || rests) Arrays.fill(press, 0, looks, 0); else air.over(looks, looksAt, press);
        if (now < loud) {
            // what the open would have brought is over at some moment, and is not asked for after it
            if (now < bare.over()) { float[] free = bare.at(step); for (int k = 0; k < nears; k++) { int q = near[k]; press[q] -= share[q] * free[place[q]]; } }
            for (int k = 0; k < fars; k++) { int q = past[k]; if (now < till[q]) press[q] -= share[q] * (fade[q] * then(q, now - late[q])); }
        }
        wholes(looks, press);
        if (mid < passed) for (int q = 0; q < looks; q++) {
            if (!(mid >= from[q] && mid < to[q])) continue;
            int o = list[q];
            double g = press[q], u = (mid - comes[o]) / lasts[o];
            if (u < 1) { double p = Math.max(g, peak[o] * pushed(u)); owed[o] += (p - g) * h; press[q] = p; }
            else press[q] = Math.max(LOW, g + owed[o] * Math.E * pushed(u) / lasts[o]);
        }
        double top = 0;
        for (int q = 0; q < looks; q++) top = Math.max(top, Math.abs(press[q]));
        press[looks] = 0;
        return top;
    }
    private static void wholes(int n, double[] p) { for (int q = 0; q < n; q++) p[q] = Math.rint(p[q]); }
    /** What the open has at a face past the worked ball at a moment, between the two steps beside it; the step is found from where it was, for time only goes on. */
    private double then(int q, double when) {
        if (when < 0) return 0;
        double[] moment = bare.moment;
        int o = list[q], k = reached[o], last = moment.length - 1;
        while (k < last && moment[k + 1] <= when) k++;
        reached[o] = k;
        float[] was = bare.kept[k];
        if (k == last) return when == moment[last] ? was[place[q]] : 0;
        double t = (when - moment[k]) / (moment[k + 1] - moment[k]);
        return was[place[q]] * (1 - t) + bare.kept[k + 1][place[q]] * t;
    }
    /** What each wall makes of it. Equal pushes on both sides hold each other, and what sucks behind a wall helps what presses before it. @return how many blocks went, in {@link #went}. */
    private int bears(double h) {
        int gone = 0;
        for (int q = 0; q < looks; q++) net[q] = press[q] - press[mate[q]];
        for (int b = 0; b < walls; b++) {
            int from = wall[b], to = wall[b + 1], i = list[from] / 6;
            if (gives[i]) {
                // what has given is pressed on and flies; the gap round it is as large as its face when it has gone a quarter of a metre, and only then the gas is out and the block away: who gives first does not spare its neighbours at once
                double hard = 0;
                int sides = 0;
                for (int q = from; q < to; q++) { int k = list[q] - 6 * i; if ((flew[i] >> k & 1) == 0) continue; hard = sides == 0 ? net[q] : Math.max(hard, net[q]); sides |= 1 << k; }
                pace[i] = Math.max(0, pace[i] + hard / s.stuff[i].mass() * h);
                gap[i] += pace[i] * h;
                if (gap[i] >= .25) { when[i] = lastWent = now + h; goes(i, air, pace[i], sides, node, i); flies(i, pace[i], sides, now + h); went[gone++] = i; }
                // it has had what it has had
                Arrays.fill(net, from, to, 0);
            } else if (hit[i]) {
                for (int q = from; q < to; q++) {
                    int o = list[q];
                    if (struck[o] > 0) { got[q] += struck[o]; top[q] = Math.max(top[q], hits[o]); next[q] = 0; net[q] = Math.max(net[q], 1e-9); }
                    struck[o] = hits[o] = 0;
                }
                hit[i] = false;
            }
        }
        // what sucks it takes back what has pressed it, never below rest: else a wall goes by how long a room rings
        adds(looks, h, net, got, top);
        due(looks, net, got, top, next, far);
        for (int q = 0; q < looks; q++) {
            // far from its limit it is asked again when it has had a tenth more; near it at every step, for the moment it goes lets the air out
            if (!(far[q] >= 0) || net[q] <= 0) continue;
            int i = list[q] / 6, sides = 0;
            double flies = 0;
            for (; q < looks && list[q] / 6 == i; q++) {
                int o = list[q];
                // what it has borne it bears again: a room that rings brings the same push many times
                if (!(far[q] >= 0) || net[q] <= 0 || got[q] <= bore[o] && top[q] == under[o]) continue;
                bore[o] = got[q]; under[o] = top[q];
                // the blocks of a plate are those it was hit with: what goes meanwhile is still on its way
                if (plates[o] == null) plates[o] = Break.plate(t, s.x[i], s.y[i], s.z[i], o - 6 * i ^ 1);
                long a = plates[o].press(top[q], got[q]);
                if (Break.breaks(a)) { flies = Math.max(flies, Break.speed(a)); sides |= 1 << o - 6 * i; }
                else next[q] = Break.strain(a) < .4 ? 1.1 * got[q] : 0;
            }
            q--;
            if (sides != 0) { gives[i] = true; pace[i] = flies; flew[i] = sides; }
        }
        return gone;
    }
    private static void adds(int n, double h, double[] net, double[] got, double[] top) { for (int q = 0; q < n; q++) { got[q] = Math.max(0, got[q] + net[q] * h); top[q] = Math.max(top[q], net[q]); } }
    private static void due(int n, double[] net, double[] got, double[] top, double[] next, double[] to) { for (int q = 0; q < n; q++) to[q] = Math.min(top[q] - 300, got[q] - next[q]); }
    /** A piece in flight: from where, which way, how quick, N s, Pa, since when. */
    private static final class Flight {
        final int x, y, z, way;
        final double speed, blow, peak, since;
        /** So far there is nothing in its way, and there never will be: blocks only go. */
        int clear;
        Flight(int x, int y, int z, int way, double speed, double blow, double peak, double since) { this.x = x; this.y = y; this.z = z; this.way = way; this.speed = speed; this.blow = blow; this.peak = peak; this.since = since; }
    }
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
            for (int d = f.clear + 1; d <= far; d++) {
                int x = f.x + d * D[f.way][0], y = f.y + d * D[f.way][1], z = f.z + d * D[f.way][2];
                if (!solid(x, y, z)) continue;
                int q = s.at(x, y, z);
                if (q >= 0 && !s.ground[q]) { int o = 6 * q + (f.way ^ 1); hit[q] = true; struck[o] += Math.rint(f.blow); hits[o] = Math.max(hits[o], Math.rint(f.peak)); }
                ends = true;
                break;
            }
            f.clear = far;
            if (ends) l.remove();
        }
    }
    /** s in which a thing falls a metre. */
    private static final double FALLS = Math.sqrt(2 / 9.81);
    /** The moment of play it has come to, s. */
    double now() { return now; }

    private void ends() {
        int n = s.n;
        end = now;
        tells();
        if (air != null) { steps = air.steps; rounds = air.again; rounds2 = 0; }
        for (int i = 0; i < n; i++) if (gives[i] && !broken[i]) { broken[i] = true; when[i] = lastWent = end; }
        if (air != null) { after = air.energy(); }
        for (int i = 0; i < n; i++) for (int k = 0; k < 6; k++) if (had[6 * i + k] > 0 && k / 2 != 1) {
            double m = most[6 * i + k], im = had[6 * i + k];
            if (broken[i]) { double b = Blast.bore(t, s.x[i], s.y[i], s.z[i], m, im, k ^ 1); m *= b; im *= b; }
            Stand.Push to = k < 2 ? px : pz;
            to.force[i] += (k & 1) == 0 ? -Math.round(m) : Math.round(m);
            to.blow[i] += (k & 1) == 0 ? -Math.round(im) : Math.round(im);
        }
    }

    /** A share of the time gone by since the charge went off: what presses changes the slower the later it is. */
    static double step(double now, double fine) { return fine * Math.max(now * SHARE, FIRST); }
    static final boolean WHOLE = Boolean.getBoolean("whole");
    /** The longest the damping of a swing is reckoned by, s: a number of the law and not of the step. */
    private static final double RINGS = 2e-3;
    static double SWING = Double.parseDouble(System.getProperty("swing", ".05"));
    static double SHARE = Double.parseDouble(System.getProperty("share", ".01")), FIRST = Double.parseDouble(System.getProperty("first", "1e-4"));

    /** The gas of a charge on bare ground, on the grid and in the steps of the building's: worked once for a weight and a height and kept, an eighth of it, for the rest is the same turned. */
    static final class Bare {
        /** The last few asked for: some 10 MB each. */
        private static final Map<String, FutureTask<Bare>> KEPT = new LinkedHashMap<>(16, .75f, true) { protected boolean removeEldestEntry(Map.Entry<String, FutureTask<Bare>> e) { return size() > 8; } };
        static void forget() { synchronized (KEPT) { KEPT.clear(); } }
        private final int wide, high;
        private final List<float[]> at = new ArrayList<>();
        private final float[] rest;
        private final List<Double> whens = new ArrayList<>();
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
            double till = new Road(w).to(wide) + Math.E * w.impulse(wide) / w.peak(wide), burns = BURNS, now = 0;
            int from = full ? -wide : -3;
            Air r = new Air((a, b, c) -> b < 0, from, -1, from, wide + 1, high + 1, wide + 1);
            if (!full) r.mirrored();
            r.fine = fine;
            if (RIM) r.from(.5, y + .5, .5);
            r.give(r.at(0, y, 0), kg * HEAT, kg);
            double most = 1e9;
            while (now < till || most > CALM && now < 1) {
                most = 0;
                float[] f = new float[(wide + 1) * (wide + 2) / 2 * (high + 1)];
                for (int b = 0; b <= high; b++) for (int a = 0; a <= wide; a++) for (int c = 0; c <= a; c++) { float q = (float) r.over(r.at(a, b, c)); f[b * (wide + 1) * (wide + 2) / 2 + a * (a + 1) / 2 + c] = q; most = Math.max(most, Math.abs(q)); }
                at.add(f);
                whens.add(now);
                double h = step(now, fine);
                if (now < burns) r.burn(kg * AFTER * Math.min(h, burns - now) / burns);
                r.carries = now < burns; r.tau = SWING * Math.clamp(now * SHARE, FIRST, RINGS);
                r.on(h);
                now += h;
            }
            steps = r.steps;
            moment = whens.stream().mapToDouble(v -> v).toArray(); kept = at.toArray(float[][]::new);
        }
        private final double[] moment;
        private final float[][] kept;
        /** From then on it rests. */
        double over() { return Math.nextUp(moment[moment.length - 1]); }
        private long steps;
        String says() { return at.size() + " steps of play, " + steps + " of the air, a ball of " + wide + " blocks, " + at.size() * (long) rest.length * 4 / 1000000 + " MB kept"; }
        String apart(Bare o) { float m = 0; for (int i = 0; i < at.size(); i++) for (int j = 0; j < at.get(i).length; j++) m = Math.max(m, Math.abs(at.get(i)[j] - o.at.get(i)[j])); return at.size() + " and " + o.at.size() + " steps, " + m + " Pa apart"; }
        int at(int x, int y, int z) { int a = Math.max(Math.abs(x), Math.abs(z)), c = Math.min(Math.abs(x), Math.abs(z)); return y < 0 || y > high || a > wide ? -1 : y * (wide + 1) * (wide + 2) / 2 + a * (a + 1) / 2 + c; }
        /** How far along the way from the charge to there the worked ball ends, of the whole. */
        double within(int x, int y, int z) { return (wide - 1.) / Math.max(Math.max(Math.abs(x), Math.abs(z)), Math.abs(y)); }
        /** Pressure at that step by place; none once it has rested. */
        float[] at(int step) { return step < at.size() ? at.get(step) : rest; }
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
    private static final double BURNS = .08;
    /**
     * The air is worked by large cells ({@link Rooms}) from when a wave could have run so many times over the longest free way in the building, from wall to wall: by then it has been thrown back from everything there is and what is left swings as large
     * cells can. In a hall that takes as much longer as the hall is long; a wave along it is sharp as long as it is loud. By T2's measure the ruin is then .2 % of the charge from the metre grid's, where half the step moves it 1.5. It goes finer with
     * the step.
     */
    static double HAND = Double.parseDouble(System.getProperty("hand", "3.5"));
    private final double hand;
    /** The longest run of air between two walls, along x, up or along z. */
    private int longest(int[][] house) {
        int most = 1;
        for (int k = 0; k < 3; k++) {
            int p = (k + 1) % 3, q = (k + 2) % 3;
            int[] c = new int[3];
            for (c[p] = house[0][p]; c[p] < house[1][p]; c[p]++) for (c[q] = house[0][q]; c[q] < house[1][q]; c[q]++) {
                int from = Integer.MIN_VALUE;
                for (c[k] = house[0][k] - (k == 1 ? 1 : 0); c[k] < house[1][k]; c[k]++) if (solid(c[0], c[1], c[2])) { if (from > Integer.MIN_VALUE) most = Math.max(most, c[k] - from - 1); from = c[k]; }
            }
        }
        return most;
    }
    /** In units of a charge's own size, m / kg^(1/3): past this from all that is asked the gas is not worked. At 4 a fence post that came nearer than the house turned it on for the house too. */
    static final boolean RIM = !Boolean.getBoolean("still");
    static double EDGE = Double.parseDouble(System.getProperty("edge", "0"));
    static double REACH = Double.parseDouble(System.getProperty("reach", "5"));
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
    /** What the faces have had so far goes back from the order of the list to the order of the blocks. */
    private void tells() { for (int q = 0; q < looks; q++) { int o = list[q]; had[o] = got[q]; most[o] = top[q]; asked[o] = next[q]; } }
    private void lists() {
        tells();
        looks = walls = nears = fars = 0;
        for (int i = 0, o = 0; i < s.n; i++) {
            int from = looks;
            for (int k = 0; k < 6; k++, o++) if (node[o] != -2) { list[looks] = o; mate[looks] = (k & 1) == 1 && node[o - 1] != -2 ? looks - 1 : -1; if (mate[looks] >= 0) mate[looks - 1] = looks; looks++; }
            if (looks > from) wall[walls++] = from;
        }
        wall[walls] = looks;
        for (int q = 0; q < looks; q++) { int o = list[q]; if (mate[q] < 0) mate[q] = looks; got[q] = had[o]; top[q] = most[o]; next[q] = asked[o]; till[q] = quiet[o]; looksAt[q] = node[o];
            if (quiet[o] > 0) { place[q] = open[o]; share[q] = part[o]; fade[q] = fades[o]; late[q] = tardy[o]; if (fades[o] == 0) near[nears++] = q; else past[fars++] = q; }
            from[q] = comes[o]; to[q] = ends[o]; }
    }
    private void faces(int[] node, Air air) { for (int i = 0; i < s.n; i++) for (int k = 0; k < 6; k++) { int x = s.x[i] + D[k][0], y = s.y[i] + D[k][1], z = s.z[i] + D[k][2]; node[6 * i + k] = broken[i] || s.ground[i] || solid(x, y, z) ? -2 : air == null ? -1 : air.at(x, y, z); } }
/** When the front comes to a distance: the way walked once, by tenths of a metre, and asked for every face. */
    private static final class Road {
        private final OneFront.Wave w;
        private double[] at = new double[256], when = new double[257];
        private int many;
        private double x = .05;
        Road(OneFront.Wave w) { this.w = w; }
        double to(double r) {
            while (x < r) {
                if (many == at.length) { at = Arrays.copyOf(at, 2 * many); when = Arrays.copyOf(when, 2 * many + 1); }
                at[many] = x; when[many + 1] = when[many] + .1 / Shock.front(w.peak(x)); many++; x += .1;
            }
            int k = Arrays.binarySearch(at, 0, many, r);
            return when[k < 0 ? -k - 1 : k];
        }
    }
    /** The front's push by the share of its time gone by: falling to nothing at 1, and what sucks after it, to 12 of them. By 256 places for each: the exponential itself is not the same on every machine, and was asked some half a million times. */
    private static final double[] PUSH = new double[12 * 256 + 2];
    static { for (int k = 0; k < PUSH.length; k++) { double u = k / 256.; PUSH[k] = (1 - u) * StrictMath.exp(-u); } }
    private static double pushed(double u) { double v = u * 256; int k = (int) v; v -= k; return PUSH[k] * (1 - v) + PUSH[k + 1] * v; }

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
        int m = Math.min(16, at.length);
        // between a moment at which it holds and a later one at which it does not, the one in the middle is asked, and only as long as something fell between the two
        int[] holds = new int[s.n], gone = new int[s.n];
        Arrays.fill(holds, -1); Arrays.fill(gone, m);
        for (int step = Integer.highestOneBit(Math.max(1, m)); step > 0 && left > 0; step >>= 1) for (int k = step - 1; k < m; k += 2 * step) {
            boolean asked = false;
            for (int i = 0; i < s.n && !asked; i++) asked = Double.isNaN(when[i]) && holds[i] < k && k < gone[i];
            if (!asked) continue;
            double now = at[(int) ((long) k * (at.length - 1) / Math.max(1, m - 1))];
            Stand then = new Stand(s);
            for (int i = 0; i < s.n; i++) if (broken[i] && this.when[i] <= now) then.lose(s.x[i], s.y[i], s.z[i]);
            then.settle();
            for (int i = 0; i < s.n; i++) if (Double.isNaN(when[i])) { if (then.here[i]) holds[i] = Math.max(holds[i], k); else gone[i] = Math.min(gone[i], k); }
        }
        for (int i = 0; i < s.n; i++) if (Double.isNaN(when[i]) && gone[i] < m) when[i] = at[(int) ((long) gone[i] * (at.length - 1) / Math.max(1, m - 1))];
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
}
