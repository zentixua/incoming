package ua.zentix.blast.law;

import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import ua.zentix.destruction.law.Break;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.destruction.law.Stuff.Form;

/**
 * Gases of a charge under a roof: the hot products fill the space and press on all of it until they have left through its openings
 * (UFC 3-340-02, 2008, fig. 2-152, power fit within 30 %, never above the energy the gases hold). A space is the covered air joined to
 * the charge; where it meets open sky it vents. Nothing here knows what a room is: a cave, a tunnel and a barn come out by themselves.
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

    public double volume, pressure, seconds;
    private final LongOpenHashSet in = new LongOpenHashSet(), gone = new LongOpenHashSet(), seen = new LongOpenHashSet();
    private final LongArrayList queue = new LongArrayList(), walls = new LongArrayList();
    private double open;
    private Cells cells;

    void clear() {
        volume = pressure = seconds = 0;
    }

    public static double pressure(double kg, double volume) {
        double thick = kg / volume;
        return Math.min(2.25e6 * Math.pow(thick, .72), G1 * HEAT * thick);
    }

    /**
     * @param wave speed the wave gave each block it broke, by {@link #key}: such a wall is still in place when the gases press on it and
     *             opens as it flies off
     */
    public void run(Cells world, double x, double y, double z, double kg, Long2DoubleOpenHashMap wave, Wave.Broken out) {
        try {
            press(world, x, y, z, kg, wave, out);
        } finally {
            // the world it was is not held until the next blast
            cells = null;
        }
    }

    private void press(Cells world, double x, double y, double z, double kg, Long2DoubleOpenHashMap wave, Wave.Broken out) {
        clear();
        in.clear();
        gone.clear();
        seen.clear();
        walls.clear();
        open = 0;
        cells = (a, b, c) -> gone.contains(key(a, b, c)) ? Stuff.AIR : world.at(a, b, c);
        int sx = Charge.floor(x), sy = Charge.floor(y), sz = Charge.floor(z);
        if (world.at(sx, sy, sz).solid() && !world.at(sx, sy + 1, sz).solid()) sy++;
        int most = (int) Math.min(LARGEST, kg / THINNEST);
        if (!covered(sx, sy, sz) || !fill(key(sx, sy, sz), most)) return;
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
            // gone before the pressure has evened out over the space: a porch, a bridge
            double evens = Math.cbrt(volume) / OUT;
            if (turn == 0) {
                if (lasts < evens) {
                    pressure = 0;
                    return;
                }
                seconds = lasts;
            }
            double when = (turn + 1) * 2 * evens;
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
                if (!Break.breaks(a)) continue;
                broken.add(w);
                double l = Math.sqrt(px * px + py * py + pz * pz), v = l < 1e-6 ? 0 : Break.speed(a) / l;
                out.at(bx, by, bz, when, px * v, py * v, pz * v);
            }
            if (broken.isEmpty()) return;
            gone.addAll(broken);
            int was = in.size();
            for (int i = 0; i < broken.size(); i++) if (!fill(broken.getLong(i), most)) return;
            // nothing but the holes themselves was added
            if (in.size() - was <= broken.size()) return;
            walls.removeAll(gone);
        }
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
