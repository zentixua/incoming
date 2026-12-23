package ua.zentix.blast.law;

import it.unimi.dsi.fastutil.doubles.DoubleArrayList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2DoubleRBTreeMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.Arrays;
import ua.zentix.destruction.law.Break;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Removals;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.destruction.law.Stuff.Form;

/**
 * Gases of a charge under a roof: the hot products fill the space and press on all of it until they have left through its openings
 * (UFC 3-340-02, 2008, fig. 2-152, power fit within 30 %, never above the energy the gases hold). A space is the covered air joined to
 * the charge; where it meets open sky it vents. A charge in a doorway, or on a roof it breaks through, gives the space the share of its gases
 * that goes that way. Nothing here knows what a room is: a cave, a tunnel and a barn come out by themselves.
 * <p>
 * Where the air narrows, a doorway, a hatch, a hole, one space ends and the next begins: the gases go through by its area, thinner every time,
 * while each space loses its own to the open. A wall feels the difference of what stands on its two sides.
 */
public final class Room {
    /** Heat of TNT with its afterburning in the room's air, J/kg (Cooper 1996), and air's γ - 1. */
    private static final double HEAT = 15e6, G1 = .4;
    /** Discharge through an opening, and the speed of the gases in it, m/s (est.). */
    private static final double DISCHARGE = .6, OUT = 340;
    /** Cells looked at, the nearest; what is further the gases leave for as for the open. */
    private static final int LARGEST = 6000;
    /** Thinner gases break nothing, kg/m³. */
    private static final double THINNEST = .002;
    /** How high a roof is looked for, blocks. */
    private static final int ROOF = 24;
    /** Times walls give way, one after another. */
    private static final int TURNS = 8;
    /** Widest narrow place, blocks: twice as wide beyond it, another space begins. */
    private static final int NARROW = 3;
    /** Blocks of air that are only the way between two spaces: the thickness of a wall. */
    private static final int PASSAGE = 8;
    /** Steps in time the gases are followed by, the first, s, and how each next one grows: twenty seconds in all. */
    private static final int STEPS = 80;
    private static final double FIRST = .001, GROWS = 1.1;

    /** How far the gases spread before anything steers them, m for the cube root of the kilograms, and at least (est.). */
    private static final double SPREAD = .5, SPREAD_LEAST = 1.5;
    /** How long the gases stay dense round a charge in the open, s for the cube root of the kilograms (est.: a fireball stops growing about then). */
    private static final double STAY = .003;
    /** Ways they are followed. */
    private static final int WAYS = 48;
    private static final double[][] WAY = ways();

    /** Share of the charge's gases that went into the space. */
    public double share;
    public double volume, pressure, seconds;
    private final LongOpenHashSet gone = new LongOpenHashSet(), seen = new LongOpenHashSet();
    /** What the charge or its wave broke, and the share of the gases it lets by. */
    private final Long2DoubleOpenHashMap way = new Long2DoubleOpenHashMap();
    /** The covered air: a cell's number, and the cells by it. */
    private final Long2IntOpenHashMap in = new Long2IntOpenHashMap();
    private final LongArrayList air = new LongArrayList(), walls = new LongArrayList();
    /** Cells that touch the open, once for each such face. */
    private final IntArrayList leaks = new IntArrayList();
    /** Gas in each cell, kg of charge. */
    private double[] gas = new double[64];
    private Spaces spaces;
    private Cells cells;

    void clear() {
        share = volume = pressure = seconds = 0;
    }

    public static double pressure(double kg, double volume) {
        double thick = kg / volume;
        return Math.min(2.25e6 * Math.pow(thick, .72), G1 * HEAT * thick);
    }

    /**
     * @param hole what the charge broke where it lies; if it is through, the gases go in by it
     * @param wave speed the wave gave each block it broke, by {@link #key}: such a wall is still in place when the gases press on it and
     *             opens as it flies off
     */
    public void run(Cells world, double x, double y, double z, double kg, Removals hole, Long2DoubleOpenHashMap wave, Wave.Broken out) {
        try {
            press(world, x, y, z, kg, hole, wave, out);
        } finally {
            // the world it was is not held until the next blast
            cells = null;
            spaces = null;
        }
    }

    private void press(Cells world, double x, double y, double z, double kg, Removals hole, Long2DoubleOpenHashMap wave, Wave.Broken out) {
        clear();
        in.clear();
        in.defaultReturnValue(-1);
        air.clear();
        gone.clear();
        seen.clear();
        walls.clear();
        leaks.clear();
        cells = Worn.of((a, b, c) -> gone.contains(key(a, b, c)) ? Stuff.AIR : world.at(a, b, c), world);
        int sx = Charge.floor(x), sy = Charge.floor(y), sz = Charge.floor(z);
        if (world.at(sx, sy, sz).solid() && !world.at(sx, sy + 1, sz).solid()) sy++;
        // blocks of a hole fly in with the gases: they stop none, but the roof they were still stands and opens as they fly off, like what the wave broke
        way.clear();
        for (var w : wave.long2DoubleEntrySet()) way.put(w.getLongKey(), opens(w.getDoubleValue(), world.at(x(w.getLongKey()), y(w.getLongKey()), z(w.getLongKey())), kg));
        if (hole.through > 0) {
            double by = hole.through * opens(world, hole, kg);
            for (int i = 0; i < hole.size; i++) if (!hole.crater[i]) way.put(key(hole.x[i], hole.y[i], hole.z[i]), by);
        } else for (int i = 0; i < hole.size; i++) way.remove(key(hole.x[i], hole.y[i], hole.z[i]));
        LongArrayList from = new LongArrayList();
        DoubleArrayList shares = new DoubleArrayList();
        spread(x, sy == Charge.floor(y) ? y : sy + .05, z, kg, from, shares);
        for (int i = 0; i < shares.size(); i++) share += shares.getDouble(i);
        share = Math.min(1, share);
        int most = (int) Math.min(LARGEST, kg * share / THINNEST);
        if (from.isEmpty() || most < 1) return;
        for (int i = 0; i < from.size(); i++) enter(from.getLong(i));
        fill(0, most);
        Arrays.fill(gas, 0, air.size(), 0);
        spaces = new Spaces(wave);
        // in the space where it is it fills all of it before it goes on
        for (int i = 0; i < from.size(); i++) spaces.kg[spaces.of[in.get(from.getLong(i))]] += kg * shares.getDouble(i);
        double when = 0;
        for (int turn = 0; turn < TURNS; turn++) {
            spaces.follow();
            if (turn == 0) {
                int s = 0;
                for (int i = 1; i < spaces.n; i++) if (spaces.kg[i] > spaces.kg[s]) s = i;
                volume = spaces.volume[s];
                pressure = spaces.top[s];
                seconds = spaces.lasts[s];
            }
            LongArrayList broken = new LongArrayList();
            DoubleArrayList at = new DoubleArrayList(), speed = new DoubleArrayList();
            IntArrayList along = new IntArrayList();
            double first = Double.MAX_VALUE, evens = 0;
            for (int i = 0; i < walls.size(); i++) {
                long w = walls.getLong(i);
                Load l = null;
                int axis = 0;
                for (int s = 0; s < 6; s += 2) {
                    int a = side(w, s), b = side(w, s + 1);
                    if (a == b) continue;
                    Load now = spaces.load(a, b);
                    if (l == null || now.impulse > l.impulse) {
                        l = now;
                        axis = s;
                    }
                }
                if (l == null || l.peak <= 0) continue;
                int bx = x(w), by = y(w), bz = z(w);
                // the gases press still: a load on the wall, not a wave that meets it
                long a = Break.ask(cells, bx, by, bz, l.peak, l.impulse, 0, 0, 0);
                if (!Break.breaks(a)) {
                    out.held(bx, by, bz, Break.strain(a));
                    continue;
                }
                broken.add(w);
                at.add(l.at);
                // away from the side where there is more; the even number of a pair is the block's further side
                speed.add(Break.speed(a) * (side(w, axis) == l.from ? -1 : 1));
                along.add(axis);
                if (l.at < first) {
                    first = l.at;
                    evens = spaces.evens(l.from);
                }
            }
            if (broken.isEmpty()) return;
            // what gives way later is asked again once this has opened
            LongArrayList now = new LongArrayList();
            double speeds = 0;
            for (int i = 0; i < broken.size(); i++) {
                if (at.getDouble(i) > first + evens) continue;
                long w = broken.getLong(i);
                int axis = along.getInt(i);
                double v = speed.getDouble(i);
                now.add(w);
                speeds += Math.abs(v);
                out.at(x(w), y(w), z(w), when + at.getDouble(i), DX[axis] * v, DY[axis] * v, DZ[axis] * v);
            }
            // the next space is open once the wall has flown its own thickness; until then the gases leave as before
            double opens = first + now.size() / Math.max(1e-3, speeds);
            when += opens;
            spaces.pass(opens);
            gone.addAll(now);
            walls.removeAll(gone);
            int was = air.size();
            for (int i = 0; i < now.size(); i++) {
                long w = now.getLong(i);
                if (covered(x(w), y(w), z(w))) enter(w);
                else for (int s = 0; s < 6; s++) if (in.containsKey(step(w, s))) {
                    leaks.add(in.get(step(w, s)));
                    break;
                }
            }
            fill(was, most);
            Arrays.fill(gas, was, air.size(), 0);
            spaces = new Spaces(wave);
        }
    }

    /** The space on a side of a block, -1: none. */
    private int side(long block, int s) {
        int c = in.get(step(block, s));
        return c < 0 ? -1 : spaces.of[c];
    }

    /** What presses on a wall between two spaces: at most, Pa, in all, Pa·s, when, s, and from which. */
    private record Load(double peak, double impulse, double at, int from) {}

    /** The covered air as spaces with ways between them, and the gases going through. */
    private final class Spaces {
        /** Of each cell. */
        final int[] of = new int[air.size()];
        int n;
        final double[] volume, kg, vent, lasts, top, most;
        /** Ways between spaces, each written for both: from {@code first[i]} to {@code first[i + 1]} those of space i, where they lead and their area, m². */
        private final int[] first, to;
        private final double[] area;
        /** Gas in a space at every step, kg. */
        double[][] course;
        private final Long2ObjectOpenHashMap<Load> loads = new Long2ObjectOpenHashMap<>();

        Spaces(Long2DoubleOpenHashMap wave) {
            int cells = air.size();
            // how far the air goes on through a cell along each axis
            int[][] wide = new int[3][cells];
            for (int a = 0; a < 3; a++) for (int i = 0; i < cells; i++) {
                long c = air.getLong(i);
                if (wide[a][i] > 0) continue;
                // to what stands there, not to where the roof ends
                int run = 1, out = 0;
                long low = c;
                for (long k = step(c, 2 * a + 1); out <= 2 * NARROW && !at(k).solid(); k = step(k, 2 * a + 1)) {
                    out = in.containsKey(k) ? 0 : out + 1;
                    low = k;
                    run++;
                }
                out = 0;
                long high = c;
                for (long k = step(c, 2 * a); out <= 2 * NARROW && !at(k).solid(); k = step(k, 2 * a)) {
                    out = in.containsKey(k) ? 0 : out + 1;
                    high = k;
                    run++;
                }
                for (long k = low; ; k = step(k, 2 * a)) {
                    int o = in.get(k);
                    if (o >= 0) wide[a][o] = run;
                    if (k == high) break;
                }
            }
            Arrays.fill(of, -1);
            int found = 0;
            IntArrayList todo = new IntArrayList(), narrow = new IntArrayList();
            for (int i = 0; i < cells; i++) {
                if (of[i] >= 0) continue;
                of[i] = found;
                todo.add(i);
                while (!todo.isEmpty()) {
                    int c = todo.popInt();
                    for (int s = 0; s < 6; s++) {
                        int o = in.get(step(air.getLong(c), s));
                        if (o < 0) continue;
                        if (narrows(wide, c, o, s / 2)) {
                            if (s % 2 == 0) {
                                narrow.add(c);
                                narrow.add(o);
                            }
                        } else if (of[o] < 0) {
                            of[o] = found;
                            todo.add(o);
                        }
                    }
                }
                found++;
            }
            // a way through a wall is not a space
            double[] size = new double[found];
            for (int c : of) size[c]++;
            int[] into = new int[found];
            for (int i = 0; i < found; i++) into[i] = i;
            Long2DoubleRBTreeMap between = new Long2DoubleRBTreeMap();
            for (int i = 0; i < narrow.size(); i += 2) join(between, of[narrow.getInt(i)], of[narrow.getInt(i + 1)]);
            // it goes to the neighbour it is most open to; the way to the other stays
            int[] best = new int[found];
            double[] widest = new double[found];
            Arrays.fill(best, -1);
            for (var e : between.long2DoubleEntrySet()) {
                int a = (int) (e.getLongKey() >> 32);
                if (e.getDoubleValue() > widest[a]) {
                    widest[a] = e.getDoubleValue();
                    best[a] = (int) e.getLongKey();
                }
            }
            for (int i = 0; i < found; i++) if (size[i] <= PASSAGE && best[i] >= 0) {
                int o = root(into, best[i]);
                if (o != i) into[i] = o;
            }
            int[] number = new int[found];
            Arrays.fill(number, -1);
            for (int i = 0; i < cells; i++) {
                int r = root(into, of[i]);
                if (number[r] < 0) number[r] = n++;
                of[i] = number[r];
            }
            volume = new double[n];
            kg = new double[n];
            vent = new double[n];
            lasts = new double[n];
            top = new double[n];
            most = new double[n];
            between.clear();
            for (int i = 0; i < cells; i++) {
                volume[of[i]]++;
                kg[of[i]] += gas[i];
            }
            for (int i = 0; i < narrow.size(); i += 2) join(between, of[narrow.getInt(i)], of[narrow.getInt(i + 1)]);
            for (int i = 0; i < leaks.size(); i++) vent[of[leaks.getInt(i)]]++;
            DoubleArrayList flying = new DoubleArrayList();
            IntArrayList off = new IntArrayList();
            for (int i = 0; i < walls.size(); i++) {
                long w = walls.getLong(i);
                boolean pane = at(w).form() == Form.PANE;
                double v = pane ? 0 : wave.getOrDefault(w, 0);
                if (!pane && v <= 0) continue;
                int a = -1, b = -1;
                for (int s = 0; s < 6; s++) {
                    int c = in.get(step(w, s));
                    if (c < 0 || of[c] == a) continue;
                    if (a < 0) a = of[c];
                    else b = of[c];
                }
                if (pane) {
                    if (b < 0) vent[a]++;
                    else join(between, a, b);
                } else {
                    off.add(a);
                    flying.add(v);
                }
            }
            first = new int[n + 1];
            to = new int[between.size()];
            area = new double[to.length];
            int e = 0;
            for (var j : between.long2DoubleEntrySet()) {
                first[(int) (j.getLongKey() >> 32) + 1]++;
                to[e] = (int) j.getLongKey();
                area[e++] = j.getDoubleValue();
            }
            for (int i = 0; i < n; i++) first[i + 1] += first[i];
            double[] more = new double[n];
            for (int k = 0; k < 4; k++) {
                for (int i = 0; i < n; i++) {
                    double all = vent[i] + more[i];
                    for (int j = first[i]; j < first[i + 1]; j++) all += area[j];
                    lasts[i] = volume[i] / (DISCHARGE * Math.max(.05, all) * OUT);
                }
                if (k == 3) break;
                Arrays.fill(more, 0);
                for (int i = 0; i < off.size(); i++) more[off.getInt(i)] += Math.min(1, flying.getDouble(i) * lasts[off.getInt(i)] / 2);
            }
            for (int i = 0; i < n; i++) vent[i] = Math.max(.05, vent[i] + more[i]);
        }

        /** One more block of the way between two spaces. */
        private static void join(Long2DoubleRBTreeMap ways, int a, int b) {
            if (a == b) return;
            ways.addTo((long) a << 32 | b, 1);
            ways.addTo((long) b << 32 | a, 1);
        }

        /** Seconds the pressure takes to even out over a space. */
        double evens(int s) {
            return Math.cbrt(volume[s]) / OUT;
        }

        /**
         * Whether one space ends between two cells that touch along an axis: the air there is narrow, and twice as wide on the other side, not only
         * along the line of a doorway there.
         */
        private boolean narrows(int[][] wide, int c, int o, int axis) {
            for (int a = 0; a < 3; a++) {
                if (a == axis) continue;
                boolean on = wide[a][o] > wide[a][c];
                int one = wide[a][on ? c : o], far = on ? o : c;
                if (one > NARROW || wide[a][far] < 2 * one) continue;
                long before = air.getLong(on ? c : o), next = air.getLong(far);
                int s = step(before, 2 * axis) == next ? 2 * axis : 2 * axis + 1, k = 0;
                for (; k < NARROW; k++) {
                    next = step(next, s);
                    int n = in.get(next);
                    if (n < 0) k = NARROW;
                    else if (wide[a][n] < 2 * one) break;
                }
                if (k >= NARROW) return true;
            }
            return false;
        }

        private static int root(int[] to, int i) {
            while (to[i] != i) i = to[i];
            return i;
        }

        void follow() {
            course = new double[STEPS + 1][];
            course[0] = kg.clone();
            double dt = FIRST;
            for (int k = 1; k <= STEPS; k++, dt *= GROWS) course[k] = after(course[k - 1], dt);
            for (int i = 0; i < n; i++) {
                for (double[] c : course) most[i] = Math.max(most[i], c[i]);
                // gone before the pressure has evened out over the space: a porch, a bridge; between the two (est.) it holds a part
                top[i] = pressure(most[i], volume[i]) * Math.clamp(4 * lasts[i] / evens(i) - 3, 0, 1);
            }
        }

        /** Lets the time go on and leaves in every cell what is there then. */
        void pass(double seconds) {
            double[] now = kg;
            for (int k = 0; k < 16; k++) now = after(now, seconds / 16);
            if (gas.length < air.size()) gas = new double[air.size()];
            for (int i = 0; i < of.length; i++) gas[i] = now[of[i]] / volume[of[i]];
        }

        /** By what the end of the step holds: no step is too long. */
        private double[] after(double[] was, double dt) {
            double flow = DISCHARGE * OUT * dt;
            double all = 0;
            for (double v : was) all += v;
            double[] now = was.clone();
            for (int turn = 0; turn < 60; turn++) {
                double changed = 0;
                for (int i = 0; i < n; i++) {
                    double comes = was[i], goes = vent[i];
                    for (int j = first[i]; j < first[i + 1]; j++) {
                        comes += flow * area[j] * now[to[j]] / volume[to[j]];
                        goes += area[j];
                    }
                    double next = comes / (1 + flow * goes / volume[i]);
                    changed = Math.max(changed, Math.abs(next - now[i]));
                    now[i] = next;
                }
                if (changed <= 1e-5 * all) break;
            }
            return now;
        }

        Load load(int a, int b) {
            long k = (long) Math.min(a, b) << 32 | Math.max(a, b) & 0xFFFFFFFFL;
            Load l = loads.get(k);
            if (l == null) loads.put(k, l = between(a, b));
            return l;
        }

        private Load between(int a, int b) {
            double one = 0, other = 0, onePeak = 0, otherPeak = 0, oneAt = 0, otherAt = 0, dt = FIRST, t = 0;
            for (int k = 0; k <= STEPS; k++) {
                double d = pressed(a, k) - pressed(b, k);
                if (d > onePeak) {
                    onePeak = d;
                    oneAt = t;
                }
                if (-d > otherPeak) {
                    otherPeak = -d;
                    otherAt = t;
                }
                if (k > 0) {
                    one += Math.max(0, d) * dt;
                    other += Math.max(0, -d) * dt;
                    dt *= GROWS;
                }
                t += dt;
            }
            return one >= other ? new Load(onePeak, one, oneAt + 2 * (a < 0 ? 0 : evens(a)), a) : new Load(otherPeak, other, otherAt + 2 * (b < 0 ? 0 : evens(b)), b);
        }

        private double pressed(int s, int k) {
            return s < 0 || most[s] <= 0 ? 0 : top[s] * course[k][s] / most[s];
        }
    }

    /** Part of the time the gases stay round the charge that the hole is open: boards fly off at once, a metre of stone when they have long gone. */
    private static double opens(Cells world, Removals hole, double kg) {
        double fast = 0;
        Stuff of = Stuff.AIR;
        for (int i = 0; i < hole.size; i++) {
            double v = Math.sqrt(hole.vx[i] * hole.vx[i] + hole.vy[i] * hole.vy[i] + hole.vz[i] * hole.vz[i]);
            if (hole.crater[i] || v <= fast) continue;
            fast = v;
            of = world.at(hole.x[i], hole.y[i], hole.z[i]);
        }
        return opens(fast, of, kg);
    }

    private static double opens(double speed, Stuff of, double kg) {
        double x = speed * STAY * Math.cbrt(kg) / Math.max(.05, of.thickness());
        // it opens evenly, from nothing
        return x < 1 ? x / 2 : 1 - .5 / x;
    }

    /** Where the gases are before anything steers them: the places under a roof the ways end in, and the share of the gases at each. */
    private void spread(double x, double y, double z, double kg, LongArrayList under, DoubleArrayList shares) {
        double far = Math.max(SPREAD_LEAST, SPREAD * Math.cbrt(kg));
        int passed = 0, into = 0;
        double slant = 0, sum = 0;
        for (double[] w : WAY) {
            long last = key(Charge.floor(x), Charge.floor(y), Charge.floor(z)), before = last;
            double lets = 1;
            for (double d = .25; d <= far; d += .25) {
                long next = key(Charge.floor(x + w[0] * d), Charge.floor(y + w[1] * d), Charge.floor(z + w[2] * d));
                if (next == last) continue;
                if (way.containsKey(next)) lets = Math.min(lets, way.get(next));
                else if (at(next).solid()) break;
                if (!way.containsKey(next) && lets == 1) before = next;
                last = next;
            }
            boolean holed = lets < 1;
            // out of a room by a wall that goes: how fast it empties is the flight of the wall, not this
            if (holed && !way.containsKey(last) && !covered(x(last), y(last), z(last)) && covered(x(before), y(before), z(before))) {
                last = before;
                lets = 1;
                holed = false;
            }
            if (way.containsKey(last)) {
                slant += lets;
                continue;
            }
            if (holed) passed++;
            if (!covered(x(last), y(last), z(last))) continue;
            if (holed) into++;
            int i = under.indexOf(last);
            if (i < 0) {
                under.add(last);
                shares.add(lets / WAYS);
            } else shares.set(i, shares.getDouble(i) + lets / WAYS);
            sum += lets / WAYS;
        }
        // slantwise into the hole: it goes on through it, to where the straight ways through it go
        double more = slant / WAYS * (passed == 0 ? 1 : into / (double) passed);
        for (int i = 0; i < shares.size(); i++) shares.set(i, shares.getDouble(i) * (1 + more / sum));
    }

    private static double[][] ways() {
        double[][] out = new double[WAYS][];
        for (int i = 0; i < WAYS; i++) {
            double up = 1 - 2 * (i + .5) / WAYS, flat = Math.sqrt(1 - up * up), turn = i * Math.PI * (3 - Math.sqrt(5));
            out[i] = new double[]{flat * Math.cos(turn), up, flat * Math.sin(turn)};
        }
        return out;
    }

    private Stuff at(long k) {
        return cells.at(x(k), y(k), z(k));
    }

    private void enter(long c) {
        if (!in.containsKey(c)) {
            in.put(c, air.size());
            air.add(c);
        }
    }

    /** From the cells that are in from this one on, to all that is joined to them; what does not fit in is open. */
    private void fill(int head, int most) {
        for (; head < air.size(); head++) {
            long c = air.getLong(head);
            for (int s = 0; s < 6; s++) {
                long n = step(c, s);
                if (in.containsKey(n)) continue;
                if (at(n).solid()) {
                    if (seen.add(n)) walls.add(n);
                } else if (Blast.water(at(n))) {
                    continue;
                } else if (air.size() < most && covered(x(n), y(n), z(n))) enter(n);
                else leaks.add(head);
            }
        }
        if (gas.length < air.size()) gas = Arrays.copyOf(gas, air.size() * 2);
    }

    private boolean covered(int x, int y, int z) {
        return roofed(cells, x, y, z);
    }

    static boolean roofed(Cells cells, int x, int y, int z) {
        for (int k = 1; k <= ROOF; k++) if (cells.at(x, y + k, z).solid()) return true;
        return false;
    }

    private static final int[] DX = {1, -1, 0, 0, 0, 0}, DY = {0, 0, 1, -1, 0, 0}, DZ = {0, 0, 0, 0, 1, -1};

    private static long step(long k, int s) {
        return key(x(k) + DX[s], y(k) + DY[s], z(k) + DZ[s]);
    }

    /** The place as one number, the way the game packs it. */
    public static long key(int x, int y, int z) {
        return (x & 0x3FFFFFFL) << 38 | (z & 0x3FFFFFFL) << 12 | y & 0xFFFL;
    }

    static int x(long k) {
        return (int) (k >> 38);
    }

    static int y(long k) {
        return (int) (k << 52 >> 52);
    }

    static int z(long k) {
        return (int) (k << 26 >> 38);
    }
}
