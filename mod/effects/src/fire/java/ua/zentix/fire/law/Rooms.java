package ua.zentix.fire.law;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import org.jetbrains.annotations.Nullable;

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
     */
    record Room(double from, double heat, double lights, int by) {}

    /** Places of air looked at for one room: a hall beyond it counts as open, its smoke never comes down to a head. */
    private static final int MOST = 6000;
    /** A place with nothing over it for this many blocks is under the sky. */
    private static final int OVERHEAD = 12;

    private final Place place;
    /** The room by place, only where its gas is. */
    Long2ObjectOpenHashMap<Room> gas = new Long2ObjectOpenHashMap<>();

    // ---- the search under way ----
    private Long2ObjectOpenHashMap<Room> found = gas;
    private LongOpenHashSet seen = new LongOpenHashSet(), big = seen;
    /** By column the last run of places found to have a roof: from the low half on, below the high one. */
    private Long2LongOpenHashMap under = new Long2LongOpenHashMap();
    private LongOpenHashSet bare = new LongOpenHashSet();

    Rooms(Place place) {
        this.place = place;
    }

    /** Heat of the smoke at a point: its edge may cross a block, and a head that crouches is under it in the block it stood in. */
    double at(double x, double y, double z) {
        Room r = gas.get(Place.key((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z)));
        return r == null || y < r.from ? 0 : r.heat;
    }

    static boolean covered(Place place, int x, int y, int z) {
        return over(place, x, y, z) > 0;
    }

    /** How far up the first thing is that keeps the sky off; 0: none is. */
    private static int over(Place place, int x, int y, int z) {
        for (int k = 1; k <= OVERHEAD; k++) {
            Stuff s = place.at(x, y + k, z);
            if (s == null) return 0;
            if (s != Stuff.AIR && s != Stuff.LEAVES && s != Stuff.GRASS) return k;
        }
        return 0;
    }

    /** Has a roof, and does not stand at its edge: air under the eaves is out of doors. */
    private boolean inside(int x, int y, int z) {
        if (!roofed(x, y, z)) return false;
        for (int s = 2; s < 6; s++) {
            int a = x + Fire.SIDES[s][0], b = z + Fire.SIDES[s][2];
            Stuff there = place.at(a, y, b);
            if (there == null || !there.shuts && !roofed(a, y, b)) return false;
        }
        return true;
    }

    /** Asked many times over in one search. */
    private boolean roofed(int x, int y, int z) {
        long column = Place.key(x, 0, z), run = under.get(column);
        // all of a column between a floor and the roof found over it
        if (y >= (int) run && y < (int) (run >> 32)) return true;
        long key = Place.key(x, y, z);
        if (bare.contains(key)) return false;
        int over = over(place, x, y, z);
        if (over == 0) bare.add(key);
        else under.put(column, (long) (y + over) << 32 | y & 0xFFFFFFFFL);
        return over > 0;
    }

    // ---- finds the rooms anew: begin, every burning cell, end ----

    void begin() {
        found = new Long2ObjectOpenHashMap<>();
        seen = new LongOpenHashSet();
        big = new LongOpenHashSet();
        under = new Long2LongOpenHashMap();
        bare = new LongOpenHashSet();
    }

    /** Looks at the rooms a burning cell stands beside; {@code dt}: seconds since the last search, for the soot. True if there was a new one. */
    boolean beside(Fire fire, Cell b, double dt) {
        boolean any = false;
        for (int[] s : Fire.SIDES) {
            int x = b.x + s[0], y = b.y + s[1], z = b.z + s[2];
            if (seen.contains(Place.key(x, y, z)) || !gas(place.at(x, y, z)) || !inside(x, y, z)) continue;
            room(fire, x, y, z, dt);
            any = true;
        }
        return any;
    }

    void end() {
        gas = found;
        under = new Long2LongOpenHashMap();
        bare = new LongOpenHashSet();
    }

    private void room(Fire fire, int x0, int y0, int z0, double dt) {
        // those behind the one looked at are still to be
        LongArrayList air = new LongArrayList();
        air.add(Place.key(x0, y0, z0));
        seen.add(Place.key(x0, y0, z0));
        int walls = 0, openings = 0, low = y0, top = y0;
        Flames flames = new Flames(fire);
        boolean hall = false;
        for (int i = 0; i < air.size() && !hall; i++) {
            long a = air.getLong(i);
            int ax = Place.x(a), ay = Place.y(a), az = Place.z(a);
            Cell pool = fire.at(ax, ay, az);
            if (pool != null) flames.add(pool);
            hall = i + 1 >= MOST;
            low = Math.min(low, ay);
            top = Math.max(top, ay);
            for (int[] d : Fire.SIDES) {
                int x = ax + d[0], y = ay + d[1], z = az + d[2];
                long key = Place.key(x, y, z);
                if (seen.contains(key)) {
                    hall |= big.contains(key);
                    continue;
                }
                Stuff s = place.at(x, y, z);
                if (s != null && (s.shuts || s == Stuff.THIN)) {
                    walls++;
                    Cell c = fire.at(x, y, z);
                    if (c != null) flames.add(c);
                } else if (s == null || !inside(x, y, z)) {
                    openings++;
                } else {
                    seen.add(key);
                    air.add(key);
                }
            }
        }
        if (hall) {
            big.addAll(air);
            return;
        }
        double takes = .1 * walls + 1.5 * openings + 1, heat = Math.min(1.2, flames.all / takes);
        double from = top + 1 - Math.clamp(heat * 1.5, .1, .92) * (top + 1 - low);
        Room room = new Room(from, heat, Math.min(1.2, flames.spread / takes), flames.by);
        for (int i = 0; i < air.size(); i++) {
            long a = air.getLong(i);
            int x = Place.x(a), y = Place.y(a), z = Place.z(a);
            if (y + 1 <= from) continue;
            found.put(a, room);
            for (int[] d : Fire.SIDES) fire.soot(x + d[0], y + d[1], z + d[2], dt * .02 * heat);
        }
    }

    /** What burns in a room, and of it what may spread. */
    private static final class Flames {
        final Fire fire;
        double all, spread, most;
        int by;

        Flames(Fire fire) {
            this.fire = fire;
        }

        void add(Cell c) {
            double f = c.flames();
            all += f;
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
