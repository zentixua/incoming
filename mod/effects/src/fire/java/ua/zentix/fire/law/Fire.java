package ua.zentix.fire.law;

import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.function.IntConsumer;
import org.jetbrains.annotations.Nullable;

/**
 * A fire among blocks: a block takes heat in, catches, its fuel runs down, it is left as char or is gone, embers cool. Heat goes on by the flame that
 * touches, by its glow over a gap, by the wind and by hot gas under a ceiling. Nothing here is told that it burns a house or a wood. The same blocks,
 * seed and calls burn the same; the outcome hardly depends on the length of a step.
 */
public final class Fire {
    /** Down, up, north, south, west, east: the order of {@code Direction}. */
    static final int[][] SIDES = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};

    /** Whoever carries the outcome into a world. Called in the middle of a step: write down, do not change the fire. */
    @FunctionalInterface
    public interface Told {
        /** It burnt through or its glass burst: it holds nothing. From now on its {@link Place} must answer air. */
        void gone(Cell cell);

        /** {@link Cell#looks} is another now, or the cell is new. */
        default void changed(Cell cell) {}

        /** No longer a cell of this fire. */
        default void forgotten(Cell cell) {}

        /** It burns and is put out with all others ({@link Fire#out()}). */
        default void out(Cell cell) {}

        /** Whether fire of this number passes from block to block; else only what was lit burns. */
        default boolean spreads(int by) {
            return true;
        }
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
    /**
     * How fast fuel goes where no other flame feeds this one: a small fire burns slowly. Game number: the least with which one block of boards or logs lights the
     * next before it is burnt out, whatever its chance; without it every other fire lit at one block dies.
     */
    private static final double ALONE = .6;
    /** What falls burning off a block that burnt through: up to so much of the heat that lights a block, by its chance. Game number: a fire on a roof comes down into the house. */
    private static final double BRAND = 1.6;
    /** Seconds between two looks at rooms, at the glow and at what stands round a flame: all change slowly. */
    private static final double SLOW = 3;

    private final Place place;
    private final Told told;
    private final long seed;
    private final Long2ObjectLinkedOpenHashMap<Cell> cells = new Long2ObjectLinkedOpenHashMap<>();
    /** Those something happens to; a burnt wood costs nothing once it is cold. */
    private final List<Cell> active = new ArrayList<>();
    private final Rooms rooms;
    private Long2DoubleOpenHashMap glow = new Long2DoubleOpenHashMap();
    private double sinceSlow = SLOW;

    // ---- the step under way ----
    private enum Work {NONE, OUT, TOUCH, ROOMS, GATHER, GLOW, CHANGE}

    /** Cells of one unit of work: some tens of microseconds. */
    private static final int UNIT = 64;
    private Work work = Work.NONE;
    /** The next step begins with putting all of it out. */
    private boolean outs;
    private double dt;
    private int next, count, kept;
    /** Of the last step done; {@code living}: of the one under way. */
    private boolean lives, living;
    private final List<Cell> burning = new ArrayList<>();
    private final double[] lean = new double[REACH.size()];
    private Long2ObjectLinkedOpenHashMap<Glow> together = new Long2ObjectLinkedOpenHashMap<>();
    private final List<Glow> glows = new ArrayList<>();
    private Long2DoubleOpenHashMap glowing = glow;

    /** Flames that stand together, as one. */
    private static final class Glow {
        double x, y, z, flames;
        int by;
    }

    /** Wind over the place, m/s. */
    public double windX, windZ;
    /** How damp what grows is where {@link Place#damp} knows no better: 0 a savanna, 1 a wet wood. */
    public double damp = .6;
    public boolean rain;
    /** Nothing catches; {@link #out} puts out what burns. */
    public boolean off;

    public Fire(Place place, Told told, long seed) {
        this.place = place;
        this.told = told;
        this.seed = seed;
        rooms = new Rooms(place);
    }

    // ---- what is asked ----

    public Collection<Cell> cells() {
        return Collections.unmodifiableCollection(cells.values());
    }

    /** Those that burn, between two steps. */
    public List<Cell> burning() {
        List<Cell> all = new ArrayList<>();
        for (Cell c : active) if (!c.dead && c.stage == Cell.Stage.BURNS) all.add(c);
        return all;
    }

    /** The numbers something is still going on by, between two steps: whatever can light or burn through next. */
    public void acting(IntConsumer by) {
        for (Cell c : active) if (!c.dead) by.accept(c.by);
        for (Rooms.Room r : rooms.gas.values()) by.accept(r.by());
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

    /** Heat of the smoke a head at this point is in; 0: the air is good. */
    public double smoke(double x, double y, double z) {
        return rooms.at(x, y, z);
    }

    // ---- what is done to it ----

    /** @param by a number for who is behind it, handed on to all it lights */
    public void light(int x, int y, int z, int by) {
        Cell c = cell(x, y, z);
        if (c == null || !c.stuff.fuel() || c.stage == Cell.Stage.BURNT) return;
        if (c.stage != Cell.Stage.BURNS) c.by = by;
        light(c);
    }

    private void light(Cell c) {
        if (off) {
            c.heat = 0;
            return;
        }
        c.stage = Cell.Stage.BURNS;
        c.heat = 1;
        c.ember = 1;
        wake(c);
        tell(c);
    }

    /** Heat from outside; {@code much}: seconds of a touching flame. */
    public void warm(int x, int y, int z, double much, int by) {
        Cell c = cell(x, y, z);
        if (c == null || !c.stuff.fuel() || c.stage == Cell.Stage.BURNS || c.stage == Cell.Stage.BURNT) return;
        c.heat += much * (1 - c.wet) * dampness(c) / c.stuff.catches;
        c.by = by;
        wake(c);
        if (c.heat > 1) light(c);
    }

    /** Water, 0..1 of what soaks a block; three quarters put it out. */
    public void douse(int x, int y, int z, double water) {
        Cell c = cell(x, y, z);
        if (c == null || c.stuff == Stuff.POOL) return;
        c.wet = Math.min(1, c.wet + water);
        wake(c);
    }

    /** Burning fuel comes to lie in a place of air, enough for {@code seconds}: it lights what is round it, and water does not put it out. */
    public void pour(int x, int y, int z, double seconds, int by) {
        if (off || place.at(x, y, z) != Stuff.AIR) return;
        Cell c = cells.get(Place.key(x, y, z));
        if (c == null || c.stuff != Stuff.POOL) {
            c = new Cell(x, y, z, Stuff.POOL, false);
            c.fuel = 0;
            set(c);
        }
        c.stage = Cell.Stage.BURNS;
        c.fuel = Math.min(1, c.fuel + seconds / Stuff.POOL.burns);
        c.by = by;
        tell(c);
        // grass under it is gone at once, and the fuel sinks to the soil
        if (place.at(x, y - 1, z) == Stuff.GRASS) light(x, y - 1, z, by);
    }

    /** All of it goes out as the next step begins, a part at a time like the rest of the step; what has charred stays so. */
    public void out() {
        outs = true;
        // the glow and the gas of its rooms are looked at anew in that step, and are gone
        sinceSlow = SLOW;
    }

    /** A short gust: what has just caught goes out, a flame that has hold does not. Fuel that lies burning is no candle. */
    public void puff(int x, int y, int z) {
        Cell c = cells.get(Place.key(x, y, z));
        if (c != null && c.stage == Cell.Stage.BURNS && c.stuff != Stuff.POOL && c.flames() < .6) out(c);
    }

    /** It goes out at once, blown or put out; what has charred stays so. */
    public void out(int x, int y, int z) {
        Cell c = cells.get(Place.key(x, y, z));
        if (c != null) out(c);
    }

    private void out(Cell c) {
        c.out();
        if (c.stuff == Stuff.POOL) take(c.x, c.y, c.z);
        else tell(c);
    }

    /** Smoke went by. */
    void soot(int x, int y, int z, double much) {
        Cell c = cell(x, y, z);
        if (c == null) return;
        c.soot = Math.min(1, c.soot + much);
        tell(c);
    }

    /** Another part took the block away: its fire goes along. Also for a block that is no longer there. */
    public @Nullable Cell take(int x, int y, int z) {
        Cell c = cells.remove(Place.key(x, y, z));
        if (c != null) drop(c);
        return c;
    }

    /** What was taken came to lie here and burns on. */
    public void lay(int x, int y, int z, Cell was) {
        set(was.at(x, y, z));
    }

    /** A cell from a save. Give them back in the order of {@link #cells}: the fire then goes on as it would have. */
    public void put(Cell.Saved saved) {
        set(Cell.of(saved));
    }

    private void set(Cell c) {
        Cell was = cells.put(Place.key(c.x, c.y, c.z), c);
        if (was != null) drop(was);
        if (c.alive) c.damp = place.damp(c.x, c.y, c.z, damp);
        wake(c);
    }

    private void drop(Cell c) {
        c.dead = true;
        told.forgotten(c);
    }

    private void tell(Cell c) {
        int looks = c.looks();
        if (looks == c.shown) return;
        c.shown = looks;
        told.changed(c);
    }

    // ---- the law ----

    /** Moves on by {@code seconds}, at most one or so. True while anything burns or glows. */
    public boolean step(double seconds) {
        begin(seconds);
        while (!work()) {}
        return lives;
    }

    /** Starts a step to be done in parts by {@link #work}. */
    public void begin(double seconds) {
        if (work != Work.NONE) throw new IllegalStateException("the last step is not done");
        dt = seconds;
        sinceSlow += dt;
        double wind = Math.hypot(windX, windZ);
        for (int i = 0; i < lean.length; i++) {
            Reach r = REACH.get(i);
            lean[i] = r.share * (wind < .1 ? 1 : Math.max(.03, 1 + (r.x * windX + r.z * windZ) / wind / r.far * Math.min(1.5, wind * .28)));
        }
        burning.clear();
        living = false;
        start(outs ? Work.OUT : Work.TOUCH);
    }

    private void start(Work what) {
        work = what;
        next = kept = 0;
        count = what == Work.ROOMS || what == Work.GATHER ? burning.size() : what == Work.GLOW ? glows.size() : active.size();
    }

    /** Whether a step is under way. */
    public boolean busy() {
        return work != Work.NONE;
    }

    /** Whether a step would change anything; smoke of a fire that is gone still has to go. */
    public boolean idle() {
        return active.isEmpty() && rooms.gas.isEmpty() && glow.isEmpty();
    }

    /** Whether anything burnt or glowed in the last step. */
    public boolean lives() {
        return lives;
    }

    /** Does a small part of the step; true: the step is done. How it is cut up changes nothing. */
    public boolean work() {
        switch (work) {
            case NONE -> {
                return true;
            }
            case OUT -> {
                for (int end = Math.min(count, next + UNIT); next < end; next++) {
                    Cell c = active.get(next);
                    if (c.dead) continue;
                    if (c.stage == Cell.Stage.BURNS) told.out(c);
                    out(c);
                }
                if (next < count) return false;
                outs = false;
                start(Work.TOUCH);
            }
            case TOUCH -> {
                for (int end = Math.min(count, next + UNIT); next < end; next++) {
                    Cell c = active.get(next);
                    if (c.dead || c.stage != Cell.Stage.BURNS || place.at(c.x, c.y, c.z) == null) continue;
                    burning.add(c);
                    touch(c);
                }
                if (next < count) return false;
                if (sinceSlow < SLOW) {
                    start(Work.CHANGE);
                } else {
                    rooms.begin();
                    start(Work.ROOMS);
                }
            }
            case ROOMS -> {
                // one room at a time
                while (next < count) if (rooms.beside(this, burning.get(next++), sinceSlow)) return false;
                rooms.end();
                together = new Long2ObjectLinkedOpenHashMap<>();
                start(Work.GATHER);
            }
            case GATHER -> {
                for (int end = Math.min(count, next + UNIT); next < end; next++) gather(burning.get(next));
                if (next < count) return false;
                glows.clear();
                for (Glow g : together.values()) if (g.flames >= 3) glows.add(g);
                glowing = new Long2DoubleOpenHashMap();
                start(Work.GLOW);
            }
            case GLOW -> {
                if (next < count) {
                    glow(glows.get(next++));
                    return false;
                }
                glow = glowing;
                sinceSlow = 0;
                start(Work.CHANGE);
            }
            case CHANGE -> {
                for (int end = Math.min(count, next + UNIT); next < end; next++) {
                    Cell c = active.get(next);
                    if (!c.dead) change(c);
                    if (!c.dead && c.active) active.set(kept++, c);
                }
                if (next < count) return false;
                // those woken meanwhile stand behind
                active.subList(kept, count).clear();
                work = Work.NONE;
                lives = living;
                return true;
            }
        }
        return false;
    }

    /** Null: nothing that takes heat or soot, or not known now. */
    private @Nullable Cell cell(int x, int y, int z) {
        long key = Place.key(x, y, z);
        Cell c = cells.get(key);
        if (c != null) return c;
        Stuff s = place.at(x, y, z);
        if (s == null || s == Stuff.AIR || s == Stuff.HOLDS || s == Stuff.WATER) return null;
        boolean alive = s == Stuff.LEAVES || s == Stuff.GRASS;
        if (s == Stuff.LOG) {
            Boolean grows = grows(x, y, z);
            if (grows == null) return null;
            alive = grows;
        }
        c = new Cell(x, y, z, s, alive);
        if (alive) c.damp = place.damp(x, y, z, damp);
        cells.put(key, c);
        wake(c);
        return c;
    }

    private void wake(Cell c) {
        if (c.active) return;
        c.active = true;
        active.add(c);
    }

    /** A trunk is a log with leaves over it; a post of a house has none. Null: what is over it is not known. */
    private @Nullable Boolean grows(int x, int y, int z) {
        for (int k = 1; k <= 14; k++) {
            Stuff s = place.at(x, y + k, z);
            if (s == null) return null;
            if (s != Stuff.LOG) return s == Stuff.LEAVES;
        }
        return false;
    }

    /** What the flames of one block give to those they touch. */
    private void touch(Cell b) {
        if (b.near == null || (b.look -= dt) <= 0) look(b);
        double much = b.stuff == Stuff.LEAVES ? .8 : b.stuff == Stuff.GRASS ? .5 : 1, beside = 0;
        boolean spreads = told.spreads(b.by);
        for (int i = 0; i < b.near.length; i++) {
            Cell o = b.near[i];
            if (!o.dead && o.stage == Cell.Stage.BURNS) beside += REACH.get(b.way[i]).share;
            if (!spreads || o.dead || o.stage == Cell.Stage.BURNS || o.stage == Cell.Stage.BURNT) continue;
            // fuel lies on what is under it: its flame touches that
            double all = b.stuff == Stuff.POOL && REACH.get(b.way[i]).y < 0 ? 3 * much : much;
            o.in += (b.still ? REACH.get(b.way[i]).share : lean[b.way[i]]) * all;
            o.by = b.by;
            wake(o);
        }
        b.alone = beside < .08;
        for (int up = 1; up <= 3; up++) soot(b.x, b.y + up, b.z, dt * .012 * b.flames() / up);
    }

    /** Finds what the flames of a block reach: they go round wood, which burns itself, but not through stone or a whole pane. */
    private void look(Cell b) {
        List<Cell> near = new ArrayList<>();
        int[] way = new int[REACH.size()];
        for (int i = 0; i < way.length; i++) {
            Reach r = REACH.get(i);
            Stuff s = place.at(b.x + r.x, b.y + r.y, b.z + r.z);
            if (s == null || !s.fuel() && s != Stuff.GLASS || walled(b, r)) continue;
            Cell o = cell(b.x + r.x, b.y + r.y, b.z + r.z);
            if (o == null) continue;
            way[near.size()] = i;
            near.add(o);
        }
        b.still = true;
        for (int[] d : SIDES) {
            Stuff s = place.at(b.x + d[0], b.y + d[1], b.z + d[2]);
            if (s == Stuff.WATER && b.stuff != Stuff.POOL) b.wet = 1;
            else if (s != null && !s.shuts && !rooms.covered(b.x + d[0], b.y + d[1], b.z + d[2])) b.still = false;
        }
        b.near = near.toArray(Cell[]::new);
        b.way = way;
        b.look = SLOW;
    }

    private boolean walled(Cell b, Reach r) {
        int n = Math.max(Math.abs(r.x), Math.max(Math.abs(r.y), Math.abs(r.z)));
        // round a corner: open by any of the ways
        if (n == 1) return r.far > 1 && (r.x == 0 || wall(b.x + r.x, b.y, b.z)) && (r.y == 0 || wall(b.x, b.y + r.y, b.z)) && (r.z == 0 || wall(b.x, b.y, b.z + r.z));
        for (int i = 1; i < n; i++) if (wall(b.x + Math.round((float) r.x * i / n), b.y + Math.round((float) r.y * i / n), b.z + Math.round((float) r.z * i / n))) return true;
        return false;
    }

    private boolean wall(int x, int y, int z) {
        Stuff s = place.at(x, y, z);
        return s != null && s.shuts && !s.fuel();
    }

    private void gather(Cell b) {
        double f = b.flames();
        if (b.dead || f <= 0 || open(b) == 0 || !told.spreads(b.by)) return;
        // a town in flames is seen more coarsely than a house
        int size = burning.size() > 2000 ? 3 : 2;
        Glow g = together.computeIfAbsent(Place.key(b.x >> size, b.y >> size, b.z >> size), k -> new Glow());
        g.x += b.x * f;
        g.y += b.y * f;
        g.z += b.z * f;
        g.flames += f;
        g.by = b.by;
    }

    /**
     * What a big fire does over a gap: its flames glow on whatever faces them, by their heat and the square of the distance; wind lays them over. A block
     * loses its warmth, so a small or a far fire never lights it: there is a distance at which a neighbour is safe.
     */
    private void glow(Glow g) {
        double wind = Math.hypot(windX, windZ), x = g.x / g.flames, y = g.y / g.flames + 1, z = g.z / g.flames;
        int r = (int) Math.min(FAR, Math.sqrt(GLOW * g.flames / .004)), cx = (int) Math.round(x), cy = (int) Math.round(y), cz = (int) Math.round(z);
        for (int bx = cx - r; bx <= cx + r; bx++) {
            for (int bz = cz - r; bz <= cz + r; bz++) {
                double dx = bx - x, dz = bz - z, flat = dx * dx + dz * dz;
                if (flat > r * r) continue;
                for (int by = cy - r / 2; by <= cy + r; by++) {
                    double dy = by - y, d2 = flat + dy * dy;
                    // nearer than 3 m the flames touch
                    if (d2 < 9 || d2 > r * r) continue;
                    Stuff s = place.at(bx, by, bz);
                    if (s == null || !s.fuel() || !faces(bx, by, bz, dx, dy, dz)) continue;
                    Cell c = cell(bx, by, bz);
                    if (c == null || c.stage == Cell.Stage.BURNS || c.stage == Cell.Stage.BURNT) continue;
                    double over = wind < .1 ? 1 : Math.max(.2, 1 + (dx * windX + dz * windZ) / wind / Math.sqrt(d2) * Math.min(2.5, wind * .3));
                    glowing.addTo(Place.key(bx, by, bz), GLOW * g.flames * over / d2);
                    c.by = g.by;
                    wake(c);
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

    private void change(Cell c) {
        double in = c.in;
        c.in = 0;
        Stuff now = place.at(c.x, c.y, c.z);
        if (now == null) {
            // not in memory: all of it waits, what burns too
            living |= c.stage == Cell.Stage.BURNS;
            // one only warm is not worth waiting for
            if (c.shown == 0 && c.stage != Cell.Stage.BURNS) take(c.x, c.y, c.z);
            return;
        }
        if (!c.stuff.fits(now)) {
            take(c.x, c.y, c.z);
            return;
        }
        if (c.stuff == Stuff.POOL) {
            pool(c);
            return;
        }
        double warmth = c.stuff.fuel() || c.stuff == Stuff.GLASS ? glow.get(Place.key(c.x, c.y, c.z)) : 0, gas = gas(c);
        if (in == 0 && warmth == 0 && gas < .3 && c.rests()) {
            c.active = false;
            // a block that cooled down unharmed is forgotten
            if (c.charred < .02 && c.soot < .02 && c.fuel > .98) take(c.x, c.y, c.z);
            return;
        }
        if (rain && place.rains(c.x, c.y, c.z) && !rooms.covered(c.x, c.y, c.z)) c.wet = Math.min(1, c.wet + dt * .05);
        if (c.stuff == Stuff.GLASS) glass(c, in, gas);
        else if (c.stuff.fuel()) burn(c, in, warmth, gas);
        c.wet = Math.max(0, c.wet - dt * .004);
        if (c.dead) return;
        tell(c);
        living |= c.stage == Cell.Stage.BURNS || c.ember > 0;
    }

    private void pool(Cell c) {
        c.in = 0;
        double was = c.fuel;
        c.fuel -= dt / c.stuff.burns;
        // it looks the same for minutes, but a save must know how much is left
        if ((int) (was * 100) != (int) (c.fuel * 100)) told.changed(c);
        Stuff under = place.at(c.x, c.y - 1, c.z);
        if (c.fuel <= 0) {
            take(c.x, c.y, c.z);
        } else if (under == Stuff.AIR) {
            // what it lay on is gone
            take(c.x, c.y, c.z);
            pour(c.x, c.y - 1, c.z, c.fuel * c.stuff.burns, c.by);
        } else {
            tell(c);
        }
        living = true;
    }

    private void burn(Cell c, double in, double warmth, double gas) {
        if (c.stage == Cell.Stage.BURNS) {
            c.fuel -= dt / c.stuff.burns * (c.alone ? ALONE : 1) * (1 - .8 * c.wet) * (.75 + .5 * chance(c, 1));
            c.charred = Math.max(c.charred, .55 + .45 * Cell.rise(1, .35, c.fuel));
            if (c.fuel <= 0) {
                if (chance(c, 2) < c.stuff.stays) {
                    c.stage = Cell.Stage.BURNT;
                    c.charred = 1;
                    c.near = null;
                } else {
                    go(c);
                    if (c.stuff != Stuff.LEAVES && c.stuff != Stuff.GRASS) fall(c);
                }
            } else if (c.wet >= .7) {
                // put out: what is left of it still holds, and can burn again when it is dry
                c.stage = Cell.Stage.WHOLE;
                c.heat = 0;
                c.ember = .25;
                c.near = null;
            }
            return;
        }
        c.ember = Math.max(0, c.ember - dt * (.007 + .004 * chance(c, 3)));
        if (c.stage == Cell.Stage.BURNT) return;
        boolean open = open(c) != 0;
        double q = in * .25;
        if (open) {
            q = in + warmth;
            Rooms.Room r = gas > .42 ? lights(c) : null;
            if (r != null) {
                q += (r.lights() - .42) * 1.1;
                if (in == 0) c.by = r.by();
            }
        }
        c.heat = Math.max(0, c.heat + dt * (q * (1 - c.wet) * dampness(c) / c.stuff.catches - .012 * c.heat));
        c.stage = c.heat > .45 ? Cell.Stage.SMOULDERS : Cell.Stage.WHOLE;
        c.charred = Math.max(c.charred, Cell.rise(.3, 1, c.heat) * .55);
        // shut in on all sides it only smoulders
        if (c.heat > 1 && open) light(c);
    }

    private void glass(Cell c, double in, double gas) {
        c.heat = Math.max(0, c.heat + dt * (.35 * Math.max(0, Math.max(gas - .3, (in - .4) * .8)) - .012 * c.heat));
        if (c.heat > 1) go(c);
    }

    private void go(Cell c) {
        take(c.x, c.y, c.z);
        told.gone(c);
    }

    /** What is left of a block burning through falls and lies burning on what is under it: the way of a fire down. */
    private void fall(Cell c) {
        if (!told.spreads(c.by)) return;
        int y = c.y - 1;
        while (y > c.y - FAR && place.at(c.x, y, c.z) == Stuff.AIR) y--;
        Cell o = cell(c.x, y, c.z);
        if (o == null || !o.stuff.fuel() || o.stage == Cell.Stage.BURNS || o.stage == Cell.Stage.BURNT) return;
        warm(c.x, y, c.z, BRAND * chance(c, 4) * o.stuff.catches, c.by);
    }

    /** The hottest gas at its sides. */
    private double gas(Cell c) {
        if (rooms.gas.isEmpty()) return 0;
        double hot = 0;
        for (int[] s : SIDES) {
            Rooms.Room r = rooms.gas.get(Place.key(c.x + s[0], c.y + s[1], c.z + s[2]));
            if (r != null) hot = Math.max(hot, r.heat());
        }
        return hot;
    }

    /** The room at its sides whose gas lights it the soonest; null: none is hot enough by fires that may spread. */
    private Rooms.@Nullable Room lights(Cell c) {
        Rooms.Room most = null;
        for (int[] s : SIDES) {
            Rooms.Room r = rooms.gas.get(Place.key(c.x + s[0], c.y + s[1], c.z + s[2]));
            if (r != null && r.lights() > (most == null ? .42 : most.lights())) most = r;
        }
        return most;
    }

    boolean spreads(int by) {
        return told.spreads(by);
    }

    /** What sap leaves of the heat: dry leaves flare up, wet ones hardly catch. */
    private double dampness(Cell c) {
        if (!c.alive) return 1;
        return c.stuff == Stuff.LOG ? 1 - .9 * c.damp : c.damp < .5 ? 3 - 4 * c.damp : 1.8 - 1.7 * c.damp;
    }

    /** 0..1, the same for a place, a question and a fire. */
    private double chance(Cell c, int what) {
        long h = (Place.key(c.x, c.y, c.z) * 31 + seed) * 31 + what;
        h *= 0x9E3779B97F4A7C15L;
        h ^= h >>> 32;
        h *= 0xD6E8FEB86659FD93L;
        return (h >>> 40) / (double) (1 << 24);
    }
}
