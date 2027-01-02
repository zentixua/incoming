package ua.zentix.fire.law;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Arrays;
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

        /** Marked too faintly to be seen, and never told of: kept as it lies, until its chunk goes. */
        default void faint(Cell cell) {}

        /** No longer a cell of this fire. */
        default void forgotten(Cell cell) {}

        /** It burns and is put out with all others ({@link Fire#out()}). */
        default void out(Cell cell) {}

        /** Whether fire of this number passes from block to block; else only what was lit burns. */
        default boolean spreads(int by) {
            return true;
        }
    }

    /**
     * Where a flame reaches and how far that is.
     *
     * @param past places of the reach on its way there, by their numbers: a wall in any of them stops it; {@code round} a corner, only walls in all of them do
     */
    private record Reach(int x, int y, int z, double far, int[] past, boolean round) {}

    private static final Reach[] REACH;
    /** How much of its heat arrives there: most above it, least below. */
    private static final double[] SHARE;

    /** The sides of a block among them, in the order of {@link #SIDES}. */
    private static final int[] BESIDE;

    static {
        List<int[]> places = new ArrayList<>();
        for (int y = -1; y <= 3; y++) {
            for (int z = -3; z <= 3; z++) {
                for (int x = -3; x <= 3; x++) if (x * x + y * y + z * z <= 10 && (x | y | z) != 0) places.add(new int[]{x, y, z});
            }
        }
        REACH = places.stream().map(p -> reach(places, p[0], p[1], p[2])).toArray(Reach[]::new);
        SHARE = places.stream().mapToDouble(p -> {
            int r2 = p[0] * p[0] + p[1] * p[1] + p[2] * p[2];
            double way = p[1] > 0 ? 1 : p[1] < 0 ? .32 : .8;
            return .26 * way / (r2 * Math.sqrt(r2) * .5 + .5) * (r2 > 3 ? .45 : 1);
        }).toArray();
        BESIDE = Arrays.stream(SIDES).mapToInt(d -> number(places, d)).toArray();
    }

    private static int number(List<int[]> places, int... p) {
        for (int i = 0; i < places.size(); i++) if (Arrays.equals(places.get(i), p)) return i;
        throw new IllegalArgumentException(Arrays.toString(p));
    }

    private static Reach reach(List<int[]> places, int x, int y, int z) {
        double far = Math.sqrt(x * x + y * y + z * z);
        int n = Math.max(Math.abs(x), Math.max(Math.abs(y), Math.abs(z)));
        IntArrayList past = new IntArrayList();
        if (n == 1 && far > 1) {
            if (x != 0) past.add(number(places, x, 0, 0));
            if (y != 0) past.add(number(places, 0, y, 0));
            if (z != 0) past.add(number(places, 0, 0, z));
        }
        for (int i = 1; i < n; i++) past.add(number(places, Math.round((float) x * i / n), Math.round((float) y * i / n), Math.round((float) z * i / n)));
        return new Reach(x, y, z, far, past.toIntArray(), n == 1 && far > 1);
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
    /** The same as this fire has read it: whoever calls from outside asks the place itself. */
    private final Known known;
    private final Changes changes = new Changes();
    private final Told told;
    private final long seed;
    private final Long2ObjectLinkedOpenHashMap<Cell> cells = new Long2ObjectLinkedOpenHashMap<>();
    /** Those something happens to; a burnt wood costs nothing once it is cold. */
    private final List<Cell> active = new ArrayList<>();
    private final LongOpenHashSet pools = new LongOpenHashSet();
    private final Rooms rooms;
    private Long2DoubleOpenHashMap glow = new Long2DoubleOpenHashMap();
    private double sinceSlow = SLOW;
    /** Counts the looks at rooms and glow: what a cell has of both holds until the next. */
    private int turn;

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
    /** What burns at the end of the last step, and of the one under way so far. */
    private List<Cell> alight = List.of(), lit = new ArrayList<>();
    private final double[] lean = new double[REACH.length];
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
        known = new Known(place);
        rooms = new Rooms(known, changes, pools);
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

    /** Those that burnt at the end of the last step; some may be out since, and what one lit that was looked at after it comes with the next. {@link #burning} looks for them among all that are warm, ten times as many in a town. */
    public List<Cell> alight() {
        return alight;
    }

    /** Those a step looks at, in no step or as one begins; some may be gone. */
    public List<Cell> active() {
        return Collections.unmodifiableList(active);
    }

    /** The numbers something is still going on by, between two steps: whatever can light or burn through next. */
    public void acting(IntConsumer by) {
        for (Cell c : active) if (!c.dead) by.accept(c.by);
        rooms.acting(by);
    }

    public @Nullable Cell at(int x, int y, int z) {
        return cells.get(Place.key(x, y, z));
    }

    /** Whether any of a cell's sides sees air. */
    private static boolean open(Place in, Cell c) {
        for (int[] s : SIDES) {
            Stuff there = in.at(c.x + s[0], c.y + s[1], c.z + s[2]);
            if (there != null && !there.shuts) return true;
        }
        return false;
    }

    /** Heat of the smoke a head at this point is in; 0: the air is good. Any thread, a step under way or not. */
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

    @Nullable Cell at(long key) {
        return cells.get(key);
    }

    /** What takes soot there; null: nothing does. */
    @Nullable Cell sooted(long key) {
        return cell(known, Place.x(key), Place.y(key), Place.z(key));
    }

    /** Smoke went by. */
    void soot(Cell c, double much) {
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
        c.heard = true;
        if (c.stuff == Stuff.POOL) pools.add(Place.key(c.x, c.y, c.z));
        if (c.alive) c.damp = place.damp(c.x, c.y, c.z, damp);
        wake(c);
    }

    private void drop(Cell c) {
        c.dead = true;
        // a room may hold it for a while, and it would hold its neighbours, those theirs
        c.near = null;
        if (c.stuff == Stuff.POOL) pools.remove(Place.key(c.x, c.y, c.z));
        // most that take a little soot over a flame are let go of in the same step
        if (c.heard) told.forgotten(c);
    }

    private void tell(Cell c) {
        int looks = c.looks();
        if (looks == c.shown) return;
        c.shown = looks;
        c.heard = true;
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
            Reach r = REACH[i];
            lean[i] = SHARE[i] * (wind < .1 ? 1 : Math.max(.03, 1 + (r.x * windX + r.z * windZ) / wind / r.far * Math.min(1.5, wind * .28)));
        }
        changes.next();
        known.age(changes.step());
        burning.clear();
        living = false;
        start(outs ? Work.OUT : Work.TOUCH);
    }

    private void start(Work what) {
        work = what;
        next = kept = 0;
        count = what == Work.ROOMS || what == Work.GATHER ? burning.size() : what == Work.GLOW ? glows.size() : active.size();
    }

    /** For tests: places of air that are kept. */
    int kept() {
        return rooms.places();
    }

    /** Whether a step is under way. */
    public boolean busy() {
        return work != Work.NONE;
    }

    /**
     * What stands there is another {@link Stuff} now, or in memory no more. Whoever changes blocks tells it: rooms and what flames reach are kept until then. What this
     * fire itself burns through it knows.
     */
    public void changed(int x, int y, int z) {
        if (active.isEmpty() && known.isEmpty() && !rooms.keeps()) return;
        known.set(x, y, z, null);
        changes.at(x, y, z);
    }

    /** The same of all blocks of a chunk. */
    public void changed(int chunkX, int chunkZ) {
        if (active.isEmpty() && known.isEmpty() && !rooms.keeps()) return;
        known.forget(chunkX, chunkZ);
        changes.chunk(chunkX, chunkZ);
    }

    /** Nothing burns or smokes: nothing that was read is needed any more. */
    public void rest() {
        alight = List.of();
        known.clear();
        rooms.clear();
        changes.clear();
    }

    /** Whether a step would change anything; smoke of a fire that is gone still has to go. */
    public boolean idle() {
        return active.isEmpty() && !rooms.any() && glow.isEmpty();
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
                    if (c.dead || c.stage != Cell.Stage.BURNS || !place.ready(c.x, c.z)) continue;
                    burning.add(c);
                    touch(c);
                }
                if (next < count) return false;
                if (sinceSlow < SLOW) {
                    start(Work.CHANGE);
                } else {
                    rooms.begin(burning);
                    start(Work.ROOMS);
                }
            }
            case ROOMS -> {
                // one room at a time
                while (next < count) {
                    boolean any = rooms.beside(this, burning.get(next), sinceSlow);
                    if (!rooms.reads()) next++;
                    if (any) return false;
                }
                if (!rooms.end()) return false;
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
                turn++;
                sinceSlow = 0;
                start(Work.CHANGE);
            }
            case CHANGE -> {
                for (int end = Math.min(count, next + UNIT); next < end; next++) {
                    Cell c = active.get(next);
                    if (!c.dead) change(c);
                    if (!c.dead && c.active) active.set(kept++, c);
                    if (!c.dead && c.stage == Cell.Stage.BURNS) lit.add(c);
                }
                if (next < count) return false;
                // those woken meanwhile stand behind
                active.subList(kept, count).clear();
                // fuel that falls is a new cell in every step
                for (int i = kept; i < active.size(); i++) if (!active.get(i).dead && active.get(i).stage == Cell.Stage.BURNS) lit.add(active.get(i));
                alight = lit;
                lit = new ArrayList<>(alight.size() + 64);
                work = Work.NONE;
                lives = living;
                return true;
            }
        }
        return false;
    }

    /** Null: nothing that takes heat or soot, or not known now. */
    private @Nullable Cell cell(int x, int y, int z) {
        return cell(place, x, y, z);
    }

    private @Nullable Cell cell(Place place, int x, int y, int z) {
        long key = Place.key(x, y, z);
        Cell c = cells.get(key);
        if (c != null) return c;
        Stuff s = place.at(x, y, z);
        if (s == null || s == Stuff.AIR || s == Stuff.HOLDS || s == Stuff.WATER) return null;
        boolean alive = s == Stuff.LEAVES || s == Stuff.GRASS;
        if (s == Stuff.LOG) {
            Boolean grows = grows(place, x, y, z);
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
    private @Nullable Boolean grows(Place place, int x, int y, int z) {
        for (int k = 1; k <= 14; k++) {
            Stuff s = place.at(x, y + k, z);
            if (s == null) return null;
            if (s != Stuff.LOG) return s == Stuff.LEAVES;
        }
        return false;
    }

    /** What the flames of one block give to those they touch. */
    private void touch(Cell b) {
        boolean anew = b.near == null || (b.look -= dt) <= 0;
        if (anew && b.near != null && !b.lost && changes.holds(b.read, Place.key(b.x, b.y, b.z), b.x - 3, b.y - 1, b.z - 3, b.x + 3, b.y + 1 + Rooms.OVERHEAD, b.z + 3)) {
            b.look = SLOW;
            anew = false;
        }
        if (anew) look(b);
        double much = b.stuff == Stuff.LEAVES ? .8 : b.stuff == Stuff.GRASS ? .5 : 1, beside = 0;
        boolean spreads = told.spreads(b.by);
        double[] share = b.still ? SHARE : lean;
        int left = 0;
        for (int i = 0; i < b.reached; i++) {
            Cell o = b.near[i];
            // that is for good; where one is dead another may come
            b.lost |= o.dead;
            if (o.dead || o.stage == Cell.Stage.BURNT) continue;
            int way = b.way[i];
            if (left < i) {
                b.near[left] = o;
                b.way[left] = (byte) way;
            }
            left++;
            if (o.stage == Cell.Stage.BURNS) {
                beside += SHARE[way];
                continue;
            }
            if (!spreads) continue;
            // fuel lies on what is under it: its flame touches that
            o.in += share[way] * (b.stuff == Stuff.POOL && REACH[way].y < 0 ? 3 * much : much);
            o.by = b.by;
            wake(o);
        }
        b.reached = left;
        b.alone = beside < .08;
        for (int up = 1, at = b.near.length - OVER; up <= OVER; up++, at++) {
            Cell o = b.near[at];
            if (anew || o != null && o.dead) b.near[at] = o = cell(known, b.x, b.y + up, b.z);
            if (o != null) soot(o, dt * .012 * b.flames() / up);
        }
    }

    /** Blocks over a flame that take its soot. */
    private static final int OVER = 3;
    // for one look: what stands in the reach, and what of it the flame gets to
    private final Stuff[] there = new Stuff[REACH.length];
    private final Cell[] found = new Cell[REACH.length];
    private final byte[] ways = new byte[REACH.length];

    /** Finds what the flames of a block reach: they go round wood, which burns itself, but not through stone or a whole pane. */
    private void look(Cell b) {
        boolean walls = false;
        b.read = changes.step();
        b.lost = false;
        for (int i = 0; i < REACH.length; i++) {
            Reach r = REACH[i];
            walls |= wall(there[i] = known.at(b.x + r.x, b.y + r.y, b.z + r.z));
            b.lost |= there[i] == null;
        }
        int n = 0;
        for (int i = 0; i < REACH.length; i++) {
            Reach r = REACH[i];
            Stuff s = there[i];
            if (s == null || !s.fuel() && s != Stuff.GLASS || walls && walled(r)) continue;
            Cell o = cell(known, b.x + r.x, b.y + r.y, b.z + r.z);
            if (o == null) continue;
            ways[n] = (byte) i;
            found[n++] = o;
        }
        b.still = true;
        for (int i : BESIDE) {
            Reach r = REACH[i];
            Stuff s = there[i];
            // it soaks at every look
            b.lost |= s == Stuff.WATER;
            if (s == Stuff.WATER && b.stuff != Stuff.POOL) b.wet = 1;
            else if (b.still && s != null && !s.shuts && !Rooms.covered(known, b.x + r.x, b.y + r.y, b.z + r.z)) b.still = false;
        }
        b.near = Arrays.copyOf(found, n + OVER);
        Arrays.fill(b.near, n, n + OVER, null);
        b.way = Arrays.copyOf(ways, n);
        b.reached = n;
        b.look = SLOW;
    }

    private boolean walled(Reach r) {
        for (int p : r.past) if (wall(there[p]) != r.round) return !r.round;
        return r.round;
    }

    private static boolean wall(@Nullable Stuff s) {
        return s != null && s.shuts && !s.fuel();
    }

    private void gather(Cell b) {
        double f = b.flames();
        if (b.dead || f <= 0 || !open(known, b) || !told.spreads(b.by)) return;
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
                    Stuff s = known.at(bx, by, bz);
                    if (s == null || !s.fuel() || !faces(bx, by, bz, dx, dy, dz)) continue;
                    Cell c = cell(known, bx, by, bz);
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
        if (ax >= ay && ax >= az) front = known.at(x - (int) Math.signum(dx), y, z);
        else if (ay >= az) front = known.at(x, y - (int) Math.signum(dy), z);
        else front = known.at(x, y, z - (int) Math.signum(dz));
        return front != null && !front.shuts;
    }

    private void change(Cell c) {
        double in = c.in;
        c.in = 0;
        Stuff now = place.ready(c.x, c.z) ? known.at(c.x, c.y, c.z) : null;
        if (now == null) {
            // not in memory: all of it waits, what burns too
            living |= c.stage == Cell.Stage.BURNS;
            // one only warm is not worth waiting for
            if (c.shown == 0 && c.looks() == 0 && c.stage != Cell.Stage.BURNS) take(c.x, c.y, c.z);
            // char at the edge of what is in memory waits for nothing
            else if (in == 0 && c.rests()) c.active = false;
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
        if (c.turn != turn && c.stage != Cell.Stage.BURNS) {
            c.turn = turn;
            c.warmth = c.stuff.fuel() || c.stuff == Stuff.GLASS ? glow.get(Place.key(c.x, c.y, c.z)) : 0;
            c.gas = gas(c);
        }
        // a block that cooled down unharmed is forgotten
        boolean unharmed = c.charred < .02 && c.soot < .02 && c.fuel > .98, takes = c.stuff.fuel() || c.stuff == Stuff.GLASS;
        // hot gas does nothing to stone
        if (in == 0 && c.warmth == 0 && (c.gas < .3 || !takes && !unharmed) && c.rests()) {
            c.active = false;
            if (unharmed) take(c.x, c.y, c.z);
            else if (!c.heard) told.faint(c);
            return;
        }
        if (rain && place.rains(c.x, c.y, c.z) && !Rooms.covered(known, c.x, c.y, c.z)) c.wet = Math.min(1, c.wet + dt * .05);
        if (c.stuff == Stuff.GLASS) glass(c, in);
        else if (c.stuff.fuel()) burn(c, in);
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
        Stuff under = known.at(c.x, c.y - 1, c.z);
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

    private void burn(Cell c, double in) {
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
        // asked only where the answer matters
        boolean open = (in > 0 || c.warmth > 0 || c.gas > .42 || c.heat > 1) && open(known, c);
        double q = in * .25;
        if (open) {
            q = in + c.warmth;
            Rooms.Room r = c.gas > .42 ? lights(c) : null;
            if (r != null) {
                q += (gasHeat - .42) * 1.1;
                if (in == 0) c.by = r.by();
            }
        }
        c.heat = Math.max(0, c.heat + dt * (q * (1 - c.wet) * dampness(c) / c.stuff.catches - .012 * c.heat));
        c.stage = c.heat > .45 ? Cell.Stage.SMOULDERS : Cell.Stage.WHOLE;
        c.charred = Math.max(c.charred, Cell.rise(.3, 1, c.heat) * .55);
        // shut in on all sides it only smoulders
        if (c.heat > 1 && open) light(c);
    }

    private void glass(Cell c, double in) {
        c.heat = Math.max(0, c.heat + dt * (.35 * Math.max(0, Math.max(c.gas - .3, (in - .4) * .8)) - .012 * c.heat));
        if (c.heat > 1) go(c);
    }

    private void go(Cell c) {
        changes.at(c.x, c.y, c.z);
        known.set(c.x, c.y, c.z, Stuff.AIR);
        take(c.x, c.y, c.z);
        told.gone(c);
    }

    /** What is left of a block burning through falls and lies burning on what is under it: the way of a fire down. */
    private void fall(Cell c) {
        if (!told.spreads(c.by)) return;
        int y = c.y - 1;
        while (y > c.y - FAR && known.at(c.x, y, c.z) == Stuff.AIR) y--;
        Cell o = cell(known, c.x, y, c.z);
        if (o == null || !o.stuff.fuel() || o.stage == Cell.Stage.BURNS || o.stage == Cell.Stage.BURNT) return;
        warm(c.x, y, c.z, BRAND * chance(c, 4) * o.stuff.catches, c.by);
    }

    /** The hottest gas at its sides. */
    private double gas(Cell c) {
        if (!rooms.any()) return 0;
        double hot = 0;
        Rooms.Room last = null;
        for (int[] s : SIDES) {
            Rooms.Room r = rooms.gas(Place.key(c.x + s[0], c.y + s[1], c.z + s[2]));
            // most have one room at all their sides
            if (r == null || r == last) continue;
            last = r;
            if (r.heat() > hot) hot = Math.max(hot, r.heat() * r.reaches(c.x, c.y, c.z));
        }
        return hot;
    }

    /** The heat of the gas {@link #lights} found, at the block it was asked for. */
    private double gasHeat;

    /** The room at its sides whose gas lights it the soonest; null: none is hot enough by fires that may spread. */
    private Rooms.@Nullable Room lights(Cell c) {
        Rooms.Room most = null, last = null;
        gasHeat = .42;
        for (int[] s : SIDES) {
            Rooms.Room r = rooms.gas(Place.key(c.x + s[0], c.y + s[1], c.z + s[2]));
            if (r == null || r == last) continue;
            last = r;
            double heat = r.lights() <= gasHeat ? 0 : r.lights() * r.reaches(c.x, c.y, c.z);
            if (heat <= gasHeat) continue;
            most = r;
            gasHeat = heat;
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
