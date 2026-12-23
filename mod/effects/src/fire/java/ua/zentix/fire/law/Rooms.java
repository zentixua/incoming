package ua.zentix.fire.law;

import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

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

    /** Places of air looked at for one room: a hall beyond it counts as open. */
    private static final int MOST = 6000;
    /** A place with nothing over it for this many blocks is under the sky. */
    private static final int OVERHEAD = 12;

    private final Place place;
    /** Heat of the gas by place, only where it is hot. */
    final Long2DoubleOpenHashMap gas = new Long2DoubleOpenHashMap();
    List<Room> all = List.of();

    Rooms(Place place) {
        this.place = place;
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
        if (!covered(x, y, z)) return false;
        for (int s = 2; s < 6; s++) {
            int a = x + Fire.SIDES[s][0], b = z + Fire.SIDES[s][2];
            Stuff there = place.at(a, y, b);
            if (there == null || !there.shuts && !covered(a, y, b)) return false;
        }
        return true;
    }

    /** Finds the rooms anew; {@code dt}: seconds since the last time, for the soot they leave. */
    void find(Fire fire, List<Cell> burning, double dt) {
        LongOpenHashSet seen = new LongOpenHashSet();
        List<Room> now = new ArrayList<>();
        gas.clear();
        for (Cell b : burning) {
            for (int[] s : Fire.SIDES) {
                int x = b.x + s[0], y = b.y + s[1], z = b.z + s[2];
                if (seen.contains(Place.key(x, y, z)) || place.at(x, y, z) != Stuff.AIR || !inside(x, y, z)) continue;
                now.add(room(fire, seen, x, y, z, dt));
            }
        }
        all = now;
    }

    private Room room(Fire fire, LongOpenHashSet seen, int x0, int y0, int z0, double dt) {
        ArrayDeque<int[]> todo = new ArrayDeque<>();
        List<int[]> air = new ArrayList<>();
        todo.add(new int[]{x0, y0, z0});
        seen.add(Place.key(x0, y0, z0));
        int walls = 0, openings = 0, low = y0, top = y0;
        double flames = 0;
        while (!todo.isEmpty() && air.size() < MOST) {
            int[] a = todo.poll();
            air.add(a);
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
                } else if (seen.add(Place.key(x, y, z))) {
                    todo.add(new int[]{x, y, z});
                }
            }
        }
        double heat = Math.min(1.2, flames / (.1 * walls + 1.5 * openings + 1));
        double from = top + 1 - Math.clamp(heat * 1.5, .1, .92) * (top + 1 - low);
        for (int[] a : air) {
            if (a[1] + 1 <= from) continue;
            gas.put(Place.key(a[0], a[1], a[2]), heat);
            for (int[] d : Fire.SIDES) fire.soot(a[0] + d[0], a[1] + d[1], a[2] + d[2], dt * .02 * heat);
        }
        return new Room(from, top + 1, heat, openings);
    }
}
