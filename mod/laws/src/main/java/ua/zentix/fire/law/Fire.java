package ua.zentix.fire.law;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.function.IntConsumer;
import ua.zentix.laws.keys.Ints;
import ua.zentix.laws.keys.LongDoubles;
import ua.zentix.laws.keys.LongInts;
import ua.zentix.laws.keys.LongMap;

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

        /** It burns and is put out with all others ({@link #out()}). */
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
        Ints past = new Ints();
        if (n == 1 && far > 1) {
            if (x != 0) past.add(number(places, x, 0, 0));
            if (y != 0) past.add(number(places, 0, y, 0));
            if (z != 0) past.add(number(places, 0, 0, z));
        }
        for (int i = 1; i < n; i++) past.add(number(places, Math.round((float) x * i / n), Math.round((float) y * i / n), Math.round((float) z * i / n)));
        return new Reach(x, y, z, far, past.toArray(), n == 1 && far > 1);
    }

    /** W/m² a metre off one burning face out of doors: a third of its 150 kW goes by sight, all round. What burns in a room shines on its walls. */
    private static final double GLOW = 150e3 * .35 / (4 * Math.PI);
    private static final double FAR = 12;
    /**
     * What a kind of matter is to a fire. Real numbers, but for what is marked.
     *
     * @param kg     of it that burn in a block: {@code BlockFacts.fuel}, boards 4 cm thick and logs 25
     * @param joules a kg gives
     * @param peak   of the heat a fresh face of wood gives under the same warmth
     * @param chars  J/m² after which its char lets half as much through; what does not char has none
     * @param lights K it lights at, a pane: bursts at
     * @param creeps share of a face its flame comes over in a second by itself
     * @param skin   J/(m² K) of the layer that has to be as warm: some 2.5 mm of wood (fits the cone's times, {@code docs/design/laws/fire.md})
     */
    private record Fuel(double kg, double joules, double peak, double chars, double lights, double skin, double creeps) {}

    private static final Fuel[] FUELS = new Fuel[Stuff.values().length];
    private static final double NEVER = 1e12;

    static {
        Arrays.fill(FUELS, new Fuel(0, 0, 0, NEVER, 1e9, 1e5, 0));
        FUELS[Stuff.BOARDS.ordinal()] = new Fuel(27, 15e6, 1, 58e6, 620, 2000, .008);
        FUELS[Stuff.THIN.ordinal()] = new Fuel(16, 15e6, 1, 58e6, 620, 2000, .008);
        FUELS[Stuff.LOG.ordinal()] = new Fuel(135, 15e6, 1, 58e6, 620, 2200, .008);
        FUELS[Stuff.CLOTH.ordinal()] = new Fuel(12, 18e6, 1.5, NEVER, 600, 1300, .03);
        FUELS[Stuff.LEAVES.ordinal()] = new Fuel(2, 15e6, 4, NEVER, 570, 700, .15);
        FUELS[Stuff.GRASS.ordinal()] = new Fuel(.4, 15e6, 3, NEVER, 570, 400, .3);
        FUELS[Stuff.GLASS.ordinal()] = new Fuel(0, 0, 0, NEVER, 420, 8400, .008);
    }

    /** W/m² a fresh face of wood gives for each W/m² on it, and what its own flame gives back to it: 211 kW under 50 in the cone. */
    private static final double GIVES = 3, OWN = 20e3;
    /** Flame that touches, W/m², where it has all of a {@link #SHARE}. */
    private static final double TOUCHES = 100e3;
    /** J a kg of oxygen gives, whatever burns with it (Huggett 1980). */
    private static final double PER_OXYGEN = 13.1e6;
    /** Of a flame's heat what goes by sight; kg of soot a kg of wood; J a kg of water takes to go as steam. */
    private static final double SIGHT = .35, SOOT = .02, BOILS = 2.6e6;
    /** kg of water on a m² of face that is soaked through. */
    static final double SOAKED = 1.5;
    /** Heat on a surface that does what a touching flame does in a second, J/m² (game number: near the 30 kW/m² that light wood in seconds). */
    public static final double TOUCH = 40e3;
    /** What lies behind the skin of matter that chars: W/(m² K) into it, J/(m² K) it holds, a centimetre of wood. Burnt wood stays hot by it, and lights again when air comes. */
    private static final double INTO = 50, SKIN = 2000, HOLDS = 10e3;
    /** And out of that through the rest of the wall, W/(m² K): a board of 4 cm of .12 W/(m K). */
    private static final double PASSES = 3;
    /** A flame that has just caught has a tenth of a face, and creeps on: shares a second by itself, and by the square of the heat on it over 25 kW/m² (est., by lined rooms). */
    private static final double CAUGHT = Cell.CAUGHT, DRIVEN = .005;
    /** kg of a block from which on fire does not go through it, and W/m² below which its char gives no flame any more (the cone: 3 to 4 g of gas a m² and second; est. for what stands free). */
    private static final double THICK = 50, LAST = 30e3;
    private static final double LEAST_FROM = 300;
    /**
     * W/m² of glowing char with air enough (some 3 mm of it an hour; est.). Glow is a fire of its own and dies when too little heat comes back to it: under 5 to 6 kW/m² on a wall of burnt wood (Crielaard and others 2019), which is what things of
     * {@link #DIES} K shine; from {@link #WHOLLY} on it takes all the air that reaches it.
     */
    private static final double CHAR = 5e3, DIES = 560, WHOLLY = 720;
    /** Seconds in which smoke of a room has laid a good half of itself on its walls (est.: some minutes to an hour). */
    private static final double LAYS = 900;
    /** Of a whole flame what the smallest gives to what it touches. */
    private static final double EDGE = .6;
    /** Seconds coals live in the cracks of wood whose flame was smothered, if it burnt for {@link #BEDS} (est.: rooms wake after ten minutes and not after an hour). When air comes they light it again. */
    private static final double COALS = 900, BEDS = 120;
    /** kg of oxygen in a kg of air from which coals flame up: nearly the yard's, for they need a draught (est.). */
    private static final double FANNED = .195;
    /** Seconds a flame holds on with no air. */
    private static final double SMOTHERS = 10;
    /** K of a flame of wood: nothing it touches gets warmer. */
    private static final double FLAME = 1200;
    private static final double SIGMA = 5.67e-8, CALM_AIR = 10, ROOM_AIR = 20;
    /** m²/kg: how soot shuts out heat. A wall that does not burn: J/(m² K) of what of it is warmed with the room, W/(m² K) into the rest (brick). */
    private static final double DARK = 1200, WALL = 22e3, DEEP = 14;
    /**
     * A fire is in its show, and the day stays out of it, while it grows: while of what burns round a place the first share or more has caught in the last so many seconds; at the second the day has all of its pace
     * ({@code time.md}, rule 5: for heat given bare the show lasts as long as what it lit still catches new matter).
     */
    private static final double GROWS = .12, GROWN = .03, LATELY = 30;
    /** So much of the way to its flame a second, and a block is on that way: others stand warm beside a fire for good. */
    private static final double RISES = 1 / 600.;
    /** What falls burning off a block that burnt through: up to so much of the heat that lights a block, by its chance. Game number: a fire on a roof comes down into the house. */
    private static final double BRAND = 1.6;
    /** Seconds between two looks at rooms, at the glow and at what stands round a flame: all change slowly. */
    private static final double SLOW = 3;

    private final Place place;
    /** The same as this fire has read it: whoever calls from outside asks the place itself. */
    private final Known known;
    private final Changes changes = new Changes();
    /** Of those what may open something to a flame: flames go round wood, so wood that burns away opens nothing new. */
    private final Changes opens = new Changes();
    private final Told told;
    private final long seed;
    private final LongMap<Cell> cells = new LongMap<>();
    /** Counts those that were added. */
    private long made;
    /** Those something happens to; a burnt wood costs nothing once it is cold. */
    private final List<Cell> active = new ArrayList<>();
    private final LongInts pools = new LongInts();
    /** Those as this step found them. */
    private long[] lies = {};
    private final Halls halls;
    /** Seconds this fire has gone on. */
    private double clock;
    /**
     * s: what burns through does so together with all that would within so many seconds. Nobody sees whether a beam holds a little longer, and each such moment is a question about a whole building: a town on fire asked one in every second of ten
     * minutes, which cost twice what its fire does.
     */
    private static final double MOMENT = 15;

    /** Whether the last step held one, or the one under way does, for what stands within some 16 blocks: not all of a town at once. */
    public boolean moment(Cell c) {
        double at = clock + MOMENT * ((Place.key(c.x >> 8, 0, c.z >> 8) * 0x9E3779B97F4A7C15L >>> 40) / (double) (1 << 24));
        return (long) (at / MOMENT) != (long) ((at - dt) / MOMENT);
    }
    /** By cubes of 4: how many have caught lately, each counted less as time goes; and for this step what burns there and how far the day is let in round it. */
    private final LongDoubles caught = new LongDoubles(), burns = new LongDoubles(), lets = new LongDoubles();
    /** J by name: burnt, of it in rooms; what rooms gave to walls and to what burns; what the day took without a flame. */
    public double burnt, indoors, toWalls, byDay;
    private LongDoubles glow = new LongDoubles();
    private double sinceSlow = SLOW;
    /** Counts the looks at rooms and glow: what a cell has of both holds until the next. */
    private int turn;

    // ---- the step under way ----
    private enum Work {NONE, OUT, TOUCH, FIND, HALLS, GATHER, GLOW, CHANGE}

    /** Cells of one unit of work: some tens of microseconds. */
    private static final int UNIT = 64;
    private Work work = Work.NONE;
    /** The next step begins with putting all of it out. */
    private boolean outs;
    private double dt;
    private int next, count, kept;
    /** The air of the hall the step is at moves; something burns in that hall. */
    private boolean moves, fills;
    /** Of the last step done; {@code living}: of the one under way. */
    private boolean lives, living;
    private final List<Cell> burning = new ArrayList<>();
    /** What burns at the end of the last step, and of the one under way so far. */
    private List<Cell> alight = List.of(), lit = new ArrayList<>();
    private final double[] lean = new double[REACH.length];
    private LongMap<Glow> together = new LongMap<>();
    private final List<Glow> glows = new ArrayList<>();
    private LongDoubles glowing = glow;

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
    /** Nothing catches; {@link #out()} puts out what burns. */
    public boolean off;
    /** How many times quicker than a fire's own pace the world's day goes ({@code WorldClock.rate}): a vanilla day 72, one of 24 hours 1. */
    public double day = 72;

    public Fire(Place place, Told told, long seed) {
        this.place = place;
        this.told = told;
        this.seed = seed;
        known = new Known(place);
        halls = new Halls(known, changes);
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
        for (Halls.Hall h : halls.all) if (h.by >= 0) by.accept(h.by);
        for (Halls.Air a : halls.saved.values()) if (a.by() >= 0) by.accept(a.by());
        for (Gift g : gifts) by.accept(g.by);
    }

    public Cell at(int x, int y, int z) {
        return cells.get(Place.key(x, y, z));
    }

    /** Heat of the smoke a head at this point is in; 0: the air is good. Any thread, a step under way or not. */
    public double smoke(double x, double y, double z) {
        return halls.smoke(x, y, z);
    }

    // ---- what is done to it ----

    /** @param by a number for who is behind it, handed on to all it lights */
    public void light(int x, int y, int z, int by) {
        Cell c = cell(x, y, z);
        if (c == null || !c.stuff.fuel() || c.stage == Cell.Stage.BURNT) return;
        if (c.stage != Cell.Stage.BURNS) c.by = by;
        if (c.free < 0) c.free = free(known, c);
        light(c, ROOM | YARD);
    }

    /** Which of its sides burn: a wall is one block with one warmth, but its flame stands in the room, or outside, until it has burnt through. */
    private static final int ROOM = 1, YARD = 2;
    /** Of its fuel what is left when the heat has gone through it and its other side lights. */
    private static final double THROUGH = .45;

    private void light(Cell c, int sides) {
        if (off) {
            c.heat = 0;
            return;
        }
        c.stage = Cell.Stage.BURNS;
        // what lit it may have given more: that is spent, and its own flame keeps it where it is
        c.heat = 1;
        c.ember = 1;
        // no room has been looked for beside it yet: this step finds out
        int has = (c.within > 0 || c.faced < 0 ? ROOM : 0) | (c.free > c.within ? YARD : 0);
        if ((sides & has) != 0) sides &= has;
        c.cover = (sides & ROOM) != 0 ? Math.max(CAUGHT, c.cover) : Math.max(0, c.cover);
        if ((sides & YARD) != 0) c.outer = Math.max(CAUGHT, c.outer);
        c.air = 1;
        c.seek = true;
        c.lit = changes.step();
        // what goes on burning when air comes back is nothing new
        if (c.fuel > .999) caught.addTo(Place.key(c.x >> 2, c.y >> 2, c.z >> 2), 1);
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
        if (c.free < 0) c.free = free(known, c);
        if (c.heat > 1) light(c, ROOM | YARD);
    }

    /** Water, 0..1 of what soaks a block; three quarters put it out. */
    public void douse(int x, int y, int z, double water) {
        Cell c = cell(x, y, z);
        if (c == null || c.stuff == Stuff.POOL) return;
        c.wet = Math.min(1, c.wet + water);
        wake(c);
    }

    /** Fire fuel comes to lie in a place of air, enough for {@code seconds}: it lights what is round it, and water does not put it out. */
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
        // glow is looked at anew in that step, and is gone
        sinceSlow = SLOW;
        turn += turn & 1;
    }

    /** A short gust: what has just caught goes out, a flame that has hold does not. Fuel that lies burning is no candle. */
    public void puff(int x, int y, int z) {
        Cell c = cells.get(Place.key(x, y, z));
        if (c != null && c.stage == Cell.Stage.BURNS && c.stuff != Stuff.POOL && c.flames() < .6) out(c);
    }

    /** Pa of a front that tears flames off what burns (est.: rooms on fire were tried at 7 to 35 kPa, Goodale 1970). */
    public static final double TEARS = 17e3;
    /** How much of its coals a fire needs to come back after that, and s it takes at least and by its chance more. */
    private static final double COMES_BACK = .3, AFTER = 15, AFTER_MORE = 45;

    /** A burst's front goes over it, so many Pa. Its flames are gone; where it had burnt for a while its coals light it again within a minute, and one that had just caught is out. */
    public void front(int x, int y, int z, double peak) {
        Cell c = cells.get(Place.key(x, y, z));
        if (c == null || peak < TEARS || c.stage != Cell.Stage.BURNS || c.stuff == Stuff.POOL || c.fuel <= 0) return;
        c.stage = Cell.Stage.SMOULDERS;
        c.heat = Math.min(c.heat, .99);
        c.cover = c.outer = 0;
        c.near = null;
        c.blown = clock + AFTER + AFTER_MORE * chance(c, 5);
        if (c.coals < COMES_BACK) c.coals = 0;
        wake(c);
        tell(c);
    }

    /** What a burst leaves in the air of a room that has a fire, or its smoke: the room's fire and the burst breathe the same air. */
    private record Gift(long at, double joules, double oxygen, double soot, int by) {}
    private final List<Gift> gifts = new ArrayList<>();
    /** J of bursts that went to rooms, and those that found none of this fire's there. */
    public double given, passed;

    /** Heat, oxygen that what came would still burn with, for as much more heat as there is of it, and soot, kg, that come into the air of a place at once. Where no fire has to do with that air it is nobody's here. */
    public void gas(int x, int y, int z, double joules, double oxygen, double soot, int by) {
        if (halls.any()) gifts.add(new Gift(Place.key(x, y, z), joules, oxygen, soot, by));
        else passed += joules;
    }

    /** K the air of a room comes to at most by a burst: what is over goes to the pieces beside it, and what the whole hall does not hold has gone out with the gas. */
    private static final double HOTTEST = 1500;

    private void take(Gift g) {
        for (int k = 0; k < 7; k++) {
            int[] s = k == 0 ? new int[3] : SIDES[k - 1];
            long at = Place.key(Place.x(g.at) + s[0], Place.y(g.at) + s[1], Place.z(g.at) + s[2]);
            Halls.Hall h = halls.at(at);
            if (h == null) continue;
            Draft a = h.air;
            int p = h.piece.get(at);
            double burns = Math.min(g.oxygen, .95 * a.kg[Draft.O2][p]), left = g.joules + burns * PER_OXYGEN;
            a.kg[Draft.O2][p] -= burns;
            a.kg[Draft.STEAM][p] += burns;
            a.put(p, Draft.SOOT, g.soot);
            if (h.by < 0) h.by = g.by;
            given += left;
            // from piece to piece outwards
            boolean[] seen = new boolean[h.n];
            Ints next = new Ints();
            next.add(p);
            seen[p] = true;
            for (int i = 0; i < next.size() && left > 0; i++) {
                int q = next.get(i);
                left -= a.blow(q, left, HOTTEST);
                for (int l = 0; left > 0 && l < a.links; l++) {
                    int o = a.from[l] == q ? a.to[l] : a.to[l] == q ? a.from[l] : -1;
                    if (o < 0 || seen[o]) continue;
                    seen[o] = true;
                    next.add(o);
                }
            }
            passed += left;
            given -= left;
            return;
        }
        passed += g.joules;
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
    void soot(Cell c, double much) {
        c.soot = Math.min(1, c.soot + much);
        tell(c);
    }

    /** Another part took the block away: its fire goes along. Also for a block that is no longer there. */
    public Cell take(int x, int y, int z) {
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
        made++;
        if (was != null) drop(was);
        c.heard = true;
        c.seek = true;
        if (c.stuff == Stuff.POOL) pools.put(Place.key(c.x, c.y, c.z), 1);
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
        clock += dt;
        double wind = Math.hypot(windX, windZ);
        for (int i = 0; i < lean.length; i++) {
            Reach r = REACH[i];
            lean[i] = SHARE[i] * (wind < .1 ? 1 : Math.max(.03, 1 + (r.x * windX + r.z * windZ) / wind / r.far * Math.min(1.5, wind * .28)));
        }
        changes.next();
        opens.next();
        known.age(changes.step());
        burning.clear();
        burns.clear();
        lets.clear();
        // nothing burns: what caught here before is no part of the next fire
        if (active.isEmpty()) caught.clear();
        caught.fade(Math.exp(-dt / LATELY), 1e-3);
        living = false;
        start(outs ? Work.OUT : Work.TOUCH);
    }

    /** Steps of which a quiet flame takes one, as long as all of them. */
    private static final int QUIET = 4;

    /** A flame out of doors that reaches nothing that could still catch: it only burns down, and that is the same by longer steps. Two thirds of a town on fire are such flames. */
    private static boolean quiet(Cell c) {
        return c.near != null && c.catches == 0 && c.cover <= 0 && c.within == 0 && c.outer >= 1 && !c.lost && !c.seek && c.wet <= 0 && c.stuff != Stuff.POOL;
    }

    private void start(Work what) {
        work = what;
        next = kept = 0;
        count = what == Work.HALLS ? halls.all.size() : what == Work.GATHER ? burning.size() : what == Work.GLOW ? glows.size() : active.size();
    }

    public List<Halls.Air> airs() {
        return halls.airs();
    }

    /** A chunk leaves: the air a save gave for rooms not found yet goes with it. */
    public void left(int chunkX, int chunkZ) {
        halls.saved.removeIf(p -> Place.x(p) >> 4 == chunkX && Place.z(p) >> 4 == chunkZ);
    }

    public void put(Halls.Air air) {
        if (air.sound()) halls.saved.put(air.first(), air);
    }

    private final LongDoubles burners = new LongDoubles();

    /** A flame that is fed from outside, W, in a place of air: a gift of heat that goes on. 0 ends it. */
    void burner(int x, int y, int z, double watts) {
        long at = Place.key(x, y, z);
        if (watts > 0) burners.put(at, watts); else burners.remove(at);
    }

    Halls halls() {
        return halls;
    }

    /** For tests: places of air that are kept. */
    int kept() {
        int n = 0;
        for (Halls.Hall h : halls.all) n += h.cells.size();
        return n;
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
        if (active.isEmpty() && known.isEmpty() && !halls.any()) return;
        known.set(x, y, z, null);
        changes.at(x, y, z);
        opens.at(x, y, z);
    }

    /** The same of all blocks of a chunk. */
    public void changed(int chunkX, int chunkZ) {
        if (active.isEmpty() && known.isEmpty() && !halls.any()) return;
        known.forget(chunkX, chunkZ);
        changes.chunk(chunkX, chunkZ);
        opens.chunk(chunkX, chunkZ);
    }

    /** Nothing burns or smokes: nothing that was read is needed any more. */
    public void rest() {
        alight = List.of();
        known.clear();
        halls.clear();
        caught.clear();
        changes.clear();
        opens.clear();
    }

    /** Whether a step would change anything; smoke of a fire that is gone still has to go. */
    public boolean idle() {
        return active.isEmpty() && !halls.any() && glow.isEmpty();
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
                // and the air of its rooms with it: what is hot there would light them again
                halls.clear();
                outs = false;
                start(Work.TOUCH);
            }
            case TOUCH -> {
                for (int end = Math.min(count, next + UNIT); next < end; next++) {
                    Cell c = active.get(next);
                    // one lit while the step is under way begins with the next, however far this one has come
                    if (c.dead || c.stage != Cell.Stage.BURNS || c.lit == changes.step() || !place.ready(c.x, c.z)) continue;
                    burning.add(c);
                    burns.addTo(Place.key(c.x >> 2, c.y >> 2, c.z >> 2), 1);
                    boolean turn = (changes.step() + c.x + c.y + c.z & QUIET - 1) == 0;
                    if (c.waits = !turn && quiet(c)) {
                        c.in += c.beside;
                        continue;
                    }
                    if (!turn && c.near != null && c.catches == 0 && !c.lost && (c.look -= dt) > 0) {
                        // it reaches nothing that could catch: those beside it warm it as they did, and its soot goes up later
                        c.in += c.beside;
                        c.sooty += dt;
                        continue;
                    }
                    double step = dt;
                    dt += c.waited;
                    touch(c);
                    dt = step;
                }
                if (next < count) return false;
                seek();
                start(Work.FIND);
            }
            case FIND -> {
                // halls whose blocks are others now are read anew, and those flames have come to
                if (!halls.find()) return false;
                halls.sweep();
                gifts.forEach(this::take);
                gifts.clear();
                start(Work.HALLS);
            }
            case HALLS -> {
                // one at a time: what burns in it, then its air round by round
                if (next < count) {
                    Halls.Hall h = halls.all.get(next);
                    if (!moves && !h.gone) {
                        fills = burns(h);
                        moves = true;
                    } else if (h.gone || h.air.work()) {
                        if (!h.gone) leaves(h, fills);
                        moves = false;
                        next++;
                    }
                    return false;
                }
                halls.sweep();
                halls.tell();
                if (sinceSlow < SLOW) {
                    start(Work.CHANGE);
                } else if ((turn & 1) == 1) {
                    // glow changes slowest of all
                    turn++;
                    sinceSlow = 0;
                    start(Work.CHANGE);
                } else {
                    together = new LongMap<>();
                    start(Work.GATHER);
                }
            }
            case GATHER -> {
                for (int end = Math.min(count, next + UNIT); next < end; next++) gather(burning.get(next));
                if (next < count) return false;
                glows.clear();
                for (Glow g : together.values()) if (g.flames >= 3) glows.add(g);
                glowing = new LongDoubles();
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
                    if (!c.dead && !c.waits) {
                        double step = dt;
                        if (c.waited > 0) {
                            // what came to it meanwhile, in the mean
                            dt += c.waited;
                            c.in = (c.in * step + c.came) / dt;
                            c.waited = c.came = 0;
                        }
                        change(c);
                        dt = step;
                    } else if (c.waits) {
                        c.came += c.in * dt;
                        c.waited += dt;
                        c.in = 0;
                        living = true;
                        c.waits = false;
                    }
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

    /** Ticks between two steps: a second, for the house is the same as by half of one and costs two thirds. */
    public int every() {
        return 20;
    }

    /** The longest step, s: after a stall the fire goes on slower, not coarser. */
    public double longest() {
        return 1.2;
    }

    /** Null: nothing that takes heat or soot, or not known now. */
    private Cell cell(int x, int y, int z) {
        return cell(place, x, y, z);
    }

    private Cell cell(Place place, int x, int y, int z) {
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
        made++;
        wake(c);
        return c;
    }

    private void wake(Cell c) {
        if (c.active) return;
        c.active = true;
        active.add(c);
    }

    /** A trunk is a log with leaves over it; a post of a house has none. Null: what is over it is not known. */
    private Boolean grows(Place place, int x, int y, int z) {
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
        if (anew && b.near != null && !b.lost && opens.holds(b.read, Place.key(b.x, b.y, b.z), b.x - 3, b.y - 1, b.z - 3, b.x + 3, b.y + 1 + OVERHEAD, b.z + 3)) {
            b.look = SLOW;
            anew = false;
        }
        if (anew) look(b);
        // what touches is touched by all of a flame, be it on a corner of the block alone; what is farther, by as much as there is
        double tall = b.flames(), touching = tall <= 0 ? 0 : EDGE + (1 - EDGE) * tall;
        if (b.sorted != turn || anew) {
            b.sorted = turn;
            sort(b);
        }
        // flames beside each other warm each other
        b.in += b.beside;
        if (told.spreads(b.by)) {
            double[] share = b.still ? SHARE : lean;
            int sides = b.stuff == Stuff.POOL ? ROOM | YARD : (b.cover > 0 ? ROOM : 0) | (b.outer > 0 ? YARD : 0);
            for (int i = 0; i < b.catches; i++) {
                Cell o = b.near[i];
                if (o.dead || o.stage == Cell.Stage.BURNS || o.stage == Cell.Stage.BURNT) continue;
                int way = b.way[i];
                // fuel lies on what is under it: its flame touches that
                o.in += share[way] * (REACH[way].far < 1.8 ? touching : tall) * (b.stuff == Stuff.POOL && REACH[way].y < 0 ? 3 : 1);
                o.by = b.by;
                o.via |= sides;
                wake(o);
            }
        }
        for (int up = 1, at = b.near.length - OVER; up <= OVER; up++, at++) {
            Cell o = b.near[at];
            if (anew || o != null && o.dead) b.near[at] = o = cell(known, b.x, b.y + up, b.z);
            if (o != null) soot(o, (dt + b.sooty) * .012 * b.flames() / up);
        }
        b.sooty = 0;
    }

    /** Those its flames reach that can still catch come first; those that burn give back to it. */
    private void sort(Cell b) {
        int n = 0;
        double beside = 0;
        for (int i = 0; i < b.reached; i++) {
            Cell o = b.near[i];
            // where one is gone another may come, but then somebody tells of it
            if (o.dead) continue;
            if (o.stage == Cell.Stage.BURNS) {
                beside += SHARE[b.way[i]] * o.flames() * .3;
                continue;
            }
            if (o.stage == Cell.Stage.BURNT) continue;
            byte way = b.way[i];
            b.near[i] = b.near[n];
            b.way[i] = b.way[n];
            b.near[n] = o;
            b.way[n++] = way;
        }
        b.catches = n;
        b.beside = beside;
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
            else if (b.still && s != null && !s.shuts && !covered(known, b.x + r.x, b.y + r.y, b.z + r.z)) b.still = false;
        }
        b.near = Arrays.copyOf(found, n + OVER);
        Arrays.fill(b.near, n, n + OVER, null);
        b.way = Arrays.copyOf(ways, n);
        b.reached = n;
        b.look = SLOW;
        b.seek = true;
    }

    private boolean walled(Reach r) {
        for (int p : r.past) if (wall(there[p]) != r.round) return !r.round;
        return r.round;
    }

    private static boolean wall(Stuff s) {
        return s != null && s.shuts && !s.fuel();
    }

    private void gather(Cell b) {
        double f = b.stuff == Stuff.POOL ? b.flames() : b.flames() * b.outer / Math.max(1e-9, Math.max(b.cover, b.outer)) * Math.max(0, b.free - b.within);
        if (b.dead || f <= 0 || !told.spreads(b.by)) return;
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
        int r = (int) Math.min(FAR, Math.sqrt(GLOW * g.flames / 1500)), cx = (int) Math.round(x), cy = (int) Math.round(y), cz = (int) Math.round(z);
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
        if (c.turn != turn) {
            c.turn = turn;
            c.warmth = c.stuff.fuel() || c.stuff == Stuff.GLASS ? glow.get(Place.key(c.x, c.y, c.z)) : 0;
        }
        // a block that cooled down unharmed is forgotten
        boolean unharmed = c.charred < .02 && c.soot < .02 && c.fuel > .98;
        if (in == 0 && c.warmth == 0 && c.faced < clock && c.rests()) {
            c.active = false;
            if (unharmed) take(c.x, c.y, c.z);
            else if (!c.heard) told.faint(c);
            return;
        }
        if (rain && place.rains(c.x, c.y, c.z) && !covered(known, c.x, c.y, c.z)) c.wet = Math.min(1, c.wet + dt * .05);
        if (c.stuff.fuel() || c.stuff == Stuff.GLASS) burn(c, in);
        c.wet = Math.max(0, c.wet - dt * .004);
        if (c.dead) return;
        // a flame grows for minutes: how it looks is asked in every other step
        if (c.stage != Cell.Stage.BURNS || (changes.step() & 1) == 0 || c.shown == 0 || quiet(c)) tell(c);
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

    /** Warmth of its outer layer, K. */
    private double warm(Cell c) {
        return world() + c.heat * (FUELS[c.stuff.ordinal()].lights - world());
    }

    private static double p4(double k) {
        return k * k * (k * k);
    }

    private double world() {
        return 293;
    }

    /** What a face of it gives, W/m², with air enough and without its own flame: fresh matter most, and less the thicker its char. */
    private double gives(Cell c, Fuel f, double own, double on, double cover) {
        if (c.fuel <= 0) return 0;
        double burntOf = (1 - c.fuel) * f.kg * f.joules / Math.max(1, faces(c));
        // and then goes on at a third: char burns away outside as fast as it grows inside (the cone; .65 mm a minute in Eurocode 5)
        double shut = Math.min(2, burntOf / f.chars);
        return cover * GIVES * (Math.min(on, SIGMA * FLAME * FLAME * FLAME * FLAME) + own) * f.peak / (1 + shut) * (1 - .8 * c.wet) * (c.luck > 0 ? c.luck : (c.luck = .75 + .5 * chance(c, 1)));
    }

    /** Faces its flame has or has had. */
    private static double faces(Cell c) {
        return Math.max(1, (c.cover > 0 ? c.within : 0) + (c.outer > 0 ? c.free - c.within : 0));
    }

    /** Sides of a block that see air: what is thin beside it is no air, but where nothing else is it breathes through that. */
    private static int free(Place in, Cell c) {
        int n = 0, thin = 0;
        for (int[] s : SIDES) {
            Stuff there = in.at(c.x + s[0], c.y + s[1], c.z + s[2]);
            if (there == null || there.shuts || there == Stuff.WATER) continue;
            if (there == Stuff.THIN) thin = 1;
            else n++;
        }
        return Math.max(n, thin);
    }

    private static double creeps(Fuel f, double on) {
        return f.creeps + DRIVEN * (on / 25e3) * (on / 25e3);
    }

    /** How much quicker the day takes its fuel than its flame does. */
    double pace(Cell c) {
        // what stands beside it is not in memory: it waits for that as the rest does
        if (day <= 1 || c.lost) return 1;
        long own = Place.key(c.x >> 2, c.y >> 2, c.z >> 2);
        double let = lets.get(own, -1);
        if (let < 0) {
            double anew = 0, all = 0;
            for (int i = -1; i <= 1; i++) for (int k = -1; k <= 1; k++) for (int j = -1; j <= 1; j++) {
                long at = Place.key((c.x >> 2) + i, (c.y >> 2) + j, (c.z >> 2) + k);
                anew += caught.get(at);
                all += burns.get(at);
            }
            lets.put(own, let = 1 - Cell.rise(GROWN, GROWS, anew / Math.max(1, all)));
        }
        return 1 + (day - 1) * let;
    }

    private void burn(Cell c, double in) {
        Fuel f = FUELS[c.stuff.ordinal()];
        boolean room = c.faced == clock, flame = c.stage == Cell.Stage.BURNS;
        double k = warm(c);
        // what comes to it: flames that touch, glow over a gap, the air and the light of its room
        if (!room) c.within = 0;
        if (c.free < 0 || c.asked != turn) {
            c.asked = turn;
            c.free = free(known, c);
            if (flame) c.pace = pace(c);
        }
        boolean open = c.free > 0;
        double comes = (in * TOUCHES + c.warmth) * (open ? 1 : .25), net = comes * Math.max(0, 1 - p4(k / FLAME));
        if (room) net += c.got;
        else if (open) net -= CALM_AIR * (k - world()) + .9 * SIGMA * (p4(k) - p4(world()));
        // whose warmth it is: of the side flames touched it from last
        if (c.via == 0 && in > 0) c.via = ROOM | YARD;
        if (c.via != 0) c.side = c.via;
        int via = c.side == 0 ? ROOM | YARD : c.side;
        c.via = 0;
        if (c.heat < .2 && in == 0) c.side = 0;
        c.on = ((via & ROOM) != 0 ? comes : 0) + (room ? Math.max(0, c.meets) : 0);
        if (flame && c.lit == changes.step()) return;
        if (flame) {
            double pace = c.pace, outer = (via & YARD) != 0 ? comes : 0;
            int yards = Math.max(0, c.free - c.within);
            // a hall was found beside it, or is no more
            if (yards == 0 && c.outer > 0) {
                c.cover = Math.max(c.cover, c.outer);
                c.outer = 0;
            } else if (c.within == 0 && c.cover > 0 && !c.seek) {
                c.outer = Math.max(c.cover, c.outer);
                c.cover = 0;
            }
            if (c.fuel < THROUGH) {
                if (yards > 0) c.outer = Math.max(CAUGHT, c.outer);
                if (c.within > 0) c.cover = Math.max(CAUGHT, c.cover);
            }
            // where it can light nothing more, nobody waits for it: it grows by the day as well
            double grows = c.near != null && c.catches == 0 ? pace : 1;
            if (c.cover > 0 && c.cover < 1) c.cover = Math.min(1, c.cover + dt * grows * creeps(f, c.on));
            if (c.outer > 0 && c.outer < 1) c.outer = Math.min(1, c.outer + dt * grows * creeps(f, outer));
            if (c.cover > 0 || c.within == 0) {
                // a flame warms its own wood; one that has no air left does not
                c.deep += dt * INTO * (Math.max(Math.max(k, c.cover > 0 ? c.skin : 0), 900 * Math.min(1, 2 * c.air)) - world() - c.deep) / HOLDS;
                c.deep *= Math.exp(-dt * PASSES / HOLDS);
            } else if (room) {
                // it burns outside alone: its side to the room is a wall like others, until it has air and is warm enough
                double was = Math.max(world(), c.skin);
                c.skin = was + (c.got * dt - into(c, f, was, dt)) / f.skin;
                if (c.skin > f.lights && c.fresh > least(c.skin) + .03) c.cover = CAUGHT;
            }
            double yard = yards * gives(c, f, OWN, outer, c.outer) * dt;
            burnt += yard;
            double spends = yard + c.spent, all = f.kg * f.joules;
            byDay += spends * (pace - 1);
            c.fuel -= spends * pace / all;
            double alight = (c.cover > 0 ? c.within : 0) + (c.outer > 0 ? yards : 0), most = Math.max(c.cover > 0 ? gives(c, f, OWN, c.on, 1) : 0, c.outer > 0 ? gives(c, f, OWN, outer, 1) : 0);
            c.air = alight > 0 ? Math.clamp(((c.outer > 0 ? yards : 0) + c.breathes) / alight, 0, 1) : 0;
            c.charred = Math.max(c.charred, .55 + .45 * Cell.rise(1, .35, c.fuel));
            c.heat = 1;
            c.coals = Math.min(1, c.coals + dt / BEDS);
            // grass bears nothing, so nobody is asked about it
            if (c.fuel <= 0 && c.stuff == Stuff.GRASS || moment(c) && (c.fuel <= 0 || f.chars < NEVER && Math.max(c.cover, c.outer) >= 1 && c.air > .5 && most < (f.kg >= THICK ? LAST : .7 * LAST))) {
                spent(c);
            } else if (c.fuel <= 0) {
                // it only waits for its moment
                c.chokes = 0;
            } else if (c.wet >= .7) {
                // put out: what is left of it still holds, and can burn again when it is dry
                c.stage = Cell.Stage.WHOLE;
                c.heat = 0;
                c.cover = c.outer = 0;
                c.ember = .25;
                c.near = null;
            } else if ((c.chokes = c.air < .05 ? c.chokes + dt : 0) > SMOTHERS) {
                // no air: the flame is gone, the warmth is not
                c.stage = Cell.Stage.SMOULDERS;
                c.cover = c.outer = 0;
                c.near = null;
            }
            c.ate = c.within > 0 ? c.spent / dt / c.within : 0;
            c.spent = c.breathes = 0;
            return;
        }
        net += c.glows / dt;
        if (c.glows > 0) {
            // nothing new lights by a glow: the day takes of it as well
            c.fuel -= c.glows * pace(c) / (f.kg * f.joules);
            c.glows = 0;
            if (c.fuel <= 0 && (c.stuff == Stuff.GRASS || moment(c))) {
                spent(c);
                return;
            }
        }
        c.spent = c.breathes = 0;
        c.ember = Math.max(0, c.ember - dt * (.007 + .004 * chance(c, 3)));
        c.coals = c.wet > 0 ? 0 : Math.max(0, c.coals - dt / COALS);
        if (c.stuff != Stuff.GLASS) {
            // water has to boil away first
            if (c.wet > 0 && net > 0) {
                double boils = Math.min(net * dt, c.wet * SOAKED * BOILS);
                c.wet -= boils / (SOAKED * BOILS);
                net -= boils / dt;
            }
            net *= net > 0 ? dampness(c) : 1;
        }
        double skin = f.skin, lights = f.lights - world();
        if (f.chars < NEVER) {
            net -= into(c, f, k, dt) / dt;
        }
        double rises = net / (skin * lights);
        c.heat = Math.max(0, c.heat + dt * rises);
        // what a flame is still warming toward its own counts as caught: else the day would take the flame first
        boolean breathes = room && c.fresh > least(k) + .03;
        if (in > 0 && f.kg > 0 && open && (breathes || c.free > c.within) && c.fuel > .999 && c.heat > .2 && c.heat < 1 && rises > RISES) caught.addTo(Place.key(c.x >> 2, c.y >> 2, c.z >> 2), dt / LATELY);
        if (c.stuff == Stuff.GLASS) {
            if (c.heat > 1) go(c);
            return;
        }
        if (c.stage == Cell.Stage.BURNT) return;
        c.stage = c.heat > .45 ? Cell.Stage.SMOULDERS : Cell.Stage.WHOLE;
        c.charred = Math.max(c.charred, Cell.rise(.3, 1, c.heat) * .55);
        if (c.blown > 0) {
            if (clock < c.blown) return;
            c.blown = 0;
            if (c.coals > 0 && open && (room && breathes || c.free > c.within)) {
                light(c, room && breathes ? ROOM | YARD : YARD);
                return;
            }
        }
        if (c.coals > 0 && room && c.within > 0 && c.fresh > FANNED && c.heat <= 1) {
            // air has come back to it
            light(c, ROOM);
            return;
        }
        if (c.heat > 1 && open && in == 0 && c.warmth == 0 && room) {
            // by the air of its room: whose fire that is, if it may spread at all
            if (c.byRoom < 0) {
                c.heat = .99;
                return;
            }
            c.by = c.byRoom;
        }
        // shut in on all sides, or with no air left, it only smoulders
        if (c.heat <= 1 || !open) return;
        // by its room's air the side to the room lights, by a flame that touches the side that flame stands on
        int at = in == 0 && c.warmth == 0 && room ? ROOM : c.warmth > 0 && in == 0 ? YARD : via;
        // a side with a block before it has no air: it only chars, until that block has gone
        if (c.within == 0) at &= ~ROOM;
        if (c.free <= c.within) at &= ~YARD;
        if (!breathes) at &= ~ROOM;
        // it had a fire before, and that comes back over all of it at once
        boolean again = c.fuel < .999;
        if (at == 0) return;
        light(c, at);
        if (again) {
            if (c.cover > 0) c.cover = Math.max(.5, c.cover);
            if (c.outer > 0) c.outer = Math.max(.5, c.outer);
        }
    }

    /** J/m² that go from its skin into what lies behind, and on through the wall. The two are one body: taken to the step's end together, so a long step is no other. */
    private static double into(Cell c, Fuel f, double k, double dt) {
        double both = INTO * (1 / f.skin + 1 / HOLDS), to = INTO * (k - 293 - c.deep) * (1 - Math.exp(-dt * both)) / both;
        c.deep = (c.deep + to / HOLDS) * Math.exp(-dt * PASSES / HOLDS);
        return to;
    }

    // ---- the air of rooms

    static final int OVERHEAD = 12;

    static boolean covered(Place place, int x, int y, int z) {
        for (int k = 1; k <= OVERHEAD; k++) {
            int is = Halls.keepsOff(place.at(x, y + k, z));
            if (is != 0) return is > 0;
        }
        return false;
    }

    /** Says where air is looked for in this step. */
    private void seek() {
        halls.clock = clock;
        halls.begin();
        for (long e : burners.toArray()) {
            // it touches what stands beside and over it, as a block that burns does
            int x = Place.x(e), y = Place.y(e), z = Place.z(e);
            for (int[] s : SIDES) for (int up = 0; up < (s[1] == 0 ? 2 : 1); up++) {
                Cell o = cell(known, x + s[0], y + s[1] + up, z + s[2]);
                if (o == null || !o.stuff.fuel()) continue;
                o.in += Math.min(1, burners.get(e) / 200e3) * (up == 1 ? .35 : .55);
                wake(o);
            }
        }
        for (Cell b : burning) if (b.seek && !b.dead) halls.beside(b);
        lies = pools.toArray();
        for (long p : lies) halls.of(p);
        for (long p : burners.toArray()) halls.of(p);
    }

    /** W that rise over each column of a hall, and the height they rise from; for one hall at a time. */
    private final LongDoubles rises = new LongDoubles(), feet = new LongDoubles();
    /** W/(m² K) where a stream meets a face. */
    private static final double STREAMS = 30;

    /** What flames give a ceiling they meet: as warm as a flame of that strength is at that height (Alpert 1972), {@code .9} of it where no more is than the flame itself. */
    private double jets(int x, int y, int z) {
        double watts = 0, foot = y;
        for (int i = -1; i <= 1; i++) for (int k = -1; k <= 1; k++) {
            long at = Place.key(x + i, 0, z + k);
            double w = rises.get(at);
            if (w <= 0) continue;
            watts += w;
            foot = Math.min(foot, feet.get(at));
        }
        if (watts <= 0) return 0;
        double over = Math.min(900, 16.9 * Math.pow(watts / 1e3, 2 / 3.) / Math.pow(Math.max(.5, y - foot), 5 / 3.)), k = world() + over;
        return STREAMS * over + .5 * SIGMA * (p4(k) - p4(world()));
    }

    private double[] need = {}, sight, flux, area, glowS, glowW, upA, upB, drawn, foot, wide, much, hold;

    private void arrays(int n) {
        if (need.length >= n) return;
        int m = 2 * n + 16;
        need = new double[m]; sight = new double[m]; flux = new double[m]; area = new double[m]; glowS = new double[m]; glowW = new double[m]; upA = new double[m]; upB = new double[m]; drawn = new double[m]; foot = new double[m]; wide = new double[m];
        much = new double[m]; hold = new double[m];
    }

    /** As warm as air would have to be for a flame in it to live as one does over matter that takes {@code on} W/m² from round it: what keeps the gas coming keeps the flame in poorer air (est.: a share of the way to what shines so). */
    private static double lives(double k, double on) {
        return k + LIVES * Math.max(0, Math.sqrt(Math.sqrt(on / SIGMA)) - k);
    }

    private static final double LIVES = .75;

    /** kg of oxygen a kg of air needs at least for a flame: the less the warmer it is. */
    private static double least(double k) {
        return Math.max(.025, .13 - .11 * Math.clamp((k - LEAST_FROM) / 600, 0, 1));
    }

    /** One hall at the beginning of its step: what burns in it takes its air and gives heat, gas and soot at one place; walls and matter take of the heat. Then the air is to move. True: something burns. */
    private boolean burns(Halls.Hall h) {
        Draft a = h.air;
        int n = h.n, faces = h.face.size();
        arrays(n);
        for (int p = 0; p < n; p++) need[p] = sight[p] = flux[p] = upA[p] = upB[p] = drawn[p] = wide[p] = 0;
        for (int p = 0; p < n; p++) foot[p] = a.low[p];
        // what would burn with air enough
        double most = 0;
        boolean news = h.made != made;
        h.made = made;
        int by = -1;
        boolean any = false;
        for (int i = 0; i < faces; i++) {
            Cell c = h.cell[i];
            // one that fire has not touched is looked for only when somebody new was touched since
            if (c == null && news || c != null && c.dead) h.cell[i] = c = cells.get(h.face.get(i));
            if (c == null || c.stage != Cell.Stage.BURNS) continue;
            if (c.lit == changes.step()) {
                any = true;
                continue;
            }
            // also one whose flame is known to stand outside alone: it may yet come through
            any = true;
            if (c.cover <= 0) continue;
            int p = h.of.get(i);
            double takes = gives(c, FUELS[c.stuff.ordinal()], OWN, c.on, c.cover) * dt / PER_OXYGEN;
            need[p] += takes;
            flux[p] += takes * c.on;
            wide[p]++;
            any = true;
            if (c.fuel > most && told.spreads(c.by)) {
                most = c.fuel;
                by = c.by;
            }
        }
        for (long at : lies) {
            int p = h.piece.get(at);
            if (p < 0) continue;
            Cell c = cells.get(at);
            if (c == null) continue;
            need[p] += POOL * c.flames() * dt / PER_OXYGEN;
            wide[p]++;
            any = true;
            if (told.spreads(c.by)) by = c.by;
        }
        if (any) h.by = by;
        // a piece gives what it has over the least, and no more than its share
        for (int p = 0; p < n; p++) {
            double has = a.kg[Draft.O2][p] - least(lives(a.warmth(p), need[p] > 0 ? flux[p] / need[p] : 0)) * a.mass[p];
            double gives = .6 * has, was = h.used[p] * dt;
            // where air goes through a piece in a second, a step that burnt much would leave little for the next and so on by turns: what was used in the last one says what comes
            if (has > 0 && was > 0 && need[p] > Math.min(gives, was)) gives = Math.min(.9 * has, .25 * gives + .75 * was);
            hold[p] = need[p] <= 0 ? has > 0 ? 1 : 0 : Math.clamp(gives / need[p], 0, 1);
            h.used[p] = need[p] * hold[p] / dt;
        }
        double watts = 0;
        rises.clear();
        feet.clear();
        for (int i = 0; i < faces; i++) {
            Cell c = h.cell[i];
            if (c == null || c.stage != Cell.Stage.BURNS || c.cover <= 0 || c.lit == changes.step()) continue;
            int p = h.of.get(i);
            Fuel f = FUELS[c.stuff.ordinal()];
            // without air its own flame warms it no more, but the room still drives gas out of it
            double burns = gives(c, f, OWN, c.on, c.cover) * hold[p] * dt, chokes = c.on > 12e3 ? gives(c, f, 0, c.on, c.cover) * (1 - hold[p]) * dt : 0;
            turn(h, p, burns, chokes, f.joules);
            c.spent += burns + chokes;
            c.breathes += hold[p];
            watts += burns;
            long column = Place.key(c.x, 0, c.z);
            rises.addTo(column, burns / dt * (1 - SIGHT));
            feet.least(column, c.y);
        }
        for (long at : lies) {
            int p = h.piece.get(at);
            Cell c = p < 0 ? null : cells.get(at);
            if (c == null) continue;
            turn(h, p, POOL * c.flames() * hold[p] * dt, 0, 43e6);
            watts += POOL * c.flames() * hold[p] * dt;
        }
        for (long e : burners.toArray()) {
            int p = h.piece.get(e);
            if (p < 0) continue;
            turn(h, p, burners.get(e) * dt, 0, 46e6);
            wide[p] += .1;
            watts += burners.get(e) * dt;
            any = true;
        }
        // char that has lost its flame glows on, in air too poor for one, and keeps itself warm by it
        for (int i = 0; i < faces; i++) {
            Cell c = h.cell[i];
            if (c == null || c.stage != Cell.Stage.SMOULDERS || c.fuel > .999) continue;
            double lives = Cell.rise(DIES, WHOLLY, warm(c));
            if (lives <= 0) continue;
            int p = h.of.get(i);
            double glows = lives * CHAR * Math.clamp((a.share(Draft.O2, p) - .02) / .1, 0, 1) * dt, oxygen = glows / PER_OXYGEN;
            a.kg[Draft.O2][p] -= oxygen;
            a.kg[Draft.STEAM][p] += oxygen;
            c.glows += glows;
            burnt += glows;
            indoors += glows;
        }
        // gas that did not find air where it came from burns where it does
        for (int p = 0; p < n; p++) {
            double gas = a.kg[Draft.FUEL][p];
            if (gas < 1e-9) continue;
            double k = a.warmth(p), has = a.kg[Draft.O2][p] - least(lives(k, need[p] > 0 ? flux[p] / need[p] : 0)) * a.mass[p];
            if (has <= 0 || k < 750 && wide[p] == 0) continue;
            double burns = Math.min(gas * 15e6, .6 * has * PER_OXYGEN) * (1 - Math.exp(-dt));
            a.kg[Draft.FUEL][p] -= burns / 15e6;
            a.kg[Draft.O2][p] -= burns / PER_OXYGEN;
            a.kg[Draft.STEAM][p] += burns / 15e6 + burns / PER_OXYGEN;
            drawn[p] += burns;
            watts += burns;
        }
        h.watts = watts / dt;
        burnt += watts;
        indoors += watts;
        warms(h, any);
        for (int p = 0; p < n; p++) {
            if (drawn[p] <= 0) continue;
            double rises = drawn[p] * (area[p] > 0 ? 1 - SIGHT : 1);
            sight[p] = drawn[p] - rises;
            int top = wide[p] > 0 ? a.plume(p, foot[p], Math.sqrt(wide[p]), rises / dt, h.above, dt) : p;
            a.heat(top, rises);
        }
        // light of the flames goes to what stands round them in the next step's warming: it is kept by the walls until then
        for (int p = 0; p < n; p++) h.light[p] = sight[p] / dt;
        a.gusts = .025 * Math.max(1, Math.hypot(windX, windZ));
        a.begin(dt);
        return any;
    }

    /** And at its end. */
    private void leaves(Halls.Hall h, boolean any) {
        Draft a = h.air;
        int n = h.n;
        // soot lays itself on walls
        for (int p = 0; p < n; p++) a.kg[Draft.SOOT][p] *= Math.exp(-dt / LAYS);
        // and it shines out of its openings
        for (int i = 0; i < h.mouth.size(); i++) {
            int p = a.from[h.lets.get(i)];
            double k = a.warmth(p);
            if (k > a.world + 100) a.heat(p, -Math.min(.3 * (k - a.world) * a.mass[p] * Draft.CP, shines(h, p) * dt));
        }
        if (h.by >= 0) windows(h);
        boolean cold = !any;
        for (int p = 0; p < n && cold; p++) cold = a.warmth(p) < a.world + 20 && h.wall[p] < 20 && a.kg[Draft.SOOT][p] < Halls.THICK / 2 * h.size[p] && a.kg[Draft.FUEL][p] < .002 * a.mass[p];
        if (cold) halls.sleep(h);
    }

    /** W that go by sight through a m² of opening: what the smoke behind it shines, as thick as its piece is wide. */
    private static double shines(Halls.Hall h, int p) {
        double dark = 1 - Math.exp(-DARK * h.air.kg[Draft.SOOT][p] / h.size[p] * 3);
        return dark * SIGMA * (p4(h.air.warmth(p)) - p4(h.air.world));
    }

    /** Of the heat of what comes out of an opening what meets the wall one, two and three blocks over it. */
    private static final double[] OVER_IT = {.8, .5, .3};

    /** Hot gas that leaves by an opening stands along the wall over it, and what of it found no air inside burns there: the way a fire climbs a house from window to window. */
    private void windows(Halls.Hall h) {
        for (int i = 0; i < h.mouth.size(); i++) {
            int side = h.way.get(i), l = h.lets.get(i), p = h.air.from[l];
            double k = h.air.warmth(p);
            if (side < 2 || k < 500 || h.air.there[l] < .05 * h.parts.get(i)) continue;
            if (h.air.share(Draft.FUEL, p) > .003) k = Math.max(k, 1100);
            double gives = .6 * SIGMA * (p4(k) - p4(world())) + ROOM_AIR * (k - world());
            long at = h.mouth.get(i);
            int x = Place.x(at), y = Place.y(at), z = Place.z(at);
            // the wall stands over the opening itself, which is the yard's where no roof is before it; the top of the opening alone: a door is one
            Stuff over = known.at(x, y + 1, z);
            if (over == null || !Halls.walls(over)) {
                x -= SIDES[side][0];
                z -= SIDES[side][2];
                over = known.at(x, y + 1, z);
                if (over == null || !Halls.walls(over)) continue;
            }
            for (int up = 1; up <= OVER_IT.length; up++) {
                Cell o = cell(known, x, y + up, z);
                if (o == null || o.stage == Cell.Stage.BURNT) continue;
                o.in += gives * OVER_IT[up - 1] / TOUCHES;
                o.via |= YARD;
                if (o.stage != Cell.Stage.BURNS) o.by = h.by;
                wake(o);
            }
        }
    }

    /** kW of a m² of a thin layer of petrol (.011 kg/s of it). */
    private static final double POOL = .011 * 43e6;

    /** Fuel and air into gas, heat and soot, at one place in one act. */
    private void turn(Halls.Hall h, int p, double burns, double chokes, double joules) {
        Draft a = h.air;
        double kg = (burns + chokes) / joules;
        a.put(p, Draft.STEAM, burns / joules * (1 - SOOT));
        a.put(p, Draft.SOOT, kg * SOOT);
        if (chokes > 0) a.put(p, Draft.FUEL, chokes / joules * (1 - SOOT));
        double oxygen = burns / PER_OXYGEN;
        a.kg[Draft.O2][p] -= oxygen;
        a.kg[Draft.STEAM][p] += oxygen;
        drawn[p] += burns;
    }

    /** Heat between the air, its smoke, the light of flames and what stands round them. */
    private void warms(Halls.Hall h, boolean any) {
        Draft a = h.air;
        int n = h.n, faces = h.face.size();
        double w4 = p4(a.world);
        for (int p = 0; p < n; p++) area[p] = h.inert[p];
        for (int i = 0; i < faces; i++) area[h.of.get(i)]++;
        // smoke shines by its warmth; a floor sees the smoke over it, through what hangs between
        for (int p = n - 1; p >= 0; p--) {
            double dark = 1 - Math.exp(-DARK * a.kg[Draft.SOOT][p] / h.size[p] * 1.5), shines = SIGMA * p4(a.warmth(p));
            int up = h.above[p];
            glowS[p] = dark * shines + (up < 0 ? 0 : (1 - dark) * glowS[up]);
            glowW[p] = dark + (up < 0 ? 0 : (1 - dark) * glowW[up]);
            upA[p] = dark;
            // no more goes out of a piece in a step than brings it to its walls' warmth
            double cools = area[p] * (ROOM_AIR + 4 * dark * SIGMA * p4(a.warmth(p)) / a.warmth(p)) * dt / (a.mass[p] * Draft.CP);
            much[p] = cools > 1e-9 ? (1 - Math.exp(-cools)) / cools : 1;
        }
        for (int p = 0; p < n; p++) {
            if (h.inert[p] == 0) continue;
            double k = a.world + h.wall[p], light = h.light[p] / Math.max(1, area[p]);
            double f = much[p] * (ROOM_AIR * (a.warmth(p) - k) + upA[p] * SIGMA * (p4(a.warmth(p)) - p4(k)));
            double down = h.floor[p] / (double) h.inert[p] * much[p] * seen(h, p, k);
            a.heat(p, -f * h.inert[p] * dt);
            takes(h, p, down * h.inert[p] * dt);
            toWalls += (f + down + light) * h.inert[p] * dt;
            h.wall[p] = Math.max(0, h.wall[p] + dt * (f + down + light - DEEP * h.wall[p]) / WALL);
        }
        for (int i = 0; i < faces; i++) {
            int p = h.of.get(i);
            Cell c = h.cell[i];
            byte side = h.side.get(i);
            double light = h.light[p] / Math.max(1, area[p]), sees = side == Halls.FLOOR ? 1 : side == Halls.WALL ? .4 : 0;
            if (c == null) {
                // cold matter in cool air is nobody
                if (a.warmth(p) < a.world + 40 && light + sees * (glowS[p] - glowW[p] * SIGMA * w4) < 500) continue;
                h.cell[i] = c = cell(known, Place.x(h.face.get(i)), Place.y(h.face.get(i)), Place.z(h.face.get(i)));
                if (c == null) continue;
            }
            // burnt out and cooled below a glow it is a wall like others, and nobody asks it any more
            if (c.stage == Cell.Stage.BURNT && !c.active) continue;
            boolean burns = c.stage == Cell.Stage.BURNS;
            double jet = side == Halls.CEILING && any ? jets(c.x, c.y, c.z) * (c.heat < 1 ? 1 : .5) : 0;
            double k = !burns ? warm(c) : c.cover > 0 ? Math.max(700 * Math.min(1, c.air * 3), warm(c)) : Math.max(a.world, c.skin);
            // warm from the yard's side alone: a block is a metre of wood, and that does not come through it
            if (c.side == YARD && !burns) k = Math.min(k, a.warmth(p));
            if (burns && c.cover > 0) k = face(h, p, c, k, light + jet, sees, c.ate);
            double f = much[p] * (ROOM_AIR * (a.warmth(p) - k) + upA[p] * SIGMA * (p4(a.warmth(p)) - p4(k))), down = sees * much[p] * seen(h, p, k);
            a.heat(p, -f * dt);
            takes(h, p, down * dt);
            if (jet > 0) a.heat(p, -jet * dt);
            double to = f + down + light + jet;
            // what comes to it, whatever it sends back
            double comes = to + much[p] * (upA[p] + (h.above[p] < 0 ? 0 : sees * (1 - upA[p]) * glowW[h.above[p]])) * SIGMA * p4(k);
            toWalls += to * dt;
            if (c.faced != clock) {
                c.faced = clock;
                c.got = to;
                c.meets = comes;
                c.within = 0;
                c.fresh = 0;
                c.byRoom = h.by;
            }
            c.got = Math.max(c.got, to);
            c.meets = Math.max(c.meets, comes);
            c.within++;
            if (c.fresh < a.share(Draft.O2, p)) c.fresh = a.share(Draft.O2, p);
            if (side != Halls.FLOOR && a.kg[Draft.SOOT][p] > Halls.THICK * h.size[p]) soot(c, dt * .02 * Math.min(1, (a.warmth(p) - a.world) / 500));
            wake(c);
        }
    }

    /** J a kg of wood takes to become gas: some eighth of what it gives. */
    private static final double GASIFIES = 1.8e6;

    /**
     * How warm the face of what burns is, K: it takes of the heat that comes only what turns its wood to gas and what goes on into the wood, and is as warm as it must be to send the rest back. So a room that burns on all sides keeps its heat.
     *
     * @param least as warm as it is in any case, by its own flame; {@code gives}: W/m² its gas has given
     */
    private double face(Halls.Hall h, int p, Cell c, double least, double bare, double sees, double gives) {
        double air = h.air.warmth(p), turns = gives / FUELS[c.stuff.ordinal()].joules * GASIFIES, behind = h.air.world + c.deep, k = Math.max(least, c.skin);
        for (int i = 0; i < 4; i++) {
            int up = h.above[p];
            double w = upA[p] + (up < 0 ? 0 : sees * (1 - upA[p]) * glowW[up]), off = much[p] * (ROOM_AIR * (air - k) + upA[p] * SIGMA * (p4(air) - p4(k)) + sees * seen(h, p, k)) + bare - turns - INTO * (k - behind);
            k = Math.max(least, k + off / (much[p] * (ROOM_AIR + 4 * w * SIGMA * k * k * k) + INTO));
        }
        return c.skin = k;
    }

    /** W/m² a face looking up takes from the smoke over its own piece. */
    private double seen(Halls.Hall h, int p, double k) {
        int up = h.above[p];
        return up < 0 ? 0 : (1 - upA[p]) * (glowS[up] - glowW[up] * SIGMA * p4(k));
    }

    /** J that left the smoke over a piece by sight: each layer gives by what it shone. */
    private void takes(Halls.Hall h, int p, double joules) {
        double rest = joules;
        for (int up = h.above[p], i = 0; up >= 0; up = h.above[up], i++) {
            double part = glowS[up] <= 0 ? 1 : upA[up] * SIGMA * p4(h.air.warmth(up)) / glowS[up];
            double gives = h.above[up] < 0 ? rest : rest * Math.clamp(part, 0, 1);
            h.air.heat(up, -gives);
            rest -= gives;
        }
    }

    /** It has burnt out: it stays as char, or is gone. */
    private void spent(Cell c) {
        if (chance(c, 2) < c.stuff.stays) {
            c.stage = Cell.Stage.BURNT;
            c.charred = 1;
            c.coals = 0;
            c.near = null;
        } else {
            go(c);
            if (c.stuff != Stuff.LEAVES && c.stuff != Stuff.GRASS) fall(c);
        }
    }

    private void go(Cell c) {
        changes.at(c.x, c.y, c.z);
        if (!c.stuff.fuel()) opens.at(c.x, c.y, c.z);
        known.set(c.x, c.y, c.z, Stuff.AIR);
        for (int[] s : SIDES) {
            Cell o = cells.get(Place.key(c.x + s[0], c.y + s[1], c.z + s[2]));
            if (o != null) o.free = -1;
        }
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
        // it lies there in a heap, not on a corner
        if (o.stage == Cell.Stage.BURNS && o.cover > 0) o.cover = Math.max(o.cover, .7);
        if (o.stage == Cell.Stage.BURNS && o.outer > 0) o.outer = Math.max(o.outer, .7);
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
