package ua.zentix.fire.law;

import it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import org.jetbrains.annotations.Nullable;

/**
 * Hot gas shut in under a roof, in two layers and not as a simulation of gas: the heat of what burns in a room against what its walls take and its
 * openings let out. The hot part hangs from the ceiling and lights what is up there; the air below it can be breathed.
 */
final class Rooms {
    /**
     * @param from     height the lower edge of the smoke hangs at
     * @param top      height of the ceiling
     * @param heat     1 is a flame's
     * @param lights   the part of the heat that may light what is up there: that of fires which spread
     * @param by       whose flames those are
     * @param openings places its air goes out by
     */
    record Room(double from, double top, double heat, double lights, int by, int openings) {}

    /** Places of air looked at for one room: a hall beyond it counts as open, its smoke never comes down to a head. */
    private static final int MOST = 6000;
    /** A place with nothing over it for this many blocks is under the sky. */
    private static final int OVERHEAD = 12;

    private final Place place;
    /** The room by place, only where its gas is. */
    Long2ObjectOpenHashMap<Room> gas = new Long2ObjectOpenHashMap<>();
    List<Room> all = List.of();

    // ---- the search under way ----
    private Long2ObjectOpenHashMap<Room> found = gas;
    private List<Room> now = List.of();
    private LongOpenHashSet seen = new LongOpenHashSet(), big = seen;
    private Long2BooleanOpenHashMap roofed = new Long2BooleanOpenHashMap();

    Rooms(Place place) {
        this.place = place;
    }

    /** Heat of the smoke at a point: its edge may cross a block, and a head that crouches is under it in the block it stood in. */
    double at(double x, double y, double z) {
        Room r = gas.get(Place.key((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z)));
        return r == null || y < r.from ? 0 : r.heat;
    }

    boolean covered(int x, int y, int z) {
        for (int k = 1; k <= OVERHEAD; k++) {
            Stuff s = place.at(x, y + k, z);
            if (s == null) return false;
            if (s != Stuff.AIR && s != Stuff.LEAVES && s != Stuff.GRASS) return true;
        }
        return false;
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
        long key = Place.key(x, y, z);
        if (roofed.containsKey(key)) return roofed.get(key);
        boolean is = covered(x, y, z);
        roofed.put(key, is);
        return is;
    }

    // ---- finds the rooms anew: begin, every burning cell, end ----

    void begin() {
        found = new Long2ObjectOpenHashMap<>();
        now = new ArrayList<>();
        seen = new LongOpenHashSet();
        big = new LongOpenHashSet();
        roofed = new Long2BooleanOpenHashMap();
    }

    /** Looks at the rooms a burning cell stands beside; {@code dt}: seconds since the last search, for the soot. True if there was a new one. */
    boolean beside(Fire fire, Cell b, double dt) {
        boolean any = false;
        for (int[] s : Fire.SIDES) {
            int x = b.x + s[0], y = b.y + s[1], z = b.z + s[2];
            if (seen.contains(Place.key(x, y, z)) || !gas(place.at(x, y, z)) || !inside(x, y, z)) continue;
            Room r = room(fire, x, y, z, dt);
            if (r != null) now.add(r);
            any = true;
        }
        return any;
    }

    void end() {
        gas = found;
        all = now;
        roofed = new Long2BooleanOpenHashMap();
    }

    private @Nullable Room room(Fire fire, int x0, int y0, int z0, double dt) {
        ArrayDeque<int[]> todo = new ArrayDeque<>();
        List<int[]> air = new ArrayList<>();
        todo.add(new int[]{x0, y0, z0});
        seen.add(Place.key(x0, y0, z0));
        int walls = 0, openings = 0, low = y0, top = y0;
        Flames flames = new Flames(fire);
        boolean hall = false;
        while (!todo.isEmpty() && !hall) {
            int[] a = todo.poll();
            air.add(a);
            Cell pool = fire.at(a[0], a[1], a[2]);
            if (pool != null) flames.add(pool);
            hall = air.size() >= MOST;
            low = Math.min(low, a[1]);
            top = Math.max(top, a[1]);
            for (int[] d : Fire.SIDES) {
                int x = a[0] + d[0], y = a[1] + d[1], z = a[2] + d[2];
                Stuff s = place.at(x, y, z);
                if (s != null && (s.shuts || s == Stuff.THIN)) {
                    walls++;
                    Cell c = fire.at(x, y, z);
                    if (c != null) flames.add(c);
                } else if (s == null || !inside(x, y, z)) {
                    openings++;
                } else if (big.contains(Place.key(x, y, z))) {
                    hall = true;
                } else if (seen.add(Place.key(x, y, z))) {
                    todo.add(new int[]{x, y, z});
                }
            }
        }
        if (hall) {
            for (int[] a : air) big.add(Place.key(a[0], a[1], a[2]));
            for (int[] a : todo) big.add(Place.key(a[0], a[1], a[2]));
            return null;
        }
        double takes = .1 * walls + 1.5 * openings + 1, heat = Math.min(1.2, flames.all / takes);
        double from = top + 1 - Math.clamp(heat * 1.5, .1, .92) * (top + 1 - low);
        Room room = new Room(from, top + 1, heat, Math.min(1.2, flames.spread / takes), flames.by, openings);
        for (int[] a : air) {
            if (a[1] + 1 <= from) continue;
            found.put(Place.key(a[0], a[1], a[2]), room);
            for (int[] d : Fire.SIDES) fire.soot(a[0] + d[0], a[1] + d[1], a[2] + d[2], dt * .02 * heat);
        }
        return room;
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
