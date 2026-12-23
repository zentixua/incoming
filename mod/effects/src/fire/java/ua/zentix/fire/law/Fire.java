package ua.zentix.fire.law;

import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.jetbrains.annotations.Nullable;

/**
 * A fire among blocks: a block takes heat in, catches, its fuel runs down, it is left as char or is gone, embers cool. Heat goes on by the flame that
 * touches, by its glow over a gap, by the wind and by hot gas under a ceiling. Nothing here is told that it burns a house or a wood. The same blocks,
 * seed and calls burn the same; the outcome hardly depends on the length of a step.
 */
public final class Fire {
    /** Down, up, north, south, west, east: the order of {@code Direction}. */
    static final int[][] SIDES = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};

    /** Told when a block burnt through or its glass burst: it holds nothing and should go. */
    @FunctionalInterface
    public interface Gone {
        void gone(Cell cell);
    }

    /** Where a flame reaches and how much of its heat arrives: most above it, least below. */
    private record Reach(int x, int y, int z, double share, double far) {}

    private static final List<Reach> REACH = new ArrayList<>();

    static {
        for (int y = -1; y <= 3; y++) {
            for (int z = -3; z <= 3; z++) {
                for (int x = -3; x <= 3; x++) {
                    int r2 = x * x + y * y + z * z;
                    if (r2 == 0 || r2 > 10) continue;
                    double way = y > 0 ? 1 : y < 0 ? .32 : .8;
                    REACH.add(new Reach(x, y, z, .26 * way / (r2 * Math.sqrt(r2) * .5 + .5) * (r2 > 3 ? .45 : 1), Math.sqrt(r2)));
                }
            }
        }
    }

    /** Glow of one burning block a metre off, as a share of a touching flame's heat (game number: a wall 3 m off catches in still air, 4 m off does not). */
    private static final double GLOW = .045;
    private static final double FAR = 12;
    /** Seconds between two looks at rooms and at the glow: both change slowly. */
    private static final double SLOW = 3;

    private final Place place;
    private final Gone gone;
    private final long seed;
    private final Long2ObjectLinkedOpenHashMap<Cell> cells = new Long2ObjectLinkedOpenHashMap<>();
    private final Rooms rooms;
    private final Long2DoubleOpenHashMap glow = new Long2DoubleOpenHashMap();
    private double sinceSlow = SLOW;

    /** Wind over the place, m/s. */
    public double windX, windZ;
    /** How damp what grows here is: 0 a savanna, 1 a wet wood. */
    public double damp = .6;
    public boolean rain;

    public Fire(Place place, Gone gone, long seed) {
        this.place = place;
        this.gone = gone;
        this.seed = seed;
        rooms = new Rooms(place);
    }

    // ---- what is asked ----

    public Collection<Cell> cells() {
        return cells.values();
    }

    public @Nullable Cell at(int x, int y, int z) {
        return cells.get(Place.key(x, y, z));
    }

    /** Which of a cell's sides see air, bits in the order of {@code Direction}. */
    public int open(Cell c) {
        int open = 0;
        for (int s = 0; s < 6; s++) {
            Stuff there = place.at(c.x + SIDES[s][0], c.y + SIDES[s][1], c.z + SIDES[s][2]);
            if (there != null && !there.shuts) open |= 1 << s;
        }
        return open;
    }

    /** Heat of the smoke a head at this place would be in; 0: the air is good. */
    public double smoke(int x, int y, int z) {
        return rooms.gas.get(Place.key(x, y, z));
    }

    // ---- what is done to it ----

    public void light(int x, int y, int z) {
        Cell c = cell(x, y, z);
        if (c == null || !c.stuff.fuel() || c.stage == Cell.Stage.BURNT) return;
        c.stage = Cell.Stage.BURNS;
        c.heat = 1;
        c.ember = 1;
    }

    /** Heat from outside; {@code much}: seconds of a touching flame. */
    public void warm(int x, int y, int z, double much) {
        Cell c = cell(x, y, z);
        if (c == null || !c.stuff.fuel()) return;
        c.heat += much * (1 - c.wet) * dampness(c) / c.stuff.catches;
        if (c.heat > 1) light(x, y, z);
    }

    /** Water, 0..1 of what soaks a block; three quarters put it out. */
    public void douse(int x, int y, int z, double water) {
        Cell c = cell(x, y, z);
        if (c != null) c.wet = Math.min(1, c.wet + water);
    }

    /** Smoke went by. */
    void soot(int x, int y, int z, double much) {
        Cell c = cell(x, y, z);
        if (c != null) c.soot = Math.min(1, c.soot + much);
    }

    /** Another part took the block away: its fire goes along. */
    public @Nullable Cell take(int x, int y, int z) {
        return cells.remove(Place.key(x, y, z));
    }

    /** What was taken came to lie here and burns on. */
    public void lay(int x, int y, int z, Cell was) {
        cells.put(Place.key(x, y, z), was.at(x, y, z));
    }

    // ---- the law ----

    /** Moves on by {@code dt} seconds, at most one or so. True while anything burns or glows. */
    public boolean step(double dt) {
        List<Cell> burning = new ArrayList<>();
        for (Cell c : cells.values()) if (c.stage == Cell.Stage.BURNS) burning.add(c);
        double wind = Math.hypot(windX, windZ);
        for (Cell b : burning) touch(b, wind, dt);
        if ((sinceSlow += dt) >= SLOW) {
            rooms.find(this, burning, sinceSlow);
            glow(burning, wind);
            sinceSlow = 0;
        }
        boolean lives = false;
        for (Cell c : new ArrayList<>(cells.values())) {
            if (c.rests() && glow.get(Place.key(c.x, c.y, c.z)) == 0 && rooms.gas.isEmpty()) {
                // a block that cooled down unharmed is forgotten
                if (c.charred < .02 && c.soot < .02 && c.wet <= 0) cells.remove(Place.key(c.x, c.y, c.z));
                else c.wet = Math.max(0, c.wet - dt * .004);
                continue;
            }
            change(c, dt);
            lives |= c.stage == Cell.Stage.BURNS || c.ember > 0;
        }
        return lives;
    }

    private @Nullable Cell cell(int x, int y, int z) {
        long key = Place.key(x, y, z);
        Cell c = cells.get(key);
        if (c != null) return c;
        Stuff s = place.at(x, y, z);
        if (s == null || s == Stuff.AIR) return null;
        c = new Cell(x, y, z, s, s == Stuff.LEAVES || s == Stuff.GRASS || s == Stuff.LOG && grows(x, y, z));
        cells.put(key, c);
        return c;
    }

    /** A trunk is a log with leaves over it; a post of a house has none. */
    private boolean grows(int x, int y, int z) {
        for (int k = 1; k <= 14; k++) {
            Stuff s = place.at(x, y + k, z);
            if (s != Stuff.LOG) return s == Stuff.LEAVES;
        }
        return false;
    }

    /** What the flames of one block give to those they touch. */
    private void touch(Cell b, double wind, double dt) {
        double much = b.stuff == Stuff.LEAVES ? .8 : b.stuff == Stuff.GRASS ? .5 : 1;
        for (Reach r : REACH) {
            Cell o = cell(b.x + r.x, b.y + r.y, b.z + r.z);
            if (o == null || !o.stuff.fuel() || o.stage == Cell.Stage.BURNS || o.stage == Cell.Stage.BURNT) continue;
            double lean = wind < .1 ? 1 : Math.max(.03, 1 + (r.x * windX + r.z * windZ) / wind / r.far * Math.min(1.5, wind * .28));
            o.in += r.share * lean * much;
        }
        for (int up = 1; up <= 3; up++) soot(b.x, b.y + up, b.z, dt * .012 * b.flames() / up);
    }

    /**
     * What a big fire does over a gap: its flames glow on whatever faces them, by their heat and the square of the distance; wind lays them over. A block
     * loses its warmth, so a small or a far fire never lights it: there is a distance at which a neighbour is safe.
     */
    private void glow(List<Cell> burning, double wind) {
        Long2ObjectLinkedOpenHashMap<double[]> fires = new Long2ObjectLinkedOpenHashMap<>();
        glow.clear();
        for (Cell b : burning) {
            double f = b.flames();
            if (f <= 0 || open(b) == 0) continue;
            double[] s = fires.computeIfAbsent(Place.key(b.x >> 2, b.y >> 2, b.z >> 2), k -> new double[4]);
            s[0] += b.x * f;
            s[1] += b.y * f;
            s[2] += b.z * f;
            s[3] += f;
        }
        for (double[] s : fires.values()) if (s[3] >= 3) glow(s[0] / s[3], s[1] / s[3] + 1, s[2] / s[3], s[3], wind);
    }

    private void glow(double x, double y, double z, double flames, double wind) {
        int r = (int) Math.min(FAR, Math.sqrt(GLOW * flames / .004)), cx = (int) Math.round(x), cy = (int) Math.round(y), cz = (int) Math.round(z);
        for (int bx = cx - r; bx <= cx + r; bx++) {
            for (int bz = cz - r; bz <= cz + r; bz++) {
                for (int by = cy - r / 2; by <= cy + r; by++) {
                    double dx = bx - x, dy = by - y, dz = bz - z, d2 = dx * dx + dy * dy + dz * dz;
                    // nearer than 3 m the flames touch
                    if (d2 < 9 || d2 > r * r) continue;
                    Stuff s = place.at(bx, by, bz);
                    if (s == null || !s.fuel() || !faces(bx, by, bz, dx, dy, dz)) continue;
                    double lean = wind < .1 ? 1 : Math.max(.2, 1 + (dx * windX + dz * windZ) / wind / Math.sqrt(d2) * Math.min(2.5, wind * .3));
                    if (cell(bx, by, bz) != null) glow.addTo(Place.key(bx, by, bz), GLOW * flames * lean / d2);
                }
            }
        }
    }

    /** Whether the side that looks to the fire is open. */
    private boolean faces(int x, int y, int z, double dx, double dy, double dz) {
        double ax = Math.abs(dx), ay = Math.abs(dy), az = Math.abs(dz);
        Stuff front;
        if (ax >= ay && ax >= az) front = place.at(x - (int) Math.signum(dx), y, z);
        else if (ay >= az) front = place.at(x, y - (int) Math.signum(dy), z);
        else front = place.at(x, y, z - (int) Math.signum(dz));
        return front != null && !front.shuts;
    }

    private void change(Cell c, double dt) {
        double in = c.in;
        c.in = 0;
        c.wet = Math.max(0, c.wet - dt * .004);
        if (rain && !rooms.covered(c.x, c.y, c.z)) c.wet = Math.min(1, c.wet + dt * .05);
        if (c.stuff == Stuff.GLASS) {
            glass(c, in, dt);
            return;
        }
        if (!c.stuff.fuel()) return;
        switch (c.stage) {
            case WHOLE, SMOULDERS -> {
                boolean open = open(c) != 0;
                double q = open ? in + glow.get(Place.key(c.x, c.y, c.z)) + Math.max(0, gas(c) - .42) * 1.1 : in * .25;
                c.heat = Math.max(0, c.heat + dt * (q * (1 - c.wet) * dampness(c) / c.stuff.catches - .012 * c.heat));
                c.stage = c.heat > .45 ? Cell.Stage.SMOULDERS : Cell.Stage.WHOLE;
                c.charred = Math.max(c.charred, Cell.rise(.3, 1, c.heat) * .55);
                // shut in on all sides it only smoulders
                if (c.heat > 1 && open) light(c.x, c.y, c.z);
            }
            case BURNS -> {
                c.fuel -= dt / c.stuff.burns * (1 - .8 * c.wet) * (.75 + .5 * chance(c, 1));
                c.charred = Math.max(c.charred, .55 + .45 * Cell.rise(1, .35, c.fuel));
                if (c.wet > .75) {
                    c.stage = Cell.Stage.BURNT;
                    c.ember = .25;
                } else if (c.fuel <= 0) {
                    if (chance(c, 2) < c.stuff.stays) {
                        c.stage = Cell.Stage.BURNT;
                        c.charred = 1;
                    } else {
                        go(c);
                    }
                }
            }
            case BURNT -> c.ember = Math.max(0, c.ember - dt * (.007 + .004 * chance(c, 3)));
        }
    }

    private void glass(Cell c, double in, double dt) {
        c.heat += dt * .35 * Math.max(0, Math.max(gas(c) - .3, (in - .5) * .2));
        if (c.heat > 1) go(c);
    }

    private void go(Cell c) {
        cells.remove(Place.key(c.x, c.y, c.z));
        gone.gone(c);
    }

    /** The hottest gas at its sides. */
    private double gas(Cell c) {
        double hot = 0;
        for (int[] s : SIDES) hot = Math.max(hot, rooms.gas.get(Place.key(c.x + s[0], c.y + s[1], c.z + s[2])));
        return hot;
    }

    /** What sap leaves of the heat: dry leaves flare up, wet ones hardly catch. */
    private double dampness(Cell c) {
        if (!c.alive) return 1;
        return c.stuff == Stuff.LOG ? 1 - .9 * damp : damp < .5 ? 3 - 4 * damp : 1.8 - 1.7 * damp;
    }

    /** 0..1, the same for a place, a question and a fire. */
    private double chance(Cell c, int what) {
        long h = (Place.key(c.x, c.y, c.z) + seed * 31 + what) * 0x9E3779B97F4A7C15L;
        h ^= h >>> 32;
        h *= 0xD6E8FEB86659FD93L;
        return (h >>> 40) / (double) (1 << 24);
    }
}
