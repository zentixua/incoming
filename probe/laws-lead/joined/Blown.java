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
    final Near t;
    final Cells world;
    final int[] c;
    final double kg;
    final Stand s;
    final boolean[] broken;
    /** When each block that the push took went, s after the burst; and the last of them. What falls falls then. */
    final double[] when;
    double lastWent;
    /** Height of the plain under the charge ({@link Lie#height}). */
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
    private final double[] part, struck, hits;
    final double[] had, most, owed;
    private final double[] asked, bore, under, pace, gap;
    /** What a wall bears at a face however long it is pressed, Pa, 0 while nobody has asked; the motion it has under the push it has now, N s; and all that has come to the face, N s and Pa, for the building's own question. */
    private final double[] holds, moves, all, high;
    /**
     * How straight the front meets a face: from the charge to the middle of the face itself, half a block behind the air before it. From the middle of that air a charge that lies in it came along the wall, and with 50 kg a brick at three blocks had
     * more than the one it touched.
     */
    static double cos(double dx, double dy, double dz, int k) {
        double x = dx - .5 * D[k][0], y = dy - .5 * D[k][1], z = dz - .5 * D[k][2];
        return Math.max(0, -(x * D[k][0] + z * D[k][2] + y * D[k][1]) / Math.sqrt(x * x + z * z + y * y));
    }
    /**
     * Pa s the front brings to a face in the open, by how straight it comes, as {@link Break#onFace} has the peak: along the wall the wave's own, head-on what was measured on walls (Kingery and Bulmash 1984, free air). The wave's own times the ratio
     * of the peaks is the same from 3 m of 1 kg on; nearer it has a quarter of it, for what the charge itself throws out is not in it.
     */
    static double push(double r, double kg, double share, double im, double cos) {
        double c = Math.min(1, cos), w = Math.cbrt(kg);
        return w * thrownBack(r / w) * share * c * c + im * (1 - c) * (1 - c);
    }
    /**
     * What is left of a front's push on a face when the blow has run off round the edges of its wall: thrown back is what the wave has not of itself, and that is eased from each free edge on at the speed of sound, as Hudson has it for a step
     * ((2 / pi) asin of the root of the way to the edge over the way sound has gone; Sandia 1955, held against walls by Rigby and others 2014). Who stands in a corner or on the ground has no edge there; an opening a block wide is none.
     */
    static double round(Cells t, int x, int y, int z, int k, double push, double im, double peak) {
        if (push <= im) return push;
        double lasts = Math.E * push / peak;
        double[] far = new double[4];
        int many = 0;
        for (int e = 0; e < 6; e++) if (e >> 1 != k >> 1) for (int d = 1; d <= SOUND * lasts + 1; d++) {
            int a = x + d * D[e][0], b = y + d * D[e][1], c = z + d * D[e][2];
            if (b < 0 || t.at(a + D[k][0], b + D[k][1], c + D[k][2]).solid()) break;
            if (t.at(a, b, c).solid() || t.at(a + D[e][0], b + D[e][1], c + D[e][2]).solid()) continue;
            if (b + D[e][1] >= 0) far[many++] = (d - .5) / (SOUND * lasts);
            break;
        }
        if (many == 0) return push;
        double has = 0, all = 0;
        for (int j = 0; j < 32; j++) {
            double u = (j + .5) / 32, by = (1 - u) * StrictMath.exp(-u), left = by;
            all += by;
            Arrays.sort(far, 0, many);
            for (int q = 0; q < many; q++) if (far[q] < u) left *= 2 / Math.PI * StrictMath.asin(Math.sqrt(far[q] / u));
            has += left;
        }
        return im + (push - im) * has / all;
    }
    private static final double SOUND = 340.3;
    /** Pa s on a wall, head-on, of 1 kg at so many metres; measured from 0.06 to 40. */
    private static double thrownBack(double z) {
        double u = -.204004553231 + 1.37882996018 * StrictMath.log10(Math.clamp(z, .06, 40));
        return StrictMath.pow(10, 2.55875660396 - .903118886091 * u + .101771877942 * u * u - .0242139751146 * u * u * u);
    }
    /** When a face has nothing more to get from the front. */
    private final double[] ends;
    /**
     * In the order of the list, for plain loops: what presses on a face and what is left of that against the face across the wall; what it has had and the most of it, when it is to be asked again, how near that is; from when and till when the front
     * has something to say; its place in the air; the face across the same wall, by its place in the list or the place past the last. And where each wall begins.
     */
    final double[] press, net, got, top;
    private final double[] next, due, from, to, came, peaks;
    final int[] wall;
    private final int[] place, mate;
    int walls;
    /** Of a wall: whether something was thrown at it. Of a face: the plate it is of, looked up once, for a wall is asked as it was hit: what goes meanwhile is still on its way. */
    private final boolean[] hit;
    final Break.Plate[] plates;
    /** From then on the front has nothing to say at any face. */
    private double passed;
    /** The sides it was pressed out by: what sucks there afterwards holds it back. */
    private final int[] flew;
    final int[] node, list;
    private final int[] went;
    private final boolean[] gives;
    private final double fine;
    double last;
    private double burns, now;
    int looks;
    private int step;
    private Air air;
    private Plain plain;
    private Lie lie;
    private Tap tap;
    private boolean over, rests;
    private double noise;
    /** A house full of air swings there and back in some .2 to .4 s, and is calm for a moment twice in that: it has to have been calm for longer (est.). */
    private static final double REST = .2;

    /** What a land among others has from without ({@link Together}): the air they share, what the charge's gas does in the open at a place, what stands over a column, and who wants to know what presses. */
    interface With {
        Air air(Gas.Land shut, int[] box);
        Bare bare(double kg, int high, double fine);
        int top(int x, int z);
        int high();
        void presses(int o, double push);
    }
    private final With with;
    /** A charge too far off for its gas to come here: only its wave does ({@link Wash}). Null: the gas is in the worked air. */
    private final Wash wash;
    /** As {@link #over}, but for the others: who is calm waits for them, for the air is one. */
    boolean calm;
    Blown(Cells world, Stand s, int[] charge, double kg, double fine) { this(world, s, charge, kg, fine, true); }
    Blown(Cells world, Stand s, int[] charge, double kg, double fine, boolean through) { this(world, s, charge, kg, fine, through, null, false); }
    /** All but the time: the front, the box of air, the faces. */
    Blown(Cells world, Stand s, int[] charge, double kg, double fine, boolean through, With with) { this(world, s, charge, kg, fine, through, with, false); }
    /** dry: without the gas, for the trial of what it adds (Sure). */
    Blown(Cells world, Stand s, int[] charge, double kg, double fine, boolean through, With with, boolean dry) {
        this.with = with; wash = null;
        this.fine = fine; this.s = s; this.world = world; c = charge; this.kg = kg;
        tap = TAP.get();
        wet = water(world.at(c[0], c[1], c[2]));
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
        // nothing but land: no building at all, and nothing to ask
        if (lo[0] == Integer.MAX_VALUE) { lo[0] = hi[0] = c[0]; lo[1] = hi[2] = c[2]; hi[1] = Math.max(0, c[1]); }
        Near t = new Near(world, lo[0] - NEXT, -2, lo[1] - NEXT, hi[0] + NEXT, hi[1] + NEXT, hi[2] + NEXT);
        OneFront.Wave wave = OneFront.Wave.tnt(kg);
        // a charge set into a block has that block first: its gas is shut in there with it and presses until it goes; from then on the charge stands in the room the block has left
        int in = s.at(c[0], c[1], c[2]);
        if (in >= 0 && !s.ground[in] && s.stuff[in].solid() && java.util.stream.IntStream.range(0, 6).anyMatch(k -> Break.breaks(Break.press(t, c[0], c[1], c[2], kg * HEAT * Air.G1, kg * HEAT * Air.G1 * BURNS, k)))) { broken[in] = true; t.empty(c[0], c[1], c[2]); }
        // a charge set into soil or rock at its face throws that open, as it lies there or listed; deep under, its gas stays shut in
        if (c[1] >= 0 && (in < 0 || s.ground[in]) && t.at(c[0], c[1], c[2]).natural() && java.util.Arrays.stream(D).anyMatch(d -> !t.at(c[0] + d[0], c[1] + d[1], c[2] + d[2]).solid())) { t.empty(c[0], c[1], c[2]); if (in >= 0) broken[in] = true; }
        this.t = t;
        int reach = WHOLE ? 60 : Math.max(Math.max(Math.max(c[0] - lo[0], hi[0] - c[0]), Math.max(c[2] - lo[1], hi[2] - c[2])), Math.max(c[1] + 1 - base(), hi[1] + 1 - c[1])) + 2;
        // the front sees the land as it lies, all it reaches, and land and water throw it back whole: no push breaks a hill
        lie = new Lie(reach, hi[1]);
        floor = c[1] - lie.height();
        OneFront front = new OneFront(lie.front(), 0, 0, 0, wave, reach);
// what the front takes on its way says only how much of it goes on; whether a wall is lost is asked once, here, by all the push it has had
        front.field((x, y, z, r) -> { if (s.at(x + c[0], y + c[1], z + c[2]) >= 0) byFront++; });
        peak = new double[6 * n]; lasts = new double[6 * n]; comes = new double[6 * n];
        part = new double[6 * n]; struck = new double[6 * n]; hits = new double[6 * n];
        had = new double[6 * n]; most = new double[6 * n]; owed = new double[6 * n]; asked = new double[6 * n]; bore = new double[6 * n]; under = new double[6 * n]; pace = new double[n]; gap = new double[n];
        node = new int[6 * n]; list = new int[6 * n]; went = new int[n]; flew = new int[n];
        gives = new boolean[n];
        holds = new double[6 * n]; moves = new double[6 * n]; all = new double[6 * n]; high = new double[6 * n]; came = new double[6 * n]; peaks = new double[6 * n];
        ends = new double[6 * n]; press = new double[6 * n + 1]; net = new double[6 * n]; got = new double[6 * n]; top = new double[6 * n]; next = new double[6 * n]; due = new double[6 * n]; from = new double[6 * n]; to = new double[6 * n];
        place = new int[6 * n]; mate = new int[6 * n]; wall = new int[n + 1]; hit = new boolean[n]; plates = new Break.Plate[6 * n];
        Road road = new Road(wave);
        for (int i = 0; i < n; i++) for (int k = 0; k < 6; k++) {
            int x = s.x[i] + D[k][0], y = s.y[i] + D[k][1], z = s.z[i] + D[k][2];
            if (broken[i] || s.ground[i] || t.at(x, y, z).solid() || y < 0) continue;
            double dx = x - c[0], dy = y - c[1], dz = z - c[2], r = Math.max(.5, Math.sqrt(dx * dx + dy * dy + dz * dz)), p = wave.peak(r) * front.share(x - c[0], y - c[1], z - c[2], false), im = wave.impulse(r) * front.share(x - c[0], y - c[1], z - c[2], true);
            part[6 * i + k] = whole(Math.min(1, front.open(x - c[0], y - c[1], z - c[2], true)), 1e3);
            if (p < 100) continue;
            double by = front.seconds(x - c[0], y - c[1], z - c[2]), cos = by < 0 ? cos(dx, dy, dz, k) : front.onto(x - c[0], y - c[1], z - c[2], -D[k][0], -D[k][1], -D[k][2]);
            int o = 6 * i + k;
            peak[o] = Math.rint(Break.onFace(p, cos));
            lasts[o] = Math.E * whole(round(t, s.x[i], s.y[i], s.z[i], k, push(r, kg, im / wave.impulse(r), im, cos), im, peak[o]) / peak[o], 1e6);
            comes[o] = whole(by < 0 ? road.to(r) : by, 1e6);
            ends[o] = comes[o] + 12 * lasts[o];
            last = Math.max(last, comes[o] + lasts[o]);
        }
        // the front's curve, measured on a plain, has in it what the gas does there; the air gives only what it has over that: the same charge is worked twice on one grid, here and on a plain, and the second is taken off as far as the front
        // comes. So no rule says what is "inside", nor what is land and what is building, and where nothing shuts the gas in the difference is nothing by itself. Past NEAR it is not worked, for so far off nothing of a house breaks, gas or no gas (Far)
        double far = Math.sqrt(sq(c[0], lo[0], hi[0]) + sq(c[2], lo[1], hi[2]) + sq(c[1], 0, hi[1])), cube = Math.cbrt(kg);
        double[] room = dry || with != null ? null : room(floor);
        adds = houses(s).adds(c[0], c[1], c[2], kg, room == null ? 1 : room[0]);
        boolean roof = !dry && most(adds) > 0 && far <= NEAR * cube && (room == null || room[1] > .5 || !holds(Math.min(1e4, SURE / room[0])));
        house = new int[][]{{lo[0], base(), lo[1]}, {hi[0] + 1, hi[1] + 1, hi[2] + 1}};
        int edge = 3 + (int) Math.ceil((with == null ? EDGE : 1) * cube);
        int[] box = {Math.min(lo[0], c[0] - 1) - edge, lie.floor(Math.min(lo[0], c[0] - 1) - edge, Math.min(lo[1], c[2] - 1) - edge, Math.max(hi[0], c[0] + 1) + edge, Math.max(hi[2], c[2] + 1) + edge, edge), Math.min(lo[1], c[2] - 1) - edge, Math.max(hi[0], c[0] + 1) + edge + 1, Math.max(hi[1], c[1] + 1) + edge + 1, Math.max(hi[2], c[2] + 1) + edge + 1};
        this.box = box;
        if (fine == 0) { over = true; return; }
        air = !roof ? null : with != null ? with.air(this::solid, box) : new Air(this::solid, box[0], box[1], box[2], box[3], box[4], box[5]);
        plain = roof ? new Plain() : null;
        if (air != null) {
            air.fine = fine;
            if (with == null) air.sleeps();
            hand = with == null ? hand(far > 0 ? last : 0, longest(house)) : Double.MAX_VALUE;
            if (RIM) air.from(c[0] + .5, c[1] + .5, c[2] + .5);
            air.give(air.at(c[0], c[1], c[2]), kg * HEAT, kg);
            given = kg * HEAT;
            burns = BURNS;
        }
        for (double e : ends) passed = Math.max(passed, e);
        faces(node, air);
        lists();
        if (through) on(Double.MAX_VALUE);
    }

    /** The same of a building to which the wave alone comes, however long it presses: the air round it is worked as above, and what sets it going is the wave from without in place of a charge within. */
    Blown(Cells world, Stand s, Wash w, double fine, boolean through) {
        with = null; wash = w; wet = false; this.fine = fine; this.s = s; this.world = world; c = w.charge; kg = 0;
        tap = TAP.get();
        int n = s.n;
        broken = new boolean[n];
        when = new double[n];
        px = pz = null; holds = new double[6 * n]; moves = new double[6 * n]; all = new double[6 * n]; high = new double[6 * n]; came = new double[6 * n]; peaks = new double[6 * n];
        int[] lo = {Integer.MAX_VALUE, 0, Integer.MAX_VALUE}, hi = {Integer.MIN_VALUE, 0, Integer.MIN_VALUE};
        for (int i = 0; i < n; i++) if (!s.ground[i]) {
            lo[0] = Math.min(lo[0], s.x[i]); lo[2] = Math.min(lo[2], s.z[i]);
            hi[0] = Math.max(hi[0], s.x[i]); hi[1] = Math.max(hi[1], s.y[i]); hi[2] = Math.max(hi[2], s.z[i]);
        }
        t = new Near(world, lo[0] - NEXT, -2, lo[2] - NEXT, hi[0] + NEXT, hi[1] + NEXT, hi[2] + NEXT);
        peak = new double[6 * n]; lasts = new double[6 * n]; comes = new double[6 * n];
        part = new double[6 * n]; struck = new double[6 * n]; hits = new double[6 * n];
        had = new double[6 * n]; most = new double[6 * n]; owed = new double[6 * n]; asked = new double[6 * n]; bore = new double[6 * n]; under = new double[6 * n]; pace = new double[n]; gap = new double[n];
        node = new int[6 * n]; list = new int[6 * n]; went = new int[n]; flew = new int[n];
        gives = new boolean[n];
        ends = new double[6 * n]; press = new double[6 * n + 1]; net = new double[6 * n]; got = new double[6 * n]; top = new double[6 * n]; next = new double[6 * n]; due = new double[6 * n]; from = new double[6 * n]; to = new double[6 * n];
        place = new int[6 * n]; mate = new int[6 * n]; wall = new int[n + 1]; hit = new boolean[n]; plates = new Break.Plate[6 * n];
        box = new int[]{lo[0] - Wash.EDGE, -1, lo[2] - Wash.EDGE, hi[0] + Wash.EDGE + 1, hi[1] + Wash.EDGE + 1, hi[2] + Wash.EDGE + 1};
        house = new int[][]{{lo[0], 0, lo[2]}, {hi[0] + 1, hi[1] + 1, hi[2] + 1}};
        boolean any = w.comes(this, lo, hi);

        now = w.begins;
        if (!any || fine == 0) { over = true; end = now; return; }
        for (int o = 0; o < peak.length; o++) if (peak[o] > 0) passed = Math.max(passed, ends[o] = comes[o] + Math.max(3 * Wash.FIRST, w.measured ? 3 * lasts[o] : 0));
        air = new Air(this::solid, box[0], box[1], box[2], box[3], box[4], box[5]);
        air.fine = fine;
        air.carries = false;
        air.tau = SWING * RINGS / 2;
        air.from((lo[0] + hi[0] + 1) / 2., 0, (lo[2] + hi[2] + 1) / 2.);
        air.washed(w, now);
        faces(node, air);
        lists();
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
    final int[] box;
    /** All an answer hangs on beside the listed blocks: what the front brings to each face, and what stands unlisted in the worked air. Where two are the same the answers are. */
    String hangs() {
        StringBuilder b = new StringBuilder().append(lie.height()).append(Arrays.toString(peak)).append(Arrays.toString(lasts)).append(Arrays.toString(comes)).append(Arrays.toString(part));
        for (int y = box[1]; y < box[4]; y++) for (int x = box[0]; x < box[3]; x++) for (int z = box[2]; z < box[5]; z++) if (y >= 0 && s.at(x, y, z) < 0 && solid(x, y, z)) b.append(x).append(',').append(y).append(',').append(z).append(beside(x, y, z) ? t.at(x, y, z).name() : "").append(' ');
        return b.toString();
    }

    /** Whether the building touches it: only then what it is made of has a say. */
    private boolean beside(int x, int y, int z) { for (int k = 0; k < 27; k++) if (s.at(x + k / 9 - 1, y + k / 3 % 3 - 1, z + k % 3 - 1) >= 0) return true; return false; }

    /** Goes on to that moment of play. @return whether nothing presses any more: then it is over, and {@link #answer} may be asked */
    boolean on(double until) {
        while (!over && now < until) {
            double h = wash == null ? step(now, fine) : Math.min(fine * RINGS, air.longest()), most = presses(h);
            int gone = bears(h);
            pays();
            for (int j = 0; j < gone; j++) opens(went[j], node, air);
            strikes(now + h);
            if (gone > 0) lists();
            if (gone > 0 && wash != null) wash.opened(went, gone);
            if (wash != null) air.on(h);
            else if (air != null) {
                if (now < burns) given += air.burn(kg * AFTER * Math.min(h, burns - now) / burns);
                air.carries = now < burns; air.tau = swing(now);
                if (now >= hand / fine) air.settles(house[0], house[1]);
                if (!rests) air.on(h);
            }
            now += h;
            step++;
            if (most >= CALM || now <= last || now <= burns) noise = now;
            // what is calm stays so: what is still in the air flies on and falls, and the air is no more asked
            rests = wash == null && with == null && now - noise > REST;
            calm = now > last && now > burns && most < CALM && flights.isEmpty();
            over = wash != null ? wash.over(h) && lands() : now >= 4 || calm && with == null;
        }
        if (over && end == 0) ends();
        return over;
    }
    /** The front's push by the share of its time gone by: falling to nothing at 1, and what sucks after it, to 12 of them. By 256 places for each: the exponential itself is not the same on every machine, and was asked some half a million times. */
    private static final double[] PUSH = new double[12 * 256 + 2];
    static { for (int k = 0; k < PUSH.length; k++) { double u = k / 256.; PUSH[k] = (1 - u) * StrictMath.exp(-u); } }
    static double pushed(double u) { double v = u * 256; int k = (int) v; v -= k; return PUSH[k] * (1 - v) + PUSH[k + 1] * v; }
    /** What presses on each face that looks into air, Pa. @return the most of it. */
    private double presses(double h) {
        double mid = now + h / 2, most = 0;
        if (air == null || rests) Arrays.fill(press, 0, looks, 0); else air.over(looks, place, press);
        if (plain != null && !rests) plain.takes(looks, list, press);
        if (adds != null && !rests) for (int q = 0; q < looks; q++) press[q] *= adds[list[q] / 6];
        wholes(looks, press);
        double[] gas = tap == null ? null : Arrays.copyOf(press, looks);
        if (mid < passed) for (int q = 0; q < looks; q++) {
            if (!(mid >= from[q] && mid < to[q])) continue;
            int o = list[q];
            double g = press[q], u = (mid - comes[o]) / lasts[o];
            if (wash != null) press[q] = wash.first(o, g, mid - comes[o], h);
            else if (u < 1) { press[q] = Math.max(g, peak[o] * pushed(u)); owed[o] += (press[q] - g) * h; }
            else press[q] = Math.max(LOW, g + owed[o] * Math.E * pushed(u) / lasts[o]);
        }
        for (int q = 0; q < looks; q++) most = Math.max(most, Math.abs(press[q]));
        if (with != null) for (int q = 0; q < looks; q++) with.presses(list[q], press[q] * h);
        if (tap != null) for (int q = 0; q < looks; q++) tap.at(now, h, list[q], press[q], gas[q]);
        press[looks] = 0;
        return most;
    }
    private static void wholes(int n, double[] p) { for (int q = 0; q < n; q++) p[q] = Math.rint(p[q]); }
    /** What each wall makes of it. Equal pushes on both sides hold each other, and what sucks behind a wall helps what presses before it. @return how many blocks went, in {@link #went}. */
    private int bears(double h) {
        int gone = 0;
        for (int q = 0; q < looks; q++) net[q] = press[q] - press[mate[q]];
        for (int b = 0; b < walls; b++) {
            int first = wall[b], last = wall[b + 1], i = list[first] / 6;
            if (gives[i]) {
                // what has given is pressed on and flies; the gap round it is as large as its face when it has gone a quarter of a metre, and only then the gas is out and the block away: who gives first does not spare its neighbours at once
                double hard = 0;
                int sides = 0;
                for (int q = first; q < last; q++) { int k = list[q] - 6 * i; if ((flew[i] >> k & 1) == 0) continue; hard = sides == 0 ? net[q] : Math.max(hard, net[q]); sides |= 1 << k; }
                pace[i] = Math.max(0, pace[i] + hard / s.stuff[i].mass() * h);
                gap[i] += pace[i] * h;
                if (gap[i] >= .25) { when[i] = lastWent = now + h; goes(i, air, pace[i], sides, node, i); flies(i, pace[i], sides, now + h); went[gone++] = i; }
                // it has had what it has had
                Arrays.fill(net, first, last, 0);
            } else if (hit[i] && wash == null) for (int q = first; q < last; q++) {
                int o = list[q];
                if (struck[o] > 0) { got[q] += struck[o]; top[q] = Math.max(top[q], hits[o]); came[q] += struck[o]; peaks[q] = Math.max(peaks[q], hits[o]); moves[o] += struck[o]; next[q] = 0; net[q] = Math.max(net[q], 1e-9); }
                struck[o] = hits[o] = 0;
            }
            hit[i] &= wash != null;
        }
        if (wash != null) { adds(looks, h, net, got, top); wash.moves(h); return gone; }
        adds(looks, h, net, came, peaks);
        // a push counts only while the wall moves under it: what has been stopped by what holds it stands as bent as it is, and the next push that is more than it bears begins anew
        for (int q = 0; q < looks; q++) if (peaks[q] >= 300) {
            int o = list[q], i = o / 6;
            if (gives[i]) continue;
            if (holds[o] == 0) holds[o] = holds(o);
            if (moves[o] > 0) moves[o] += (net[q] - holds[o]) * h;
            else if (net[q] > holds[o]) {
                if (top[q] >= 300) { t.bends(s.x[i], s.y[i], s.z[i], Break.strain(plate(o).press(top[q], got[q]))); for (int k = 0; k < 6; k++) plates[6 * i + k] = null; }
                got[q] = top[q] = next[q] = bore[o] = under[o] = 0;
                moves[o] = (net[q] - holds[o]) * h;
            }
        }
        // what sucks it takes back what has pressed it, never below rest: else a wall goes by how long a room rings
        adds(looks, h, net, got, top);
        nears(looks, net, got, top, next, due);
        for (int q = 0; q < looks; q++) {
            // far from its limit it is asked again when it has had a tenth more; near it at every step, for the moment it goes lets the air out
            if (!(due[q] >= 0)) continue;
            int i = list[q] / 6, sides = 0;
            double flies = 0;
            for (; q < looks && list[q] / 6 == i; q++) {
                int o = list[q];
                // what it has borne it bears again: a room that rings brings the same push many times
                if (!(due[q] >= 0) || net[q] <= 0 || got[q] <= bore[o] && top[q] == under[o]) continue;
                bore[o] = got[q]; under[o] = top[q];
                long a = plate(o).press(top[q], got[q]);
                if (Break.breaks(a)) { flies = Math.max(flies, Break.speed(a)); sides |= 1 << o - 6 * i; }
                else next[q] = Break.strain(a) < .4 ? 1.1 * got[q] : 0;
            }
            q--;
            if (sides != 0) { gives[i] = true; pace[i] = flies; flew[i] = sides; }
        }
        return gone;
    }
    private static void adds(int n, double h, double[] net, double[] got, double[] top) { for (int q = 0; q < n; q++) { got[q] = Math.max(0, got[q] + net[q] * h); top[q] = Math.max(top[q], net[q]); } }
    private static void nears(int n, double[] net, double[] got, double[] top, double[] next, double[] due) { for (int q = 0; q < n; q++) due[q] = Math.min(Math.min(top[q] - 300, got[q] - next[q]), net[q]); }

    private Break.Plate plate(int o) { int i = o / 6; if (plates[o] == null) plates[o] = Break.plate(t, s.x[i], s.y[i], s.z[i], o - 6 * i ^ 1); return plates[o]; }
    /** What a block bears at that face however long it is pressed, Pa. */
    private double holds(int o) {
        double lo = 1, hi = 1e9;
        while (hi > 1.01 * lo) { double m = Math.sqrt(lo * hi); if (Break.breaks(plate(o).press(m, 1e9))) hi = m; else lo = m; }
        return hi;
    }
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
                if (q >= 0 && !s.ground[q]) { int o = 6 * q + (f.way ^ 1); hit[q] = true; landed = false; struck[o] += Math.rint(f.blow); hits[o] = Math.max(hits[o], Math.rint(f.peak)); }
                ends = true;
                break;
            }
            f.clear = far;
            if (ends) l.remove();
        }
    }
    /** What still flies gets where it would, for nothing else is to be waited for. @return whether nothing is struck by it */
    private boolean lands() { landed = true; if (!flights.isEmpty()) strikes(now + 2 * FALLS); return landed; }
    private boolean landed;
    /** s in which a thing falls a metre. */
    private static final double FALLS = Math.sqrt(2 / 9.81);
    /** A wall gives way to that side at that speed, m/s. */
    void gives(int i, int k, double speed) { pace[i] = gives[i] ? Math.max(pace[i], speed) : speed; gives[i] = true; flew[i] |= 1 << k; }
    boolean struck(int i) { return hit[i]; }
    /** N s that something has brought to that face since it was last asked. */
    double thrown(int o) { double v = struck[o]; if (v > 0) { struck[o] = hits[o] = 0; } return v; }
    /** Whether the push has taken that block. */
    boolean gone(int i) { return gives[i] || broken[i]; }
    /** What the walls are asked among is without it from now on. */
    void goes(int i) { ((Near) t).empty(s.x[i], s.y[i], s.z[i]); }
    /** All are calm: it is over. */
    void close() { over = true; if (end == 0) ends(); }
    /** The moment of play it has come to, s. */
    double now() { return now; }

    private void ends() {
        int n = s.n;
        end = now;
        tells();
        if (air != null) { steps = air.steps; rounds = air.again; rounds2 = 0; }
        for (int i = 0; i < n; i++) if (gives[i] && !broken[i]) { broken[i] = true; when[i] = lastWent = end; }
        if (air != null) { after = air.energy(); }
        if (wash == null) for (int i = 0; i < n; i++) for (int k = 0; k < 6; k++) if (all[6 * i + k] > 0 && k / 2 != 1) {
            double m = broken[i] ? most[6 * i + k] : high[6 * i + k], im = broken[i] ? had[6 * i + k] : all[6 * i + k];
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
    static double swing(double now) { return SWING * Math.clamp(now * SHARE, FIRST, RINGS); }
    static double SWING = Double.parseDouble(System.getProperty("swing", ".05"));
    static double SHARE = Double.parseDouble(System.getProperty("share", ".01")), FIRST = Double.parseDouble(System.getProperty("first", "1e-4"));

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
            till = new Road(w).to(wide) + Math.E * w.impulse(wide) / w.peak(wide);
            int from = full ? -wide : -3;
            r = new Air((a, b, c) -> b < 0, from, -1, from, wide + 1, high + 1, wide + 1);
            if (!full) r.mirrored();
            r.sleeps();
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
                r.carries = now < BURNS; r.tau = swing(now); r.on(h);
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
            // it has been worked as far as now or to its end: past the last step it has rested
            if (k >= w.n - 1) return 0;
            double t = (now - w.whens[k]) / (w.whens[k + 1] - w.whens[k]);
            return w.at[k][node] * (1 - t) + w.at[k + 1][node] * t;
        }
        /** Pressure at that step by place; none once it has rested. */
        float[] at(int step) { Steps w = worked; return step < w.n ? w.at[step] : has(step, -1) ? worked.at[step] : rest; }
    }

    /** For trials: what presses on each face, and the gas's share in it. */
    interface Tap { void at(double now, double h, int face, double p, double gas); }
    static final ThreadLocal<Tap> TAP = new ThreadLocal<>();
    /** How far round a charge the land is looked at for its height, m (est.; 2 and 5 give the same). */
    static final int ROUND = 3;
    /** To a wave from without water is as hard as rock. What a charge in the water does is another law: to that the water is open, as it was. */
    private static boolean water(Stuff s) { return !s.solid() && s.density() > 500; }
    private final boolean wet;
    /** Soil, rock or water three wide or more at its height: {@link Stand} says it so too. Narrower it is a wall or a curtain: soil is asked as what it is made of, water is none. */
    private boolean wide(int x, int y, int z) {
        for (int k = 0; k < 9; k++) {
            // the square round it first: nearly always that
            int o = k == 0 ? 4 : k == 4 ? 0 : k, a = x + o / 3 - 1, b = z + o % 3 - 1;
            boolean all = true;
            for (int i = 0; i < 9 && all; i++) all = raw(a + i / 3 - 1, y, b + i % 3 - 1);
            if (all) return true;
        }
        return false;
    }
    private boolean raw(int x, int y, int z) { if (y < 0) return true; Stuff q = t.at(x, y, z); return q.natural() || !wet && water(q); }

    /** The land as it lies: soil, rock and water that are no part of the building. */
    private final class Lie {
        final int reach, floor, high;
        final int[] tops;
        private final int roof;
        Lie(int reach, int roof) {
            this.reach = reach;
            this.roof = roof;
            tops = new int[(2 * reach + 3) * (2 * reach + 3)];
            int lo = c[1], hi = roof;
            for (int i = 0; i < s.n; i++) if (!s.ground[i]) lo = Math.min(lo, s.y[i]);
            for (int a = -reach - 1, k = 0; a <= reach + 1; a++) for (int b = -reach - 1; b <= reach + 1; b++, k++) {
                int y = Math.max(roof, c[1] + reach), least = Math.max(-1, c[1] - reach);
                while (y > least) { Stuff q = t.at(c[0] + a, y, c[2] + b); if (q.solid() || !wet && water(q)) break; y--; }
                tops[k] = y;
                lo = Math.min(lo, y + 1);
                hi = Math.max(hi, y);
            }
            floor = lo; high = hi;
        }
        boolean is(int x, int y, int z) { if (y < 0) return true; int i = s.at(x, y, z); return i >= 0 ? s.ground[i] : raw(x, y, z) && wide(x, y, z); }
        int top(int x, int z) { int a = x - c[0] + reach + 1, b = z - c[2] + reach + 1; return a < 0 || b < 0 || a > 2 * reach + 2 || b > 2 * reach + 2 ? c[1] - 1 : tops[a * (2 * reach + 3) + b]; }
        OneFront.Land front() {
            return new OneFront.Land() {
                public Stuff at(int x, int y, int z) { x += c[0]; y += c[1]; z += c[2]; return is(x, y, z) ? ROCK : t.at(x, y, z); }
                public int top(int x, int z) { x += c[0]; z += c[2]; return (with == null ? Lie.this.top(x, z) : Math.max(Lie.this.top(x, z), with.top(x, z))) - c[1]; }
                public int low() { return floor - 4 - c[1]; }
                public OneFront.Land wider(int more) { return more <= reach ? this : new Lie(more, roof).front(); }
                public int high() { return (with == null ? high : Math.max(high, with.high())) + 1 - c[1]; }
            };
        }
        /** Land as it bears a cloud of gas: a lid over a cellar too, though it can fall. */
        private boolean near(int x, int y, int z) { return raw(x, y, z) && wide(x, y, z); }
        /** The lowest the air is worked: as far under house and charge as beside them, or where all is land. */
        int floor(int x0, int z0, int x1, int z1, int edge) {
            int h = c[1];
            for (int i = 0; i < s.n; i++) if (!s.ground[i]) h = Math.min(h, s.y[i]);
            for (int y = h - 1 - edge; y < h; y++) for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) if (!Blown.this.solid(x, y, z)) return y - 1;
            return h - 1;
        }
        /**
         * How high over a plain the charge would have as much land as near: each column round it by 1 / (its height over that land + 1/2), land higher than the charge as much over as land lower is under, the mean of that read back.
         * On a plain its height; on an even slope none; one shaft under it is one column of many. In whole blocks: a strike on a hill then needs one plain, and finds one worked before as often as on the plain.
         */
        int height() {
            double sum = 0;
            int many = 0;
            for (int a = -ROUND; a <= ROUND; a++) for (int b = -ROUND; b <= ROUND; b++) if (a * a + b * b <= ROUND * ROUND) {
                int d = 0;
                if (near(c[0] + a, c[1], c[2] + b)) { while (d < 16 && near(c[0] + a, c[1] + d, c[2] + b)) d++; sum += 4 - 1 / (d + .5); }
                else { while (!near(c[0] + a, c[1] - 1 - d, c[2] + b)) d++; sum += 1 / (d + .5); }
                many++;
            }
            return (int) Math.max(0, Math.rint(Math.rint((many / sum - .5) * 1e6) / 1e6));
        }
    }
    private static final Stuff ROCK = Stuff.of(ua.zentix.base.api.Material.FIRM, 1);

    /** The lowest block of the building. */
    private int base() { int y = c[1]; for (int i = 0; i < s.n; i++) if (!s.ground[i]) y = Math.min(y, s.y[i]); return y; }

    /**
     * What of the charge's gas the front has in it already, at the faces of a house on any land: that of the charge on a plain, as far off and as high over the charge, by the share of the front that comes there. A place lower than the plain
     * lies on it, as far from the charge. Past what was worked it goes on as a ball does: later by the way at the speed of sound, weaker by the distance.
     */
    private final class Plain {
        final Bare of;
        /** Of each face: the four places round it and their weights; past the ball one place, how much is left and how much later. */
        final int[] at = new int[24 * s.n];
        final float[] by = new float[at.length];
        final double[] fades = new double[6 * s.n], tardy = new double[6 * s.n];
        Plain() {
            int up = lie.height();
            of = with != null ? with.bare(kg, up, fine) : Bare.of(kg, up, fine);
            for (int i = 0; i < s.n; i++) if (!s.ground[i]) for (int k = 0; k < 6; k++) {
                int dy = s.y[i] + D[k][1] - c[1], y = dy + up, o = 6 * i + k;
                int sx = s.x[i] + D[k][0] < c[0] ? -1 : 1, sz = s.z[i] + D[k][2] < c[2] ? -1 : 1;
                double ax = Math.abs(s.x[i] + D[k][0] - c[0]), az = Math.abs(s.z[i] + D[k][2] - c[2]);
                if (y < 0) {
                    double flat = ax * ax + az * az, on = Math.sqrt(Math.max(0, flat + dy * dy - up * up));
                    if (flat == 0) ax = on; else { ax *= on / Math.sqrt(flat); az *= on / Math.sqrt(flat); }
                    y = 0;
                }
                int x0 = (int) ax, z0 = (int) az;
                boolean past = false;
                for (int j = 0; j < 4; j++) {
                    double g = ((j & 1) == 0 ? 1 - ax + x0 : ax - x0) * ((j & 2) == 0 ? 1 - az + z0 : az - z0);
                    if (g <= 0) continue;
                    int a = of.at(sx * (x0 + (j & 1)), y, sz * (z0 + (j >> 1)));
                    past |= a < 0;
                    at[4 * o + j] = a; by[4 * o + j] = (float) g;
                }
                if (!past) continue;
                double b = of.within(sx * (int) Math.rint(ax), y - up, sz * (int) Math.rint(az));
                fades[o] = b; tardy[o] = Math.sqrt(ax * ax + (double) (y - up) * (y - up) + az * az) * (1 - b) / Air.SOUND;
                at[4 * o] = of.at(sx * (int) Math.rint(ax * b), (int) Math.rint((y - up) * b) + up, sz * (int) Math.rint(az * b));
            }
        }
        /** Takes it off at many faces; once a step for all: for a land that moves it is worked each time it is asked. */
        void takes(int n, int[] faces, double[] from) {
            float[] free = null;
            for (int q = 0; q < n; q++) {
                int o = faces[q];
                if (part[o] == 0) continue;
                if (fades[o] > 0) { from[q] -= part[o] * (fades[o] * of.then(now - tardy[o], at[4 * o])); continue; }
                if (free == null) free = of.at(step);
                double v = 0;
                for (int j = 4 * o; j < 4 * o + 4; j++) if (by[j] > 0) v += by[j] * (double) free[at[j]];
                from[q] -= part[o] * v;
            }
        }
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
    static final class Near implements Cells {
        private final Cells world;
        private final int x0, y0, z0, w, h, d;
        private final Stuff[] what;
        Near(Cells world, int x0, int y0, int z0, int x1, int y1, int z1) {
            this.world = world; this.x0 = x0; this.y0 = y0; this.z0 = z0; w = x1 - x0 + 1; h = y1 - y0 + 1; d = z1 - z0 + 1;
            what = new Stuff[w * h * d];
            for (int y = 0, i = 0; y < h; y++) for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) what[i++] = world.at(x + x0, y + y0, z + z0);
        }
        private double[] bent;
        void bends(int x, int y, int z, double v) { if (bent == null) bent = new double[w * h * d]; int i = ((y - y0) * w + x - x0) * d + z - z0; bent[i] = Math.max(bent[i], v); }
        private int[] hole;
        void empty(int x, int y, int z) { int a = x - x0, b = y - y0, e = z - z0; if (a < 0 || b < 0 || e < 0 || a >= w || b >= h || e >= d) hole = new int[]{x, y, z}; else what[(b * w + a) * d + e] = Stuff.AIR; }
        private Stuff far(int x, int y, int z) { return hole != null && x == hole[0] && y == hole[1] && z == hole[2] ? Stuff.AIR : world.at(x, y, z); }
        @Override public Stuff at(int x, int y, int z) { int a = x - x0, b = y - y0, e = z - z0; return a < 0 || b < 0 || e < 0 || a >= w || b >= h || e >= d ? far(x, y, z) : what[(b * w + a) * d + e]; }
        @Override public double strain(int x, int y, int z) { int a = x - x0, b = y - y0, e = z - z0; double v = world.strain(x, y, z); return bent == null || a < 0 || b < 0 || e < 0 || a >= w || b >= h || e >= d ? v : Math.max(v, bent[(b * w + a) * d + e]); }
        @Override public boolean loosened(int x, int y, int z) { return world.loosened(x, y, z); }
        @Override public boolean gone(int x, int y, int z) { return world.gone(x, y, z); }
    }

    /** What burns on after the burst takes as long as its gas needs to find air: a wave four and a half times across some 8 m (after Oswald 2018; est.). Measured along lines through the charge, one log before the door changed it. */
    static final double BURNS = .08;
    /**
     * The air is worked by large cells ({@link Rooms}) from when a wave could have run so many times over the free way in the building, from wall to wall, and if the charge is outside since its front has gone over the last of it: by then it has been thrown back from everything there is and what is left swings as large
     * cells can. In a hall that takes as much longer as the hall is long; a wave along it is sharp as long as it is loud. It goes finer with the step.
     */
    static double HAND = Double.parseDouble(System.getProperty("hand", "3.5"));
    private double hand;
    /** And never sooner than this, s: from here on by T2's lines the large cells move no more than the metre grid kept to the end; at .08 half the step moves 5.3 % of the charge for 2.9. */
    static double SOON = Double.parseDouble(System.getProperty("soon", ".16"));
    /** comes: s until the last of it has come, for a charge outside; 0 for one within. */
    static double hand(double comes, double longest) { return comes + Math.max(SOON, HAND * longest / Air.SOUND); }
    /** The building's lowest corner, and past its highest. */
    private final int[][] house;
    /** How far the air of the building goes free from wall to wall, along x, up or along z, whichever is the longest: for each block of it the run it lies in, and of these the mean, so a line through a door is no hall. */
    private double longest(int[][] house) {
        double most = 1;
        for (int k = 0; k < 3; k++) {
            int p = (k + 1) % 3, q = (k + 2) % 3;
            double runs = 0, blocks = 0;
            int[] c = new int[3];
            for (c[p] = house[0][p]; c[p] < house[1][p]; c[p]++) for (c[q] = house[0][q]; c[q] < house[1][q]; c[q]++) {
                int from = Integer.MIN_VALUE;
                for (c[k] = house[0][k] - (k == 1 ? 1 : 0); c[k] < house[1][k]; c[k]++) if (solid(c[0], c[1], c[2])) { double run = from > Integer.MIN_VALUE ? c[k] - from - 1 : 0; runs += run * run; blocks += run; from = c[k]; }
            }
            if (blocks > 0) most = Math.max(most, runs / blocks);
        }
        return most;
    }
    /** In units of a charge's own size, m / kg^(1/3): past this from all that is asked the gas is not worked. At 4 a fence post that came nearer than the house turned it on for the house too. */
    static final boolean RIM = !Boolean.getBoolean("still");
    static double EDGE = Double.parseDouble(System.getProperty("edge", "0"));
    /** How large a ball of bare ground is worked, in the same units; past it its gas goes on as a ball does ({@link Bare#within}). At 3, 4 and 5 the same ruins, at 2 no longer (Balls); its price goes with the cube. */
    static double REACH = Double.parseDouble(System.getProperty("reach", "3"));
    /** So many times what the front brings a house holds in every wall when its gas is left out. In 855 runs the gas changed the answer of none that held more than 2.3 times (Sure); a house with panes seldom holds that much, and there it is worked. */
    /** So many times what the front brings a house holds in every wall when its gas is left out, and as many times more as the charge is shut in ({@link #room}). Of a thousand houses whose answer the gas changed none held more than 3.2 times (Sure). */
    static double SURE = Double.parseDouble(System.getProperty("sure", "5"));
    static final double NEAR = Double.parseDouble(System.getProperty("near", "16"));
    static double sq(int v, int lo, int hi) { double d = Math.max(0, Math.max(lo - v, v - hi)); return d * d; }
    private static double whole(double v, double of) { return Math.rint(v * of) / of; }
    /** To the air: what covers less than half of its face, a fence or a rail, shuts nothing in. */
    private boolean solid(int x, int y, int z) { if (y < 0) return true; int i = s.at(x, y, z); if (i < 0) { Stuff q = t.at(x, y, z); return q.solid() || !wet && water(q) && wide(x, y, z); } return !broken[i] && s.stuff[i].solid() && s.stuff[i].cover() >= .5; }
    /** Where a block was there is air now: it has no faces, and those beside it that looked at it look into the open. */
    private void opens(int i, int[] node, Air air) {
        if (air != null) air.opens(s.x[i], s.y[i], s.z[i]);
        for (int k = 0; k < 6; k++) {
            node[6 * i + k] = -2;
            int q = s.at(s.x[i] + D[k][0], s.y[i] + D[k][1], s.z[i] + D[k][2]);
            if (q >= 0 && !broken[q] && !s.ground[q]) node[6 * q + (k ^ 1)] = air == null ? -1 : air.at(s.x[i], s.y[i], s.z[i]);
        }
    }
    /** What the faces have had so far goes back from the order of the list to the order of the blocks. */
    private void tells() { for (int q = 0; q < looks; q++) { int o = list[q]; had[o] = got[q]; most[o] = top[q]; asked[o] = next[q]; all[o] = came[q]; high[o] = peaks[q]; } }
    /** The faces that look into air, in the order of the blocks. */
    private void lists() {
        tells();
        looks = walls = 0;
        for (int i = 0, o = 0; i < s.n; i++) {
            int first = looks;
            for (int k = 0; k < 6; k++, o++) if (node[o] != -2) { list[looks] = o; mate[looks] = (k & 1) == 1 && node[o - 1] != -2 ? looks - 1 : -1; if (mate[looks] >= 0) mate[looks - 1] = looks; looks++; }
            if (looks > first) wall[walls++] = first;
        }
        wall[walls] = looks;
        for (int q = 0; q < looks; q++) { int o = list[q]; if (mate[q] < 0) mate[q] = looks; got[q] = had[o]; top[q] = most[o]; next[q] = asked[o]; came[q] = all[o]; peaks[q] = high[o]; from[q] = comes[o]; to[q] = ends[o]; place[q] = node[o]; }
    }
    private void faces(int[] node, Air air) { for (int i = 0; i < s.n; i++) for (int k = 0; k < 6; k++) { int x = s.x[i] + D[k][0], y = s.y[i] + D[k][1], z = s.z[i] + D[k][2]; node[6 * i + k] = broken[i] || s.ground[i] || solid(x, y, z) ? -2 : air == null ? -1 : air.at(x, y, z); } }
/** When the front comes to a distance: the way walked once, by tenths of a metre, and asked for every face. */
    static final class Road {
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
    static Blown begin(Cells world, List<int[]> blocks, int x, int y, int z, double kg) { return begin(world, stand(world, blocks), new int[]{x, y, z}, kg, 1); }
    /** Of a charge farther off than its gas goes only the wave comes ({@link Wash}); where every wall holds many times what the front brings, the front alone is enough. */
    static Blown begin(Cells world, Stand s, int[] c, double kg, double fine) {
        int[] lo = {Integer.MAX_VALUE, 0, Integer.MAX_VALUE}, hi = {Integer.MIN_VALUE, 0, Integer.MIN_VALUE};
        for (int i = 0; i < s.n; i++) if (!s.ground[i]) {
            lo[0] = Math.min(lo[0], s.x[i]); lo[2] = Math.min(lo[2], s.z[i]);
            hi[0] = Math.max(hi[0], s.x[i]); hi[1] = Math.max(hi[1], s.y[i]); hi[2] = Math.max(hi[2], s.z[i]);
        }
        double d = lo[0] > hi[0] ? 0 : Math.sqrt(sq(c[0], lo[0], hi[0]) + sq(c[2], lo[2], hi[2]) + sq(c[1], 0, hi[1]));
        if (d <= LINK * Math.cbrt(kg) || d <= Wash.EDGE + 1) return new Blown(world, s, c, kg, fine, false);
        Blown f = new Blown(world, s, c, kg, 0, false);
        if (f.holds(SURE)) return new Blown(world, s, c, kg, fine, false);
        return wave(world, s, c, kg, fine, f);
    }
    static Blown wave(Cells world, Stand s, int[] c, double kg, double fine) { return wave(world, s, c, kg, fine, new Blown(world, s, c, kg, 0, false)); }
    /** The wave alone of a charge, {@code f}: its front as it comes to each face. */
    private static Blown wave(Cells world, Stand s, int[] c, double kg, double fine, Blown f) {
        OneFront.Wave w = OneFront.Wave.tnt(kg);
        return new Blown(world, s, new Wash(c, new Wash.Curve() {
            @Override public double peak(double r) { return w.peak(r); }
            @Override public double push(double r) { return w.impulse(r); }
        }, (i, k) -> { int o = 6 * i + k; return f.part[o] == 0 ? null : new Wash.Brings(f.peak[o], f.lasts[o], f.comes[o], f.part[o]); }, true), fine, false);
    }
    /** m / kg^(1/3): so far the gas of a charge goes on bare ground until it presses no more than the air does (15 MJ/kg at 1 atm: 59 m³ a kg, a half ball). Past it there is only its wave. */
    static final double LINK = Double.parseDouble(System.getProperty("link", "3"));
    /**
     * Of what the worked air has over the open's, the share that counts with a house so many sizes off. The wave that gas sends out on this grid has 1.7 to 3 times the push that was measured, so what a house throws back of it is as much too strong: with
     * 1250 kg at 32 m it took 145 blocks of boards, the measured front alone 98, the wave alone 112. In half of its reach the gas itself comes to the house and counts whole (est.), at its end nothing of it does, and there the wave takes over.
     */
    static double adds(double sizes) { return Math.clamp(2 - 2 * sizes / LINK, 0, 1); }
    /** By block. */
    private double[] adds;
    static double most(double[] v) { double m = 0; for (double d : v) m = Math.max(m, d); return m; }
    /** Which house each block is of: what touches, and what stands within another's walls is that one's. So each is asked by its own way to the charge, whoever is asked along with it. */
    record Houses(int[] of, List<int[]> box) {
        /** Of each block, by the nearest place of its house; {@code open}: how much of the room its gas asks for the charge has. */
        double[] adds(int x, int y, int z, double kg, double open) {
            double[] by = new double[box.size()], v = new double[of.length];
            for (int h = 0; h < by.length; h++) { int[] b = box.get(h); by[h] = Blown.adds(Math.sqrt(sq(x, b[0], b[3]) + sq(z, b[2], b[5]) + sq(y, b[1], b[4])) * Math.cbrt(Math.max(1e-3, open) / kg)); }
            for (int i = 0; i < v.length; i++) v[i] = of[i] < 0 ? 0 : by[of[i]];
            return v;
        }
    }
    static Houses houses(Stand s) {
        int[] of = new int[s.n], q = new int[s.n];
        Arrays.fill(of, -1);
        List<int[]> box = new ArrayList<>();
        for (int i = 0; i < s.n; i++) if (of[i] < 0 && !s.ground[i]) {
            int t = 1;
            int[] b = {s.x[i], s.y[i], s.z[i], s.x[i], s.y[i], s.z[i]};
            q[0] = i; of[i] = box.size();
            for (int k = 0; k < t; k++) {
                int a = q[k];
                b[0] = Math.min(b[0], s.x[a]); b[1] = Math.min(b[1], s.y[a]); b[2] = Math.min(b[2], s.z[a]); b[3] = Math.max(b[3], s.x[a]); b[4] = Math.max(b[4], s.y[a]); b[5] = Math.max(b[5], s.z[a]);
                for (int o = 0; o < 27; o++) { int j = s.at(s.x[a] + o / 9 - 1, s.y[a] + o / 3 % 3 - 1, s.z[a] + o % 3 - 1); if (j >= 0 && of[j] < 0 && !s.ground[j]) { of[j] = of[i]; q[t++] = j; } }
            }
            // down to the land under it: the charge lies there as often as in it
            b[1] = Math.min(b[1], 0);
            box.add(b);
        }
        int[] as = new int[box.size()];
        for (int h = 0; h < as.length; h++) as[h] = h;
        for (boolean on = true; on; ) {
            on = false;
            for (int g = 0; g < as.length; g++) if (as[g] == g) for (int h = g + 1; h < as.length; h++) if (as[h] == h) {
                int[] a = box.get(g), b = box.get(h);
                if (a[0] > b[3] || b[0] > a[3] || a[1] > b[4] || b[1] > a[4] || a[2] > b[5] || b[2] > a[5]) continue;
                for (int k = 0; k < 6; k++) a[k] = k < 3 ? Math.min(a[k], b[k]) : Math.max(a[k], b[k]);
                for (int k = 0; k < as.length; k++) if (as[k] == h) as[k] = g;
                on = true;
            }
        }
        for (int i = 0; i < of.length; i++) if (of[i] >= 0) of[i] = as[of[i]];
        return new Houses(of, box);
    }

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

    /** Its push is over: what then falls. */
    void lost() {
        if (!over) throw new IllegalStateException("asked at " + now + " s, before it was over");
        if (wash == null) s.blow(broken, px, pz); else {
            s.blow(broken, wash.pushes());
            for (int was = -1; was != s.lost(); ) { was = s.lost(); s.blow(new boolean[s.n], wash.wind()); }
        }
    }
    List<Gone> answer() {
        lost();
        air = null; plain = null;
        double[] when = falls();
        List<Gone> l = new ArrayList<>();
        for (int i = 0; i < s.n; i++) if (!s.here[i]) l.add(new Gone(s.x[i], s.y[i], s.z[i], when[i], !broken[i]));
        l.sort(Comparator.comparingDouble(Gone::when));
        return l;
    }
}
