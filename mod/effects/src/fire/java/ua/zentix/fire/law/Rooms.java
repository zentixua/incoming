package ua.zentix.fire.law;

import it.unimi.dsi.fastutil.booleans.BooleanArrayList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntConsumer;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Indoors;
import ua.zentix.base.api.Roofs;

/**
 * Hot gas shut in under a roof, in two layers and not as a simulation of gas: the heat of what burns in a room against what its walls take and its
 * openings let out. The hot part hangs from the ceiling and lights what is up there; the air below it can be breathed.
 */
final class Rooms {
    /**
     * @param from   height the lower edge of the smoke hangs at
     * @param heat   1 is a flame's
     * @param lights the part of the heat that may light what is up there: that of fires which spread
     * @param by     whose flames those are
     * @param cools  how far the gas goes until walls have left a third of its heat, m
     * @param fires  where it burns, by cubes of four, fires that may not spread too; null: no place of the room is far from any other
     */
    record Room(double from, double heat, double lights, int by, double cools, long @Nullable [] fires) {
        /** The part of its heat that the gas still has at a place to light what stands there: a shaft is hot over its fire, and its top many floors up is not yet. It is smoke there all the same. */
        double reaches(int x, int y, int z) {
            if (fires == null) return 1;
            double near = Double.MAX_VALUE;
            for (long f : fires) {
                double dx = x - (Place.x(f) * 4 + 1.5), dy = y - (Place.y(f) * 4 + 1.5), dz = z - (Place.z(f) * 4 + 1.5);
                near = Math.min(near, dx * dx + dy * dy + dz * dz);
                if (near <= MIXED * MIXED) return 1;
            }
            return Math.exp((MIXED - Math.sqrt(near)) / cools);
        }
    }

    /** So far round its flames the gas of a room is one, m (est.): most of a house is no further from what burns in it. */
    private static final double MIXED = 12;
    /**
     * What gas passing at some 3 m/s carries against what a wall takes of it, both by degree: .4 kg/m³ at 600 °C, 1.1 kJ/(kg K), and 25 W/(m² K) of a wall in a fire
     * (EN 1991-1-2). Times its volume by its walls it is how far the gas goes until it has lost two thirds of its heat.
     */
    private static final double CARRIES = 50;

    /** The air of one room and what stands round it: kept as long as no block there becomes another, for most of a town stands as it stood three seconds ago. */
    private static final class Air {
        /** Its places in the order they were found; the first is where the search began. */
        final LongArrayList places = new LongArrayList();
        /** The same by their number, once all are read: every creature that breathes asks in every tick whether its head is in one, and a hall has 25,000. */
        long[] sorted = {};
        /** What takes soot at the sides of its places, one after another: where it stands, beside which place, whether it is a wall, and its cell as last seen. */
        final LongArrayList beside = new LongArrayList();
        final IntArrayList of = new IntArrayList();
        final BooleanArrayList wall = new BooleanArrayList();
        Cell[] cells = {};
        int walls, openings;
        /** What it is open by for the height of its roof ({@link Indoors#tall}). */
        double tall;
        /** The highest that was looked for a roof. */
        int roofs;
        /** Its corners. */
        int x0 = Integer.MAX_VALUE, y0 = x0, z0 = x0, x1 = Integer.MIN_VALUE, y1 = x1, z1 = x1;
        /** Too big to fill, or open to one that is. */
        boolean hall;
        /** It cannot be kept: part of it was not in memory or belongs to another now, or it is a hall only by the one it is open to. */
        boolean lost;
        /** Fuel lies burning in it. */
        boolean pools;
        /** The step it was read in, and the last search that came by. */
        long read, search;
        @Nullable Room room;

        void add(long at, int x, int y, int z) {
            places.add(at);
            x0 = Math.min(x0, x);
            y0 = Math.min(y0, y);
            z0 = Math.min(z0, z);
            x1 = Math.max(x1, x);
            y1 = Math.max(y1, y);
            z1 = Math.max(z1, z);
        }

        void touches(long at, int place, boolean is) {
            beside.add(at);
            of.add(place);
            wall.add(is);
        }
    }

    /** The rooms with smoke as one search left them; never changed, nor are the places of an air once it is read. */
    private record Smoke(Air[] airs, Room[] rooms, Long2ObjectOpenHashMap<IntArrayList> columns) {
        static final Smoke NONE = new Smoke(new Air[0], new Room[0], new Long2ObjectOpenHashMap<>());

        static Smoke of(List<Air> smoky) {
            if (smoky.isEmpty()) return NONE;
            // by columns of 16: every creature that breathes asks each tick
            Long2ObjectOpenHashMap<IntArrayList> columns = new Long2ObjectOpenHashMap<>();
            for (int i = 0; i < smoky.size(); i++) {
                Air a = smoky.get(i);
                for (int x = a.x0 >> 4; x <= a.x1 >> 4; x++) for (int z = a.z0 >> 4; z <= a.z1 >> 4; z++) columns.computeIfAbsent(Place.key(x, 0, z), k -> new IntArrayList(4)).add(i);
            }
            return new Smoke(smoky.toArray(Air[]::new), smoky.stream().map(a -> a.room).toArray(Room[]::new), columns);
        }

        double at(int x, int y, int z, double height) {
            IntArrayList near = columns.get(Place.key(x >> 4, 0, z >> 4));
            for (int k = 0; near != null && k < near.size(); k++) {
                int i = near.getInt(k);
                Air a = airs[i];
                if (x < a.x0 || x > a.x1 || z < a.z0 || z > a.z1 || y < a.y0 || y > a.y1 || height < rooms[i].from || Arrays.binarySearch(a.sorted, Place.key(x, y, z)) < 0) continue;
                return rooms[i].heat;
            }
            return 0;
        }
    }

    /** How much air is looked at for one room: a hall of as much is open air to its smoke, and one of more is not looked through. */
    private static final Indoors INDOORS = Indoors.of(25_600);
    /** A flame or a block with nothing over it for this many blocks is rained on and gives its heat to the sky; a room's roof may be higher. */
    static final int OVERHEAD = 12;

    /** Searches a room is kept for after the last fire in it. */
    private static final int KEPT = 10;
    /** Places let go of in one unit of work, about. */
    private static final int LEAVE = 20_000;
    /** Places of a room looked round in one unit: a hall takes several. */
    private static final int PART = 4000;

    private final Place place;
    private final Changes changes;
    /** Where fuel lies burning. */
    private final LongOpenHashSet pools;
    /** The room of each place, of all that are kept. */
    private final Cubes<Air> airs = new Cubes<>();
    private final List<Air> kept = new ArrayList<>();
    /** Those with smoke in them. */
    private List<Air> smoky = List.of();
    /** What {@link #at} answers by, made anew with each search: whoever asks may be on another thread than the law. */
    private volatile Smoke smoke = Smoke.NONE;
    /** The number of the search under way or last done, and of the last one done. */
    private long search, done;

    // ---- the search under way ----
    private List<Air> now = List.of();
    private final Roofs roofs;
    /** Something that was asked for was not in memory. */
    private boolean blind;
    /** What burns: of a thousand cells round a room a few do. */
    private final Marks burns = new Marks(1 << 16);
    /** How many of {@link #kept} its end has looked through, and how many of them stay. */
    private int seen, stay;
    /** The highest place asked for a roof. */
    private int high;
    /** The room that is being read, the next of its places to look round, its leaves and grass, which let gas by and take its soot, and whether it is a hall only by another. */
    private @Nullable Air reading;
    private int look;
    private LongOpenHashSet soft = new LongOpenHashSet(0);
    private boolean byOther;

    Rooms(Place place, Changes changes, LongOpenHashSet pools) {
        this.place = place;
        this.changes = changes;
        this.pools = pools;
        roofs = new Roofs(new Roofs.Sky() {
            @Override
            public int at(int x, int y, int z) {
                return keepsOff(place.at(x, y, z));
            }

            @Override
            public int top(int x, int z) {
                return place.top(x, z);
            }
        });
    }

    /** Heat of the smoke at a point, on any thread: its edge may cross a block, and a head that crouches is under it in the block it stood in. */
    double at(double x, double y, double z) {
        return smoke.at((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z), y);
    }

    /** The room whose gas is in a place; null: none is. */
    @Nullable Room gas(long at) {
        Air a = airs.get(at);
        return a == null || a.room == null || a.search < done || Place.y(at) + 1 <= a.room.from ? null : a.room;
    }

    /** Whether there is gas anywhere. */
    boolean any() {
        return !smoky.isEmpty();
    }

    /** Whether any room is kept, with gas or without. */
    boolean keeps() {
        return !kept.isEmpty();
    }

    /** Whose flames filled the rooms. */
    void acting(IntConsumer by) {
        for (Air a : smoky) by.accept(a.room.by);
    }

    void clear() {
        airs.clear();
        kept.clear();
        seen = stay = 0;
        reading = null;
        smoky = List.of();
        smoke = Smoke.NONE;
    }

    static boolean covered(Place place, int x, int y, int z) {
        for (int k = 1; k <= OVERHEAD; k++) {
            int is = keepsOff(place.at(x, y + k, z));
            if (is != 0) return is > 0;
        }
        return false;
    }

    private static int keepsOff(@Nullable Stuff s) {
        return s == null ? -1 : s != Stuff.AIR && s != Stuff.LEAVES && s != Stuff.GRASS ? 1 : 0;
    }

    /** Has a roof, and does not stand at its edge: air under the eaves is out of doors. How far up the roof is; 0: it is out of doors. */
    private int inside(int x, int y, int z) {
        int up = roof(x, y, z);
        if (up <= 0) return 0;
        for (int s = 2; s < 6; s++) {
            int a = x + Fire.SIDES[s][0], b = z + Fire.SIDES[s][2];
            Stuff there = place.at(a, y, b);
            blind |= there == null;
            if (there == null || !there.shuts && roof(a, y, b) <= 0) return 0;
        }
        return up;
    }

    /** Asked many times over in one search. */
    private int roof(int x, int y, int z) {
        int up = roofs.over(x, y, z);
        high = Math.max(high, y + (up > 0 ? up : Indoors.HIGH));
        blind |= up < 0;
        return up;
    }

    // ---- finds the rooms anew: begin, every burning cell, end ----

    void begin(List<Cell> burning) {
        search++;
        burns.clear();
        for (Cell c : burning) burns.add(Place.key(c.x, c.y, c.z));
        for (Air a : kept) a.pools = false;
        for (long at : pools) {
            Air a = airs.get(at);
            if (a != null) a.pools = true;
        }
        now = new ArrayList<>();
        roofs.clear();
    }

    /** A room is read in part: {@link #beside} is asked again with the same cell. */
    boolean reads() {
        return reading != null;
    }

    /** Looks at the rooms a burning cell stands beside; {@code dt}: seconds since the last search, for the soot. True if there was one it had not come by. */
    boolean beside(Fire fire, Cell b, double dt) {
        boolean any = reading != null;
        if (any && !read(fire, dt)) return true;
        for (int[] s : Fire.SIDES) {
            int x = b.x + s[0], y = b.y + s[1], z = b.z + s[2];
            long at = Place.key(x, y, z);
            Air a = airs.get(at);
            if (a != null && a.search == search) continue;
            // the order its flames and its soot are counted in goes by where it was entered
            if (a == null || a.places.getLong(0) != at || !holds(a)) {
                if (!gas(place.at(x, y, z)) || inside(x, y, z) <= 0) continue;
                any = true;
                begin(x, y, z);
                if (!read(fire, dt)) return true;
                continue;
            }
            any = true;
            a.search = search;
            if (!a.hall) fill(fire, a, dt);
        }
        return any;
    }

    /** Roofs are looked for over what stands two aside as well. */
    private boolean holds(Air a) {
        return !a.lost && changes.holds(a.read, a.places.getLong(0), a.x0 - 2, a.y0 - 1, a.z0 - 2, a.x1 + 2, Math.max(a.roofs, a.y1 + 1), a.z1 + 2);
    }

    /** Lets go, a part at a time, of all that is not worth keeping; true: done. In a town on fire more is read anew in one search than one part takes: whatever was left over would pile up. */
    boolean end() {
        if (seen == 0) {
            done = search;
            smoky = now;
            smoke = Smoke.of(now);
            roofs.clear();
        }
        for (int left = LEAVE; seen < kept.size(); seen++) {
            Air a = kept.get(seen);
            if (a.search == done || !a.lost && a.search > done - KEPT) {
                kept.set(stay++, a);
                continue;
            }
            if (left <= 0) return false;
            left -= a.places.size();
            for (int i = 0; i < a.places.size(); i++) airs.remove(a.places.getLong(i), a);
        }
        kept.subList(stay, seen).clear();
        seen = stay = 0;
        return true;
    }

    /** Places of all rooms that are kept. */
    int places() {
        int n = 0;
        for (Air a : kept) n += a.places.size();
        return n;
    }

    private void begin(int x0, int y0, int z0) {
        Air a = reading = new Air();
        a.read = changes.step();
        a.search = search;
        look = 0;
        byOther = blind = false;
        high = Integer.MIN_VALUE;
        soft = new LongOpenHashSet(0);
        claim(a, Place.key(x0, y0, z0), x0, y0, z0);
    }

    /** Reads a part of the room begun; true: all of it is read, and filled. */
    private boolean read(Fire fire, double dt) {
        Air a = reading;
        // those behind the one looked at are still to be
        for (int end = look + PART; look < a.places.size() && !a.hall; look++) {
            if (look == end) return false;
            int i = look;
            long at = a.places.getLong(i);
            int ax = Place.x(at), ay = Place.y(at), az = Place.z(at);
            boolean hall = i + 1 >= INDOORS.most;
            for (int[] d : Fire.SIDES) {
                int x = ax + d[0], y = ay + d[1], z = az + d[2];
                long key = Place.key(x, y, z);
                Air other = airs.get(key);
                if (other != null && other.search == search) {
                    hall |= other.hall;
                    byOther |= other.hall;
                    if (soft.contains(key)) a.touches(key, i, false);
                    continue;
                }
                Stuff s = place.at(x, y, z);
                blind |= s == null;
                boolean wall = s != null && (s.shuts || s == Stuff.THIN);
                if (wall) {
                    a.walls++;
                } else {
                    int up = s == null ? 0 : inside(x, y, z);
                    if (up <= 0) {
                        a.openings++;
                    } else {
                        claim(a, key, x, y, z);
                        a.tall += Indoors.tall(up);
                        if (s == Stuff.LEAVES || s == Stuff.GRASS) soft.add(key);
                    }
                }
                if (s == null || s != Stuff.AIR && s != Stuff.HOLDS && s != Stuff.WATER) a.touches(key, i, wall);
            }
            a.hall = hall;
        }
        a.lost = blind || byOther;
        a.roofs = high;
        for (int i = 0; i < a.places.size() && !a.pools && !pools.isEmpty(); i++) a.pools = pools.contains(a.places.getLong(i));
        a.cells = new Cell[a.hall ? 0 : a.beside.size()];
        kept.add(a);
        reading = null;
        if (!a.hall) {
            a.sorted = a.places.toLongArray();
            Arrays.sort(a.sorted);
            fill(fire, a, dt);
        }
        return true;
    }

    private void claim(Air a, long key, int x, int y, int z) {
        Air was = airs.put(key, a);
        if (was != null) was.lost = true;
        a.add(key, x, y, z);
    }

    /** Its heat by what burns round it now, and the soot of it. */
    private void fill(Fire fire, Air a, double dt) {
        int size = a.places.size();
        double far = INDOORS.open(size) + a.tall * Indoors.empty(size) / size, holds = far > 0 ? Indoors.holds(size, far) : 1;
        if (holds <= 0) return;
        Flames flames = new Flames(fire, Math.hypot(Math.hypot(a.x1 - a.x0, a.z1 - a.z0), a.y1 - a.y0) > MIXED);
        int next = a.pools ? 0 : a.places.size();
        for (int i = 0; i < a.cells.length; i++) {
            for (; next <= a.of.getInt(i); next++) pool(fire, a, next, flames);
            if (!a.wall.getBoolean(i) || !burns.may(a.beside.getLong(i))) continue;
            Cell c = fire.at(a.beside.getLong(i));
            if (c != null) flames.add(c);
        }
        for (; next < a.places.size(); next++) pool(fire, a, next, flames);
        double takes = .1 * a.walls + 1.5 * (a.openings + far) + 1, heat = holds * Math.min(1.2, flames.all / takes);
        double from = a.y1 + 1 - Math.clamp(heat * 1.5, .1, .92) * (a.y1 + 1 - a.y0);
        a.room = new Room(from, heat, holds * Math.min(1.2, flames.spread / takes), flames.by, CARRIES * size / Math.max(1, a.walls), flames.places());
        now.add(a);
        double soot = dt * .02 * heat;
        for (int i = 0; i < a.cells.length; i++) {
            if (Place.y(a.places.getLong(a.of.getInt(i))) + 1 <= from) continue;
            Cell c = a.cells[i];
            if (c == null || c.dead) a.cells[i] = c = fire.sooted(a.beside.getLong(i));
            if (c != null) fire.soot(c, soot);
        }
    }

    private void pool(Fire fire, Air a, int i, Flames flames) {
        Cell c = pools.contains(a.places.getLong(i)) ? fire.at(a.places.getLong(i)) : null;
        if (c != null) flames.add(c);
    }

    /** What burns in a room, and of it what may spread. */
    private static final class Flames {
        final Fire fire;
        double all, spread, most;
        int by;
        /** Where they are, by cubes of four; null: it does not matter. */
        final @Nullable LongOpenHashSet at;

        Flames(Fire fire, boolean far) {
            this.fire = fire;
            at = far ? new LongOpenHashSet() : null;
        }

        long @Nullable [] places() {
            return at == null || at.isEmpty() ? null : at.toLongArray();
        }

        void add(Cell c) {
            double f = c.flames();
            all += f;
            if (f > 0 && at != null) at.add(Place.key(c.x >> 2, c.y >> 2, c.z >> 2));
            if (f <= 0 || !fire.spreads(c.by)) return;
            spread += f;
            if (f <= most) return;
            most = f;
            by = c.by;
        }
    }

    private static boolean gas(@Nullable Stuff s) {
        return s == Stuff.AIR || s == Stuff.HOLDS;
    }
}
