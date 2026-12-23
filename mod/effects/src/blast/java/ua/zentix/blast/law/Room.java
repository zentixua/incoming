package ua.zentix.blast.law;

import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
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
 */
public final class Room {
    /** Heat of TNT with its afterburning in the room's air, J/kg (Cooper 1996), and air's γ - 1. */
    private static final double HEAT = 15e6, G1 = .4;
    /** Discharge through an opening, and the speed of the gases in it, m/s (est.). */
    private static final double DISCHARGE = .6, OUT = 340;
    /** Cells looked at; a larger space holds no pressure from what would have to fill it. */
    private static final int LARGEST = 6000;
    /** Thinner gases break nothing, kg/m³. */
    private static final double THINNEST = .002;
    /** How high a roof is looked for, blocks. */
    private static final int ROOF = 24;
    /** Spaces the gases break through into, one after another. */
    private static final int TURNS = 4;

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
    private final LongOpenHashSet in = new LongOpenHashSet(), gone = new LongOpenHashSet(), seen = new LongOpenHashSet(), way = new LongOpenHashSet();
    private final LongArrayList queue = new LongArrayList(), walls = new LongArrayList();
    private double open;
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
        }
    }

    private void press(Cells world, double x, double y, double z, double kg, Removals hole, Long2DoubleOpenHashMap wave, Wave.Broken out) {
        clear();
        in.clear();
        gone.clear();
        seen.clear();
        walls.clear();
        open = 0;
        cells = Worn.of((a, b, c) -> gone.contains(key(a, b, c)) ? Stuff.AIR : world.at(a, b, c), world);
        int sx = Charge.floor(x), sy = Charge.floor(y), sz = Charge.floor(z);
        if (world.at(sx, sy, sz).solid() && !world.at(sx, sy + 1, sz).solid()) sy++;
        // blocks of a hole fly in with the gases: they stop none, but the roof they were still stands and opens as they fly off, like what the wave broke
        way.clear();
        if (hole.through > 0) for (int i = 0; i < hole.size; i++) if (!hole.crater[i]) way.add(key(hole.x[i], hole.y[i], hole.z[i]));
        LongArrayList from = new LongArrayList();
        share = spread(x, sy == Charge.floor(y) ? y : sy + .05, z, kg, from) * (covered(sx, sy, sz) || hole.through <= 0 ? 1 : hole.through * opens(world, hole, kg));
        kg *= share;
        int most = (int) Math.min(LARGEST, kg / THINNEST);
        if (from.isEmpty() || most < 1) return;
        for (int i = 0; i < from.size(); i++) if (!fill(from.getLong(i), most)) return;
        double when = 0;
        for (int turn = 0; turn < TURNS; turn++) {
            volume = in.size();
            pressure = pressure(kg, volume);
            double vent = open;
            for (int i = 0; i < walls.size(); i++) if (at(walls.getLong(i)).form() == Form.PANE) vent++;
            double lasts = volume / (DISCHARGE * Math.max(.05, vent) * OUT);
            for (int k = 0; k < 3; k++) {
                double more = 0;
                for (int i = 0; i < walls.size(); i++) {
                    long w = walls.getLong(i);
                    if (at(w).form() != Form.PANE) more += Math.min(1, wave.getOrDefault(w, 0) * lasts / 2);
                }
                lasts = volume / (DISCHARGE * Math.max(.05, vent + more) * OUT);
            }
            // gone before the pressure has evened out over the space: a porch, a bridge; between the two (est.) it holds a part
            double evens = Math.cbrt(volume) / OUT;
            double held = Math.min(1, 4 * lasts / evens - 3);
            if (held <= 0) {
                pressure = 0;
                return;
            }
            pressure *= held;
            if (turn == 0) seconds = lasts;
            when += 2 * evens;
            double speeds = 0;
            LongArrayList broken = new LongArrayList();
            for (int i = 0; i < walls.size(); i++) {
                long w = walls.getLong(i);
                int bx = x(w), by = y(w), bz = z(w);
                double px = 0, py = 0, pz = 0;
                for (int s = 0; s < 6; s++) if (in.contains(step(w, s))) {
                    px -= DX[s];
                    py -= DY[s];
                    pz -= DZ[s];
                }
                // the gases press from inside alone: a still load on the wall, not a wave that meets it
                long a = Break.ask(cells, bx, by, bz, pressure, pressure * lasts, 0, 0, 0);
                if (!Break.breaks(a)) {
                    out.held(bx, by, bz, Break.strain(a));
                    continue;
                }
                broken.add(w);
                speeds += Break.speed(a);
                double l = Math.sqrt(px * px + py * py + pz * pz), v = l < 1e-6 ? 0 : Break.speed(a) / l;
                out.at(bx, by, bz, when, px * v, py * v, pz * v);
            }
            if (broken.isEmpty()) return;
            // the next space is open once the wall has flown its own thickness; until then the gases leave as before
            double opens = 2 * evens + broken.size() / Math.max(1e-3, speeds);
            when += opens - 2 * evens;
            kg *= Math.exp(-opens / lasts);
            gone.addAll(broken);
            int was = in.size();
            for (int i = 0; i < broken.size(); i++) if (!fill(broken.getLong(i), most)) return;
            // nothing but the holes themselves was added
            if (in.size() - was <= broken.size()) return;
            walls.removeAll(gone);
        }
    }

    /** Part of the time the gases stay round the charge that the hole is open: boards fly off at once, a metre of stone when they have long gone. */
    private static double opens(Cells world, Removals hole, double kg) {
        double fast = 0, thick = 1;
        for (int i = 0; i < hole.size; i++) {
            double v = Math.sqrt(hole.vx[i] * hole.vx[i] + hole.vy[i] * hole.vy[i] + hole.vz[i] * hole.vz[i]);
            if (hole.crater[i] || v <= fast) continue;
            fast = v;
            thick = Math.max(.05, world.at(hole.x[i], hole.y[i], hole.z[i]).thickness());
        }
        double x = fast * STAY * Math.cbrt(kg) / thick;
        // it opens evenly, from nothing
        return x < 1 ? x / 2 : 1 - .5 / x;
    }

    /** Where the gases are before anything steers them: the share of the ways that end under a roof, and those places. */
    private double spread(double x, double y, double z, double kg, LongArrayList under) {
        double far = Math.max(SPREAD_LEAST, SPREAD * Math.cbrt(kg));
        int n = 0, into = 0, passed = 0, slant = 0;
        for (double[] w : WAY) {
            long last = key(Charge.floor(x), Charge.floor(y), Charge.floor(z));
            boolean holed = false;
            for (double d = .25; d <= far; d += .25) {
                long next = key(Charge.floor(x + w[0] * d), Charge.floor(y + w[1] * d), Charge.floor(z + w[2] * d));
                if (next == last) continue;
                if (at(next).solid() && !way.contains(next)) break;
                last = next;
                holed |= way.contains(last);
            }
            if (way.contains(last)) {
                slant++;
                continue;
            }
            if (holed) passed++;
            if (!under.contains(last)) {
                if (!covered(x(last), y(last), z(last))) continue;
                under.add(last);
            }
            n++;
            if (holed) into++;
        }
        // slantwise into the hole: it goes on through it, to where the straight ways through it go
        return under.isEmpty() ? 0 : (n + slant * (passed == 0 ? 1 : into / (double) passed)) / WAYS;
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

    private boolean fill(long from, int most) {
        if (!covered(x(from), y(from), z(from))) {
            open++;
            return true;
        }
        if (!in.add(from)) return true;
        queue.clear();
        queue.add(from);
        for (int head = 0; head < queue.size(); head++) {
            long c = queue.getLong(head);
            for (int s = 0; s < 6; s++) {
                long n = step(c, s);
                if (in.contains(n)) continue;
                if (at(n).solid()) {
                    if (seen.add(n)) walls.add(n);
                } else if (Blast.water(at(n))) {
                    continue;
                } else if (covered(x(n), y(n), z(n))) {
                    if (in.size() >= most) return false;
                    in.add(n);
                    queue.add(n);
                } else open++;
            }
        }
        return true;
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
