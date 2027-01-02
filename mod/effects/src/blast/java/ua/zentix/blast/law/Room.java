package ua.zentix.blast.law;

import it.unimi.dsi.fastutil.doubles.DoubleArrayList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2DoubleRBTreeMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.Arrays;
import ua.zentix.base.api.Indoors;
import ua.zentix.base.api.Roofs;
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
    private static final double DISCHARGE = Indoors.DISCHARGE, OUT = 340;
    /** Cells looked at, however great the charge: as many as lie within reach of the greatest wave in a hall six high, for further the world is not seen. */
    private static final int LARGEST = 100_000;
    /** Thinner gases break nothing, kg/m³. */
    private static final double THINNEST = .002, THIN = pressure(THINNEST, 1);
    /** Round a piece of a face of 1 m² the gap is as wide as the piece once it has moved this far, m: then the gas goes by and pushes no more. */
    private static final double GAP = .25;
    /** Cells whose memory is worth keeping for the next blast. */
    private static final int KEPT = 20_000;
    /** Times walls give way, one after another. */
    private static final int TURNS = 8;
    /** Widest narrow place, blocks: twice as wide beyond it, another space begins. */
    private static final int NARROW = 3;
    /** Blocks of air that are only the way between two spaces: the thickness of a wall. */
    private static final int PASSAGE = 8;
    /** Steps in time the gases are followed by, the first, s, and how each next one grows: twenty seconds in all. */
    private static final int STEPS = 50;
    private static final double FIRST = .001, GROWS = 1.17;
    /** Part of the most it was, below which a push is over (est.). */
    private static final double TAIL = .1;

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
    private final LongOpenHashSet gone = new LongOpenHashSet();
    /** What the charge or its wave broke, and the share of the gases it lets by. */
    private final Long2DoubleOpenHashMap way = new Long2DoubleOpenHashMap();
    /** The covered air: a cell's number, and the cells by it. */
    private final Numbers in = new Numbers();
    private final LongArrayList air = new LongArrayList();
    /** Cells with their roof high over them, and how high. */
    private final IntArrayList tall = new IntArrayList(), over = new IntArrayList();
    /** What stands at each side of each cell: a cell's number, {@link #SOLID} or {@link #OPEN}. */
    private int[] next = new int[384];
    private static final int SOLID = -1, OPEN = -2;
    /** Blocks the covered air touches, and whether something near has gone since they were last looked at. */
    private final Long2ObjectLinkedOpenHashMap<Wall> walls = new Long2ObjectLinkedOpenHashMap<>();
    /** Cells that touch the open, once for each such face. */
    private final IntArrayList leaks = new IntArrayList();
    /** Gas in each cell, kg of charge. */
    private double[] gas = new double[64];
    private Spaces spaces;
    /** How far the covered air is followed. */
    private Indoors indoors;
    private Cells cells;
    private final Roofs roofs = new Roofs((x, y, z) -> keepsOff(cells, x, y, z));

    void clear() {
        share = volume = pressure = seconds = 0;
    }

    /** The memory of a great one goes; what was found stays. */
    void free() {
        if (air.size() <= KEPT) return;
        forget();
        air.trim();
        gas = new double[64];
        next = new int[384];
        walls.trim();
        tall.trim();
        over.trim();
        leaks.trim();
        in.free();
    }

    /** Cells there is memory for. */
    int held() {
        return Math.max(gas.length, air.elements().length);
    }

    private void forget() {
        in.clear();
        air.clear();
        tall.clear();
        over.clear();
        gone.clear();
        walls.clear();
        leaks.clear();
        roofs.clear();
    }

    /** Share of a charge's gas that is left where it went off when the space has blown out: what was pressed together goes until it presses no more than the air outside. */
    public double stays() {
        return 1 - share * (1 - Math.pow(1 + Math.max(0, pressure) / 101_325, -1 / 1.4));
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
            roofs.clear();
        }
    }

    private void press(Cells world, double x, double y, double z, double kg, Removals hole, Long2DoubleOpenHashMap wave, Wave.Broken out) {
        clear();
        forget();
        // most of what is asked is nowhere near what has gone
        int[] lost = {Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE};
        cells = Worn.of((a, b, c) -> a >= lost[0] && a <= lost[1] && b >= lost[2] && b <= lost[3] && c >= lost[4] && c <= lost[5] && gone.contains(key(a, b, c)) ? Stuff.AIR : world.at(a, b, c), world);
        int sx = Charge.floor(x), sy = Charge.floor(y), sz = Charge.floor(z);
        if (world.at(sx, sy, sz).solid() && !world.at(sx, sy + 1, sz).solid()) sy++;
        // blocks of a hole fly in with the gases: they stop none, but the roof they were still stands and opens as they fly off, like what the wave broke
        way.clear();
        for (var w : wave.long2DoubleEntrySet()) way.put(w.getLongKey(), opens(w.getDoubleValue(), world.at(x(w.getLongKey()), y(w.getLongKey()), z(w.getLongKey())), kg));
        if (hole.through > 0) {
            double by = opens(world, hole, kg);
            for (int i = 0; i < hole.size; i++) if (!hole.crater[i]) way.put(key(hole.x[i], hole.y[i], hole.z[i]), hole.lets[i] * by);
        } else for (int i = 0; i < hole.size; i++) way.remove(key(hole.x[i], hole.y[i], hole.z[i]));
        LongArrayList from = new LongArrayList();
        DoubleArrayList shares = new DoubleArrayList();
        spread(x, sy == Charge.floor(y) ? y : sy + .05, z, kg, from, shares);
        for (int i = 0; i < shares.size(); i++) share += shares.getDouble(i);
        share = Math.min(1, share);
        indoors = Indoors.of(Math.min(LARGEST, kg * share / THINNEST));
        int most = indoors.most;
        if (from.isEmpty() || most < 1) return;
        for (int i = 0; i < from.size(); i++) enter(from.getLong(i));
        fill(0, most);
        beyond(wave, most);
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
            for (Wall w : walls.values()) {
                // most of what the gases touch they are too thin for by then
                double densest = 0;
                for (int i = 0; i < w.touched; i++) densest = Math.max(densest, spaces.top[spaces.of[w.touches[i]]]);
                if (densest <= 0 || densest < THIN && w.of.form() != Form.PANE) continue;
                if (w.ways < 0) w.look();
                Load l = null;
                int way = 0;
                // across the thin way of the plate: gas along it, at a free edge, bends nothing
                for (int i = 0; i < w.ways; i++) {
                    int a = spaces.at(w.near[i]), b = spaces.at(w.far[i]);
                    if (a == b || w.far[i] == SOLID) continue;
                    Load now = spaces.load(a, b);
                    if (l == null || now.impulse > l.impulse) {
                        l = now;
                        way = now.from == a ? w.way[i] : w.way[i] ^ 1;
                    }
                }
                // one that has held as much and has lost nothing it stands on holds again
                if (l == null || l.peak <= w.peak && l.impulse <= w.impulse || l.peak < THIN && w.of.form() != Form.PANE) continue;
                int bx = x(w.place), by = y(w.place), bz = z(w.place);
                // the gases press still: a load on the wall, not a wave that meets it
                long a = Break.press(cells, bx, by, bz, l.peak, l.impulse, way);
                if (!Break.breaks(a)) {
                    w.peak = l.peak;
                    w.impulse = l.impulse;
                    out.held(bx, by, bz, Break.strain(a));
                    continue;
                }
                broken.add(w.place);
                at.add(l.at);
                speed.add(Math.min(Break.speed(a), pushed(l.peak, w.of)));
                along.add(way);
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
                int s = along.getInt(i);
                double v = speed.getDouble(i);
                now.add(w);
                speeds += v;
                out.at(x(w), y(w), z(w), when + at.getDouble(i), DX[s] * v, DY[s] * v, DZ[s] * v);
            }
            // the next space is open once the wall has flown its own thickness; until then the gases leave as before
            double opens = first + now.size() / Math.max(1e-3, speeds);
            when += opens;
            spaces.pass(opens);
            gone.addAll(now);
            for (int i = 0; i < now.size(); i++) {
                long w = now.getLong(i);
                walls.remove(w);
                roofs.changed(x(w), z(w));
                for (int k = 0; k < 3; k++) {
                    int c = k == 0 ? x(w) : k == 1 ? y(w) : z(w);
                    lost[2 * k] = Math.min(lost[2 * k], c);
                    lost[2 * k + 1] = Math.max(lost[2 * k + 1], c);
                }
            }
            shaken(now);
            int was = air.size();
            for (int i = 0; i < now.size(); i++) {
                long w = now.getLong(i);
                if (covered(x(w), y(w), z(w))) enter(w);
                else for (int s = 0, once = 1; s < 6; s++) {
                    int c = in.get(step(w, s));
                    // a cell of this turn is looked round below
                    if (c < 0 || c >= was) continue;
                    next[6 * c + (s ^ 1)] = OPEN;
                    if (once-- > 0) leaks.add(c);
                }
            }
            fill(was, most);
            Arrays.fill(gas, was, air.size(), 0);
            spaces = new Spaces(wave);
        }
    }

    /**
     * The most speed a piece gets from gas that presses on it, m/s: the push over the way it is pushed. It is pushed until it has come out of its wall by its own
     * thickness and the gas goes round it, not as long as the gas would have stayed in a room that is shut.
     */
    private static double pushed(double peak, Stuff of) {
        return Math.sqrt(2 * peak * Math.max(GAP, of.thickness()) / of.mass());
    }

    /** A block the covered air touches: the thin ways through the plate it is part of, and the cells at both ends. */
    private final class Wall {
        final long place;
        final Stuff of;
        /** -1: to be looked up. */
        int ways = -1;
        final int[] way = new int[3], near = new int[3], far = new int[3];
        /** Cells that touch it. */
        final int[] touches = new int[6];
        int touched;
        /** What it has held. */
        double peak, impulse;

        Wall(long place, Stuff of) {
            this.place = place;
            this.of = of;
        }

        void look() {
            ways = 0;
            for (int deep = 1; deep < Break.DEEP && ways == 0; deep++) for (int s = 0; s < 6; s++) {
                int before = end(step(place, s ^ 1));
                if (before == SOLID) continue;
                long on = place;
                int beyond = SOLID;
                for (int k = 0; k < deep && beyond == SOLID; k++) beyond = end(on = step(on, s));
                if (beyond == SOLID) continue;
                // a plate a block thick is met from both sides, and asked once
                if (deep == 1 && (s & 1) == 1) continue;
                if (ways == 3) break;
                way[ways] = s;
                near[ways] = before;
                far[ways++] = beyond;
            }
        }

        /** What is there: a cell, a block or the open. */
        private int end(long k) {
            int c = in.get(k);
            return c >= 0 ? c : at(k).solid() ? SOLID : OPEN;
        }
    }

    /** What has lost a neighbour or a support is looked at anew. */
    private void shaken(LongArrayList now) {
        for (Wall w : walls.values()) {
            // the gases may come to where there was none
            for (int i = 0; i < w.ways; i++) if (w.near[i] == OPEN || w.far[i] == OPEN) w.ways = -1;
            int x = x(w.place), y = y(w.place), z = z(w.place);
            for (int i = 0; i < now.size(); i++) {
                long g = now.getLong(i);
                int dx = Math.abs(x(g) - x), dy = Math.abs(y(g) - y), dz = Math.abs(z(g) - z);
                if (dx > Break.SPAN || dy > Break.SPAN || dz > Break.SPAN) continue;
                // supports are looked for along the axes, a few blocks to either side of the line
                if ((dx > Break.DEEP ? 1 : 0) + (dy > Break.DEEP ? 1 : 0) + (dz > Break.DEEP ? 1 : 0) > 1) continue;
                w.ways = -1;
                w.peak = w.impulse = 0;
                break;
            }
        }
    }

    /** What the wave broke flies off, and the gases go on into the room behind it. */
    private void beyond(Long2DoubleOpenHashMap wave, int most) {
        for (int turn = 0; turn < TURNS; turn++) {
            int was = air.size();
            for (Wall w : walls.values().toArray(Wall[]::new)) {
                if (wave.getOrDefault(w.place, 0) <= 0) continue;
                w.look();
                for (int i = 0; i < w.ways; i++) {
                    // a cell of the air may be a block, the one the charge went off in: behind it there may be no end
                    if (w.far[i] != OPEN) continue;
                    long k = w.place;
                    do k = step(k, w.way[i]); while (at(k).solid());
                    if (air.size() < most && !Blast.water(at(k)) && covered(x(k), y(k), z(k))) enter(k);
                }
                w.ways = -1;
            }
            if (air.size() == was) return;
            fill(was, most);
        }
    }

    /** What presses on a wall between two spaces: at most, Pa, in all, Pa·s, when, s, and from which. */
    private record Load(double peak, double impulse, double at, int from) {}

    /** The covered air as spaces with ways between them, and the gases going through. */
    private final class Spaces {
        /** Of each cell. */
        final int[] of = new int[air.size()];
        private final IntArrayList line = new IntArrayList();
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
                if (wide[a][i] > 0) continue;
                line.clear();
                line.add(i);
                int run = 1 + on(i, 2 * a) + on(i, 2 * a + 1);
                for (int k = 0; k < line.size(); k++) wide[a][line.getInt(k)] = run;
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
                        int o = next[6 * c + s];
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
            for (int i = indoors.sure; i < cells; i++) vent[of[i]] += indoors.opens;
            for (int i = 0; i < tall.size(); i++) {
                int s = of[tall.getInt(i)];
                vent[s] += Indoors.tall(over.getInt(i)) * Indoors.empty(volume[s]) / volume[s];
            }
            DoubleArrayList flying = new DoubleArrayList();
            IntArrayList off = new IntArrayList(), behind = new IntArrayList();
            for (Wall w : walls.values()) {
                boolean pane = w.of.form() == Form.PANE;
                double v = pane ? 0 : wave.getOrDefault(w.place, 0);
                if (!pane && v <= 0) continue;
                if (w.ways < 0) w.look();
                for (int i = 0; i < w.ways; i++) {
                    int a = at(w.near[i]), b = at(w.far[i]);
                    // the same gas on both sides: nothing to open
                    if (a == b) continue;
                    if (a < 0) {
                        a = b;
                        b = -1;
                    }
                    if (pane) {
                        if (b < 0) vent[a]++;
                        else join(between, a, b);
                    } else {
                        // met from both sides if it is thicker than a block
                        off.add(a);
                        behind.add(b);
                        flying.add(v);
                        if (b >= 0) {
                            between.addTo((long) a << 32 | b, 0);
                            between.addTo((long) b << 32 | a, 0);
                        }
                    }
                    break;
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
            // a wall opens as it flies, and how much of that matters is how long the gases last
            double[] still = vent.clone(), ways = area.clone();
            for (int k = 0; k < 4; k++) {
                for (int i = 0; i < n; i++) {
                    double all = vent[i];
                    for (int j = first[i]; j < first[i + 1]; j++) all += area[j];
                    lasts[i] = volume[i] / (DISCHARGE * Math.max(.05, all) * OUT);
                }
                if (k == 3) break;
                System.arraycopy(still, 0, vent, 0, n);
                System.arraycopy(ways, 0, area, 0, area.length);
                for (int i = 0; i < off.size(); i++) {
                    int a = off.getInt(i), b = behind.getInt(i);
                    double by = Math.min(1, flying.getDouble(i) * (b < 0 ? lasts[a] : Math.max(lasts[a], lasts[b])) / 2);
                    if (b < 0) vent[a] += by;
                    else {
                        area[way(a, b)] += by;
                        area[way(b, a)] += by;
                    }
                }
            }
            for (int i = 0; i < n; i++) vent[i] = Math.max(.05, vent[i]);
        }

        private int way(int a, int b) {
            return Arrays.binarySearch(to, first[a], first[a + 1], b);
        }

        /** Of a cell's number; -1: none, the open. */
        int at(int cell) {
            return cell < 0 ? -1 : of[cell];
        }

        /** Blocks the air goes on for from a cell to what stands there, not to where the roof ends; the cells on the way are added to {@link #line}. */
        private int on(int cell, int s) {
            int run = 0, out = 0;
            for (int c = cell; ; ) {
                int n = next[6 * c + s];
                if (n == SOLID) return run;
                if (n < 0) {
                    // under open sky for a little: a cell again beyond it goes on
                    long k = air.getLong(c);
                    for (out = 0, n = OPEN; n < 0; out++) {
                        k = step(k, s);
                        n = in.get(k);
                        if (n < 0 && Room.this.at(k).solid()) return run + out;
                        if (n < 0 && out == 2 * NARROW) return run + out + 1;
                    }
                    run += out - 1;
                }
                run++;
                line.add(c = n);
            }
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
                int before = on ? c : o, s = next[6 * before + 2 * axis] == far ? 2 * axis : 2 * axis + 1, k = 1;
                for (int n = far; k < NARROW; k++) {
                    n = next[6 * n + s];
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
                // gone into the open before the pressure has evened out over the space: a porch, a bridge; between the two (est.) it holds a part
                top[i] = pressure(most[i], volume[i]) * Indoors.holds(volume[i], vent[i]);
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
            for (int turn = 0; turn < 200; turn++) {
                double changed = 0;
                for (int e = 0; e < n; e++) {
                    // there and back
                    int i = turn % 2 == 0 ? e : n - 1 - e;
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
            for (int k = 0; k <= STEPS; k++, t += dt, dt *= GROWS) {
                double d = pressed(a, k) - pressed(b, k);
                if (d > onePeak) {
                    onePeak = d;
                    oneAt = t;
                }
                if (-d > otherPeak) {
                    otherPeak = -d;
                    otherAt = t;
                }
            }
            dt = FIRST;
            for (int k = 1; k <= STEPS; k++, dt *= GROWS) {
                double d = pressed(a, k) - pressed(b, k);
                // a push that has died away and lasts moves nothing, however long
                if (d > TAIL * onePeak) one += d * dt;
                if (-d > TAIL * otherPeak) other -= d * dt;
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
            // what a hole does not let by stays before it
            if (holed && covered(x(before), y(before), z(before))) sum += gets(under, shares, before, (1 - lets) / WAYS);
            if (way.containsKey(last)) {
                slant += lets;
                continue;
            }
            if (holed) passed++;
            if (!covered(x(last), y(last), z(last))) continue;
            if (holed) into++;
            sum += gets(under, shares, last, lets / WAYS);
        }
        // slantwise into the hole: it goes on through it, to where the straight ways through it go
        if (sum <= 0) {
            under.clear();
            shares.clear();
            return;
        }
        double more = slant / WAYS * (passed == 0 ? 1 : into / (double) passed);
        for (int i = 0; i < shares.size(); i++) shares.set(i, shares.getDouble(i) * (1 + more / sum));
    }

    private static double gets(LongArrayList under, DoubleArrayList shares, long cell, double share) {
        int i = under.indexOf(cell);
        if (i < 0) {
            under.add(cell);
            shares.add(share);
        } else shares.set(i, shares.getDouble(i) + share);
        return share;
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
        if (in.get(c) < 0) {
            int up = roofs.over(x(c), y(c), z(c));
            if (up > Indoors.LOW) {
                tall.add(air.size());
                over.add(up);
            }
            in.put(c, air.size());
            air.add(c);
        }
    }

    /** From the cells that are in from this one on, to all that is joined to them; what does not fit in is open. */
    private void fill(int head, int most) {
        for (; head < air.size(); head++) {
            long c = air.getLong(head);
            if (next.length < 6 * head + 6) next = Arrays.copyOf(next, next.length * 2);
            for (int s = 0; s < 6; s++) {
                long n = step(c, s);
                int o = in.get(n);
                if (o < 0) {
                    Stuff b = at(n);
                    if (b == Stuff.UNKNOWN && head >= Indoors.WHOLE) {
                        // where the window ends a great cave does not
                        o = OPEN;
                        leaks.add(head);
                    } else if (b.solid()) {
                        o = SOLID;
                        Wall w = walls.get(n);
                        if (w == null) walls.put(n, w = new Wall(n, b));
                        w.touches[w.touched++] = head;
                    } else if (Blast.water(b)) o = SOLID;
                    else if (air.size() < most && covered(x(n), y(n), z(n))) {
                        o = air.size();
                        enter(n);
                    } else {
                        o = OPEN;
                        leaks.add(head);
                    }
                }
                next[6 * head + s] = o;
                // one looked at before, when a block stood here
                if (o >= 0 && o < head) next[6 * o + (s ^ 1)] = head;
            }
        }
        if (gas.length < air.size()) gas = Arrays.copyOf(gas, air.size() * 2);
    }

    private boolean covered(int x, int y, int z) {
        return roofs.over(x, y, z) > 0;
    }

    static boolean roofed(Cells cells, int x, int y, int z) {
        for (int k = 1; k <= Indoors.HIGH; k++) if (keepsOff(cells, x, y + k, z) > 0) return true;
        return false;
    }

    /** What is out of the window's sight is no roof. */
    private static int keepsOff(Cells cells, int x, int y, int z) {
        Stuff s = cells.at(x, y, z);
        return s.solid() && s != Stuff.UNKNOWN ? 1 : 0;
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
