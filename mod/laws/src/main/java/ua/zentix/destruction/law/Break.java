package ua.zentix.destruction.law;

import ua.zentix.destruction.law.Stuff.Form;

/**
 * Does a block break under a blast, what goes on behind it, how fast it leaves. One law for every material: the block is part of a
 * plate (wall, floor, roof), the plate is held by what crosses it, and the load must bend it until it is lost.
 * <ol>
 * <li><b>Load on the face.</b> A wave meeting the face at an angle reflects (Rankine-Hugoniot at normal incidence, UFC 3-340-02 fig.
 * 2-193 in its cosine approximation); near a free edge the reflected part drains round it in 3·S/U (UFC, clearing).</li>
 * <li><b>Resistance.</b> Bending of a strip in both directions of the plate, 16·M/L² held at both ends, 2·M/H² at one, M = f·t²/6 per
 * metre; the two directions add. Spans are looked up in the blocks: a cross wall, a floor or the ground holds, a window or an opening does not.</li>
 * <li><b>Failure.</b> A single mass with a constant resistance R under a triangular pulse (rigid-plastic, exact): it moves
 * x = i²/(2·m·R)·g(p/R), g = 16/3·(p-1)³/p⁴ up to p = 2, then 1 - 4/(3·p); lost when x passes the element's limit. This is the P-I curve,
 * drawn from thickness, weight, strength and span and not from a table per material.</li>
 * <li><b>Leaving.</b> Speed from the momentum left over (Baker 1983, ch. 6). Gas passes once the piece has moved {@link Stuff#opens}.</li>
 * </ol>
 * The middle of a plate goes before its held edges, so holes have ragged stumps at corners and floors; under a load that outlasts the
 * plate's own movement (gas in a room, a very large far charge) it goes from edge to edge. No allocation; the answer is packed.
 */
public final class Break {
    private static final double P0 = 101_325, SOUND = 343;
    /** Part of the mass that moves with the middle of the plate (UFC 3-340-02 table 3-12, 0.66 for a one-way strip in the plastic range). */
    private static final double MOVING = .66;
    /** Furthest a support is looked for, blocks; beyond it the plate counts as held there. */
    public static final int SPAN = 12;
    /** Blocks deep a plate may be; thicker is a mass: it does not bend, only contact opens it. */
    public static final int DEEP = 4;
    /** Drag keeps pieces below this in the first metres (est.). */
    private static final double FASTEST = 60;
    /** Share of the wave that passes through a wall broken to rubble before it has moved away (est.). */
    private static final double RUBBLE_LEAK = .35;

    private static final int[] DX = {1, -1, 0, 0, 0, 0}, DY = {0, 0, 1, -1, 0, 0}, DZ = {0, 0, 0, 0, 1, -1};

    private Break() {}

    // ---- the answer: bit 0 breaks, 1-3 way it leaves (0 +x, 1 -x, 2 +y, 3 -y, 4 +z, 5 -z), 4-15 share of pressure, 16-27 share of impulse, 32-63 speed, of one that holds its strain ----
    private static long pack(boolean breaks, int way, double peak, double impulse, double speed) {
        return (breaks ? 1 : 0) | (long) way << 1 | Math.round(clamp(peak) * 4095) << 4 | Math.round(clamp(impulse) * 4095) << 16
                | (long) Float.floatToRawIntBits((float) speed) << 32;
    }

    public static boolean breaks(long answer) {
        return (answer & 1) != 0;
    }

    /** Way the piece leaves along: x, y or z step. */
    public static int wayX(long a) {
        return DX[(int) (a >> 1) & 7];
    }

    public static int wayY(long a) {
        return DY[(int) (a >> 1) & 7];
    }

    public static int wayZ(long a) {
        return DZ[(int) (a >> 1) & 7];
    }

    /** Share of the peak pressure that goes on behind the block. */
    public static double peakShare(long a) {
        return (a >> 4 & 4095) / 4095.0;
    }

    /** Share of the impulse that goes on behind the block. */
    public static double impulseShare(long a) {
        return (a >> 16 & 4095) / 4095.0;
    }

    /** Of a block that holds: share of its bending it has used up by now, 0..1, with what {@link Cells#strain} said before. It shows as cracks. */
    public static double strain(long a) {
        return breaks(a) ? 1 : Float.intBitsToFloat((int) (a >>> 32));
    }

    /** Speed the piece leaves with, m/s. */
    public static double speed(long a) {
        return !breaks(a) ? 0 : Float.intBitsToFloat((int) (a >>> 32));
    }

    private static double clamp(double v) {
        return v < 0 ? 0 : v > 1 ? 1 : v;
    }

    /** Uneven strength of real material, 0.85..1.15, the same on every ask of the place. */
    static double uneven(int x, int y, int z) {
        return .85 + .3 * hash(x, y, z);
    }

    static double hash(int x, int y, int z) {
        long h = x * 0x9E3779B97F4A7C15L ^ y * 0xC2B2AE3D27D4EB4FL ^ z * 0x165667B19E3779F9L;
        h = (h ^ h >>> 32) * 0xD6E8FEB86659FD93L;
        return ((h ^ h >>> 32) & 0xFFFFFF) / (double) 0x1000000;
    }

    /** Pressure on a face the wave of {@code p} Pa meets at {@code cos} to its normal: reflected head-on, the wave's own along it. */
    public static double onFace(double p, double cos) {
        double c = clamp(cos), full = 2 * p * (7 * P0 + 4 * p) / (7 * P0 + p);
        return full * c * c + p * (1 + c * c - 2 * c);
    }

    /**
     * Movement of the plate under a triangular pulse against its movement under the same momentum given at once; {@code p} is
     * pressure over resistance.
     */
    static double pulse(double p) {
        return p <= 1 ? 0 : p < 2 ? 16.0 / 3 * (p - 1) * (p - 1) * (p - 1) / (p * p * p * p) : 1 - 4 / (3 * p);
    }

    /**
     * The block at (x, y, z) under a wave going {@code (wx, wy, wz)} (unit) with incident {@code peak} Pa and {@code impulse} Pa·s;
     * a zero way means still gas pressing all round, not reflected.
     */
    public static long ask(Cells cells, int x, int y, int z, double peak, double impulse, double wx, double wy, double wz) {
        boolean gas = wx == 0 && wy == 0 && wz == 0;
        if (cells.at(x, y, z).form() == Form.VOID) return pack(false, 0, 1, 1, 0);
        return ask(cells, x, y, z, peak, impulse, wx, wy, wz, gas, gas ? thinWay(cells, x, y, z) : faceWay(cells, x, y, z, wx, wy, wz));
    }

    /** The same for still gas that stands denser on one side: it presses along {@code way} (0 +x, 1 -x, 2 +y, 3 -y, 4 +z, 5 -z), into the open face there. */
    public static long press(Cells cells, int x, int y, int z, double peak, double impulse, int way) {
        if (cells.at(x, y, z).form() == Form.VOID) return pack(false, 0, 1, 1, 0);
        return ask(cells, x, y, z, peak, impulse, 0, 0, 0, true, way);
    }

    /**
     * A block as part of its plate, for a push along one way: all that has to be looked up in the blocks before it can be asked. As long as the blocks round it stay, the plate does, and may be asked with any push.
     */
    static final class Plate {
        private final Stuff s;
        private final int way;
        /** Nothing is there; nothing breaks it; it is a plate and no pane, fence or crown. */
        private boolean empty, firm, plate;
        private double weak, mass, limit, resist, moment, held, middle, drain, was;
        private Plate(Stuff s, int way) { this.s = s; this.way = way; }
        /** The answer of {@link Break#press}. */
        long press(double peak, double impulse) { return empty ? pack(false, 0, 1, 1, 0) : ask(this, peak, impulse, 1, true); }

        // as it moves, for who follows it in time (Wash): held back by what it bears, lost when its middle has gone so far
        /** Pa that hold it under a push that has had so much at most and in all. */
        double holds(double peak, double impulse) { return least == Double.MAX_VALUE || !plate ? least : resist(this, whole(this, peak, impulse)); }
        /** Pa: the least it holds with, under a push that outlasts it. */
        double least;
        /** kg/m² that move. */
        double moving() { return MOVING * mass; }
        /** Metres. */
        double lost() { return limit * (1 - was); }
        /** m/s all of it leaves with when its middle had that speed. */
        static double leaves(double speed) { return Math.min(FASTEST, MOVING * speed); }
    }
    static Plate plate(Cells cells, int x, int y, int z, int way) {
        Plate m = new Plate(cells.at(x, y, z), way);
        m.empty = m.s.form() == Form.VOID;
        boolean never = m.empty || m.s.form() == Form.FIRM;
        if (!never) measure(cells, x, y, z, m);
        m.least = never || m.firm ? Double.MAX_VALUE : m.plate ? resist(m, 1) : m.resist;
        return m;
    }
    private static void measure(Cells cells, int x, int y, int z, Plate m) {
        Stuff s = m.s;
        int way = m.way;
        m.weak = s.uneven() ? uneven(x, y, z) : 1;
        m.mass = s.mass();
        m.was = Math.min(.98, clamp(cells.strain(x, y, z)));
        if (s.form() == Form.LOOSE || s.form() == Form.CROWN) {
            m.resist = s.bend() * m.weak;
            m.limit = s.turn();
        } else if (s.form() == Form.PANE) {
            // held on four sides by its own frame, one metre each way
            m.resist = 16 / 6.0 * s.bend() * s.thickness() * s.thickness() * 2 * m.weak;
            m.limit = Math.max(s.thickness() / 2, s.turn() / 2);
        } else {
            double thick = 0, strong = 0;
            int layers = 0, dx = DX[way], dy = DY[way], dz = DZ[way];
            double mass = 0;
            m.plate = true;
            for (Stuff b = s; layers < DEEP && b.solid(); ) {
                if (b.form() == Form.FIRM) { m.firm = true; return; }
                thick += b.thickness();
                strong += b.bend() * b.thickness();
                mass += b.mass();
                layers++;
                b = cells.at(x + dx * layers, y + dy * layers, z + dz * layers);
            }
            if (layers == DEEP) { m.firm = true; return; }
            double own = s.bend() * s.thickness() * s.thickness();
            // the two directions of the plate
            double held = 0, middle = 1, span = 0, drain = SPAN;
            for (int axis = 0; axis < 3; axis++) {
                if (axis == way >> 1) continue;
                int a = reach(cells, x, y, z, axis * 2, way, layers, s, own), b = reach(cells, x, y, z, axis * 2 + 1, way, layers, s, own);
                if (a < 0) drain = Math.min(drain, -a);
                if (b < 0) drain = Math.min(drain, -b);
                if (a < 0 && b < 0) continue;
                double l = Math.abs(a) + Math.abs(b) - 1;
                if (a > 0 && b > 0) {
                    held += 16 / (l * l);
                    double u = (a - .5) / l;
                    middle *= 4 * u * (1 - u);
                } else {
                    held += 2 / (l * l);
                    middle *= ((a > 0 ? a : b) - .5) / l;
                }
                span = span == 0 ? l : Math.min(span, l);
            }
            m.limit = Math.max(thick / 2, s.turn() * Math.max(1, span) / 2);
            m.mass = mass; m.moment = strong * thick / 6; m.held = held; m.middle = middle; m.drain = drain;
        }
    }
    /** A pulse still pressing when the plate gives takes it whole, 1; a shorter one is over and only its middle has gone, 0. */
    private static double whole(Plate m, double peak, double impulse) { return clamp(2 * impulse / peak / Math.sqrt(2 * m.limit * m.mass / peak) / 2 - 1); }
    /** Held by nothing in its own plane only its weight keeps it. */
    private static double resist(Plate m, double whole) { return m.held == 0 ? 500 + m.mass * 9.81 * .6 : m.moment * m.held / Math.max(.25, m.middle + (1 - m.middle) * whole) * m.weak; }

    private static long ask(Cells cells, int x, int y, int z, double peak, double impulse, double wx, double wy, double wz, boolean gas, int way) {
        Plate m = new Plate(cells.at(x, y, z), way);
        if (m.s.form() != Form.FIRM && peak > 0 && impulse > 0) measure(cells, x, y, z, m);
        return ask(m, peak, impulse, gas ? 1 : wx * DX[way] + wy * DY[way] + wz * DZ[way], gas);
    }

    private static long ask(Plate m, double peak, double impulse, double cos, boolean gas) {
        Stuff s = m.s;
        int way = m.way;
        if (s.form() == Form.FIRM || !(peak > 0) || !(impulse > 0)) return pack(false, way, 1 - s.cover(), 1 - s.cover(), 0);
        if (m.firm) return pack(false, way, 0, 0, 0);
        double p = gas ? peak : onFace(peak, cos), i = impulse * p / peak, resist = m.resist, mass = m.mass, limit = m.limit;
        if (m.plate) {
            resist = resist(m, whole(m, p, i));
            if (!gas && m.drain < SPAN && p > peak) {
                double lasts = 2 * i / p, drains = 3 * (m.drain - .5) / (SOUND * Math.sqrt(1 + 6 * peak / (7 * P0)));
                i = impulse + (i - impulse) * Math.min(1, drains / lasts);
            }
        }
        double was = m.was, moved = i * i * pulse(p / resist), needed = 2 * MOVING * mass * resist * limit * (1 - was);
        if (moved < needed) return pack(false, way, 1 - s.cover(), 1 - s.cover(), needed > 0 ? was + (1 - was) * moved / needed : 0);
        double speed = Math.min(FASTEST, Math.sqrt(moved - needed) / mass);
        double until = Math.sqrt(2 * s.opens() * mass / p) / (2 * i / p), leak = RUBBLE_LEAK * (1 - Math.sqrt(needed / moved));
        double open = 1 - s.cover() + s.cover() * Math.max(leak, 1 - until), late = 1 - s.cover() + s.cover() * Math.max(leak, until < 1 ? (1 - until) * (1 - until) : 0);
        return pack(true, way, open, late, speed);
    }

    /** The side the wave comes in by: of the faces turned to it and open, the most turned; none open, the most turned. */
    private static int faceWay(Cells cells, int x, int y, int z, double wx, double wy, double wz) {
        int best = -1, any = 0;
        double most = 0, turned = 0;
        for (int axis = 0; axis < 3; axis++) {
            double w = axis == 0 ? wx : axis == 1 ? wy : wz;
            int d = axis * 2 + (w < 0 ? 1 : 0);
            w = Math.abs(w);
            if (w > turned) {
                turned = w;
                any = d;
            }
            if (w > most && !cells.at(x - DX[d], y - DY[d], z - DZ[d]).solid()) {
                most = w;
                best = d;
            }
        }
        // a face hardly turned to the wave does not count as the way in
        return best < 0 || most < .2 && turned > .5 ? any : best;
    }

    /** Still gas: the thinnest way out. */
    private static int thinWay(Cells cells, int x, int y, int z) {
        for (int deep = 1; deep < DEEP; deep++) {
            for (int d = 0; d < 6; d++) {
                if (cells.at(x - DX[d], y - DY[d], z - DZ[d]).solid()) continue;
                if (!cells.at(x + DX[d] * deep, y + DY[d] * deep, z + DZ[d] * deep).solid()) return d;
            }
        }
        return 0;
    }

    /** Blocks along {@code d} to what holds the plate; negative: to its free edge. */
    private static int reach(Cells cells, int x, int y, int z, int d, int way, int layers, Stuff s, double own) {
        int nx = DX[way], ny = DY[way], nz = DZ[way];
        for (int k = 1; k <= SPAN; k++) {
            int cx = x + DX[d] * k, cy = y + DY[d] * k, cz = z + DZ[d] * k;
            Stuff c = cells.at(cx, cy, cz);
            if (c.form() == Form.FIRM) return k;
            // what is built stands in the ground, however soft it is
            if (c.natural() && !s.natural() && (cells.at(cx - nx, cy - ny, cz - nz).solid() || cells.at(cx + nx, cy + ny, cz + nz).solid())) return k;
            if (!c.plate() || c.bend() * c.thickness() * c.thickness() < own * .1) return -k;
            if (cells.at(cx - nx, cy - ny, cz - nz).plate() || cells.at(cx + nx * layers, cy + ny * layers, cz + nz * layers).plate()) return k;
        }
        return SPAN;
    }
}
