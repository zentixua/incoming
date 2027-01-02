package ua.zentix.base.api;

import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.phys.Vec3;

/**
 * Holes out of what a law of air says of single faces of blocks: faces that lie side by side and look the same way are one opening, as wide as they are together. It stays the same opening while it grows, shrinks or joins another.
 * Pure; one for an event.
 */
public final class Openings {
    private static final int[][] WAYS = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    /** What an edge lets by of a hole: its stream is that much narrower, and quicker. */
    private static final double EDGE = .7;
    private static final double CP = 1005, T0 = 288.15;

    /**
     * What went through one face in a tick.
     *
     * @param face   0 +x, 1 -x, 2 +y, 3 -y, 4 +z, 5 -z: out by it
     * @param kg     of gas; below 0: in
     * @param joules its heat over the open air's
     * @param soot   kg; {@code dust} kg
     */
    public record Face(int x, int y, int z, int face, double kg, double joules, double soot, double dust) {}

    /** An opening and its number, for {@link Vents#now}. */
    public record One(int key, Vent vent) {}

    private record Place(int x, int y, int z, int face) {
        Place by(int axis, int step) {
            return new Place(axis == 0 ? x + step : x, axis == 1 ? y + step : y, axis == 2 ? z + step : z, face);
        }
    }

    private Map<Place, Integer> was = new HashMap<>();
    private int last;

    /** All that goes through this tick, {@code seconds} long; what is not named any more is shut. */
    public List<One> tick(List<Face> faces, double seconds) {
        Map<Place, double[]> by = new HashMap<>();
        for (Face f : faces) {
            double[] s = by.computeIfAbsent(new Place(f.x, f.y, f.z, f.face), k -> new double[4]);
            s[0] += f.kg;
            s[1] += f.joules;
            s[2] += f.soot;
            s[3] += f.dust;
        }
        List<List<Place>> holes = holes(by);
        // the widest first: where two have become one it is the wider one that goes on
        holes.sort((a, b) -> b.size() - a.size());
        List<One> out = new ArrayList<>();
        Map<Place, Integer> now = new HashMap<>();
        Set<Integer> taken = new HashSet<>();
        for (List<Place> hole : holes) {
            Int2IntOpenHashMap votes = new Int2IntOpenHashMap();
            for (Place p : hole) {
                Integer k = was.get(p);
                if (k != null && !taken.contains(k)) votes.addTo((int) k, 1);
            }
            int key = -1, most = 0;
            for (Int2IntMap.Entry v : votes.int2IntEntrySet()) if (v.getIntValue() > most || v.getIntValue() == most && v.getIntKey() < key) {
                most = v.getIntValue();
                key = v.getIntKey();
            }
            if (key < 0) key = ++last;
            taken.add(key);
            for (Place p : hole) now.put(p, key);
            out.add(new One(key, vent(hole, by, seconds)));
        }
        was = now;
        return out;
    }

    private static List<List<Place>> holes(Map<Place, double[]> by) {
        List<List<Place>> out = new ArrayList<>();
        Set<Place> seen = new HashSet<>();
        for (Place from : by.keySet().stream().sorted(java.util.Comparator.comparingInt(Place::face).thenComparingInt(Place::y).thenComparingInt(Place::x).thenComparingInt(Place::z)).toList()) {
            if (!seen.add(from)) continue;
            boolean in = by.get(from)[0] < 0;
            List<Place> hole = new ArrayList<>();
            ArrayDeque<Place> next = new ArrayDeque<>(List.of(from));
            while (!next.isEmpty()) {
                Place p = next.poll();
                hole.add(p);
                for (int a = 0; a < 3; a++) if (a != p.face / 2) for (int s = -1; s <= 1; s += 2) {
                    Place q = p.by(a, s);
                    double[] there = by.get(q);
                    // what goes in below and out above is two
                    if (there != null && there[0] < 0 == in && seen.add(q)) next.add(q);
                }
            }
            out.add(hole);
        }
        return out;
    }

    private static Vent vent(List<Place> hole, Map<Place, double[]> by, double seconds) {
        double kg = 0, joules = 0, soot = 0, dust = 0, x = 0, y = 0, z = 0, all = 0;
        IntArrayList runs = new IntArrayList();
        Set<Place> has = new HashSet<>(hole);
        int face = hole.getFirst().face, axis = face / 2;
        int[] way = WAYS[face];
        for (Place p : hole) {
            double[] s = by.get(p);
            double w = Math.abs(s[0]) + 1e-9;
            kg += s[0];
            joules += s[1];
            soot += s[2];
            dust += s[3];
            x += w * (p.x + .5 + .5 * way[0]);
            y += w * (p.y + .5 + .5 * way[1]);
            z += w * (p.z + .5 + .5 * way[2]);
            all += w;
            int least = Integer.MAX_VALUE;
            for (int a = 0; a < 3; a++) if (a != axis) {
                int n = 1;
                for (int s1 = -1; s1 <= 1; s1 += 2) for (Place q = p.by(a, s1); has.contains(q); q = q.by(a, s1)) n++;
                least = Math.min(least, n);
            }
            runs.add(least);
        }
        // as wide as it is in most of its places: a long slit stays one, however many holes it ends in
        runs.sort(null);
        double wide = runs.getInt(runs.size() / 2), area = hole.size(), much = Math.abs(kg), kelvin = kg > 0 ? Math.max(200, T0 + joules / (much * CP)) : T0;
        double dense = 101_325 / (287 * kelvin), speed = much / seconds / (dense * area * EDGE);
        return new Vent(new Vec3(x / all, y / all, z / all), new Vec3(way[0], way[1], way[2]), area, wide, kg / seconds, speed, kelvin, kg > 0 ? soot / much : 0, kg > 0 ? dust / much : 0);
    }
}
