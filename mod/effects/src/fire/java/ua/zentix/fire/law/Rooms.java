package ua.zentix.fire.law;

import it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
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
     * @param openings places its air goes out by
     */
    record Room(double from, double top, double heat, int openings) {}

    /** Places of air looked at for one room: a hall beyond it counts as open, its smoke never comes down to a head. */
    private static final int MOST = 6000;
    /** A place with nothing over it for this many blocks is under the sky. */
    private static final int OVERHEAD = 12;

    private final Place place;
    /** Heat of the gas by place, only where it is hot. */
    Long2DoubleOpenHashMap gas = new Long2DoubleOpenHashMap();
    /** Height its lower edge hangs at, by the same places: the edge may cross a block, and a head that crouches is under it in the block it stood in. */
    private Long2DoubleOpenHashMap edge = new Long2DoubleOpenHashMap();
    List<Room> all = List.of();

    // ---- the search under way ----
    private Long2DoubleOpenHashMap found = gas, edges = edge;
    private List<Room> now = List.of();
    private LongOpenHashSet seen = new LongOpenHashSet(), big = seen;
    private Long2BooleanOpenHashMap roofed = new Long2BooleanOpenHashMap();

    Rooms(Place place) {
        this.place = place;
    }

    /** Heat of the smoke at a point, not in the whole block. */
    double at(double x, double y, double z) {
        long key = Place.key((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
        return y < edge.get(key) ? 0 : gas.get(key);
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
        found = new Long2DoubleOpenHashMap();
        edges = new Long2DoubleOpenHashMap();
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
        edge = edges;
        all = now;
        roofed = new Long2BooleanOpenHashMap();
    }

    private @Nullable Room room(Fire fire, int x0, int y0, int z0, double dt) {
        ArrayDeque<int[]> todo = new ArrayDeque<>();
        List<int[]> air = new ArrayList<>();
        todo.add(new int[]{x0, y0, z0});
        seen.add(Place.key(x0, y0, z0));
        int walls = 0, openings = 0, low = y0, top = y0;
        double flames = 0;
        boolean hall = false;
        while (!todo.isEmpty() && !hall) {
            int[] a = todo.poll();
            air.add(a);
            Cell pool = fire.at(a[0], a[1], a[2]);
            if (pool != null) flames += pool.flames();
            hall = air.size() >= MOST;
            low = Math.min(low, a[1]);
            top = Math.max(top, a[1]);
            for (int[] d : Fire.SIDES) {
                int x = a[0] + d[0], y = a[1] + d[1], z = a[2] + d[2];
                Stuff s = place.at(x, y, z);
                if (s != null && (s.shuts || s == Stuff.THIN)) {
                    walls++;
                    Cell c = fire.at(x, y, z);
                    if (c != null) flames += c.flames();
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
        double heat = Math.min(1.2, flames / (.1 * walls + 1.5 * openings + 1));
        double from = top + 1 - Math.clamp(heat * 1.5, .1, .92) * (top + 1 - low);
        for (int[] a : air) {
            if (a[1] + 1 <= from) continue;
            found.put(Place.key(a[0], a[1], a[2]), heat);
            edges.put(Place.key(a[0], a[1], a[2]), from);
            for (int[] d : Fire.SIDES) fire.soot(a[0] + d[0], a[1] + d[1], a[2] + d[2], dt * .02 * heat);
        }
        return new Room(from, top + 1, heat, openings);
    }

    private static boolean gas(@Nullable Stuff s) {
        return s == Stuff.AIR || s == Stuff.HOLDS;
    }
}
