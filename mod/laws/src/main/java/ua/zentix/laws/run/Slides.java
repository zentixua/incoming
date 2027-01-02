package ua.zentix.laws.run;

import ua.zentix.laws.core.*;
import ua.zentix.laws.run.Mails.*;

import java.util.*;

/**
 * Loose matter ({@link ua.zentix.laws.seam.Facts#slope}): a block of it that lies steeper than it can goes to the lower place beside it, and what it has left lets the next one go. Only where something has opened or come to lie is anything asked, and
 * what lay too steep as it was found lies on: sand that hangs in the air or stands in a wall is somebody's.
 */
final class Slides {
    /** Across by faces and by edges, the same both ways round. */
    private static final int[][] WAYS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
    /** Columns looked over: in whole blocks a slope of 0.7 shows over three of them, two down. */
    static final int WIDE = 3;
    /** Blocks a tick, 2.2 m/s: across a block while it falls one. */
    static final double PACE = .11;
    /** How far down the foot of a slope is looked for, and how far up its head, blocks: a pit deeper than that is so too. */
    private static final int DEEP = 64;

    private final Step s;
    private final Run by;
    private final Map<Long, Set<Long>> opened = new TreeMap<>(), lie = new TreeMap<>(), back = new TreeMap<>();

    Slides(Step s, Run by) { this.s = s; this.by = by; }

    private double slope(long at) { int c = At.y(at) < by.bottom ? 0 : s.at(at); return c == 0 ? Double.NaN : by.facts.slope(c); }
    private boolean open(int x, int y, int z) { return y >= by.bottom && (y >= by.top || !by.stuff(s.at(x, y, z)).solid()); }
    /** Whether a block can go from that place to the next that way: between two that stand corner to corner it cannot. */
    private boolean passes(int x, int y, int z, int[] w) { return open(x + w[0], y, z + w[1]) && (w[0] == 0 || w[1] == 0 || open(x + w[0], y, z) && open(x, y, z + w[1])); }
    /** How many blocks it may stand over the foot so many columns away: half a block at each end is its own. */
    private static int most(double slope, int k, int[] w) { return Math.max(1, (int) (slope * (k * Math.sqrt(Math.abs(w[0]) + Math.abs(w[1])) + 1) + 1e-9)); }

    /** That block has gone: what lies on it and beside it is looked at in the next tick, if any of it is loose. */
    void opens(long deed, long at) { if (near(at)) opened.computeIfAbsent(deed, d -> new TreeSet<>(Hangs.ORDER)).add(at); }
    /** Something loose lies where it could come after that block. */
    boolean near(long at) {
        int x = At.x(at), y = At.y(at), z = At.z(at);
        boolean near = y + 1 < by.top && slope(At.of(x, y + 1, z)) > 0;
        for (int k = 0; k < WAYS.length && !near; k++) for (int q = 1; q <= WIDE && !near; q++) for (int up = 0; up <= 1 && !near; up++) near = y + up < by.top && slope(At.of(x + q * WAYS[k][0], y + up, z + q * WAYS[k][1])) > 0;
        return near;
    }
    /** That one has come to lie there, or the one on it has gone. */
    void lies(long deed, long at, int code) { lies(deed, at, code, false); }
    /** {@code again}: it has flown, and lies no lower for it. */
    void lies(long deed, long at, int code, boolean again) { if (by.facts.slope(code) > 0) (again ? back : lie).computeIfAbsent(deed, d -> new TreeSet<>(Hangs.ORDER)).add(at); }

    void sends() {
        for (var of : List.of(opened, lie, back)) of.forEach((d, l) -> {
            Map<Long, List<Long>> c = new TreeMap<>();
            for (long at : l) c.computeIfAbsent(At.chunk(at), k -> new ArrayList<>()).add(at);
            c.values().forEach(a -> s.send(1, new Slips(d, a.stream().mapToLong(b -> b).toArray(), of == opened, of == back)));
        });
    }

    /** {@code way}, {@code down}: to the foot it goes to, blocks; null: straight down. */
    private record Goes(long deed, int[] way, int down, boolean cleared, boolean back) {
        Goes(long deed, int[] way, int down) { this(deed, way, down, false, false); }
        Goes as(Slips m) { return new Goes(deed, way, down, cleared, m.back()); }
        long foot(long at) { return way == null ? at : At.of(At.x(at) + way[0], At.y(at) - down, At.z(at) + way[1]); }
        boolean falls() { return !back && way != null && Math.max(Math.abs(way[0]), Math.abs(way[1])) == 1 && down > 0; }
    }
    private static long column(long at) { return At.of(At.x(at), 0, At.z(at)); }

    /** All that slips in this tick, by what is known of the tick before. */
    void slips(List<Slips> l, Set<Long> gone, Set<Long> laid) {
        Map<Long, Goes> go = new TreeMap<>(Hangs.ORDER);
        for (Slips m : l) if (s.falls(m.deed())) for (long at : m.at()) {
            if (!m.opened()) { Goes g = m.cleared() ? still(at, m) : null; if (g == null) g = steep(at, m.deed()); if (g != null) goes(go, at, g.as(m)); continue; }
            int x = At.x(at), y = At.y(at), z = At.z(at);
            if (!open(x, y, z)) continue;
            if (y + 1 < by.top && slope(At.of(x, y + 1, z)) > 0) goes(go, At.of(x, y + 1, z), new Goes(m.deed(), null, 0));
            int foot = y;
            while (y - foot < DEEP && open(x, foot - 1, z)) foot--;
            // what the highest of this column's fresh holes was filled with was the foot before
            int was = y;
            while (Arrays.binarySearch(sorted(m), At.of(x, was + 1, z)) >= 0) was++;
            for (int[] w : WAYS) for (int k = 1; k <= WIDE; k++) {
                int qx = x + k * w[0], qz = z + k * w[1], top = foot;
                while (top - foot < DEEP && top + 1 < by.top && !open(qx, top + 1, qz)) top++;
                double slope = slope(At.of(qx, top, qz));
                if (!(slope > 0) || open(qx, top, qz)) continue;
                int may = most(slope, k, w), over = top - (foot - 1);
                if (over <= may || top - was > may) continue;
                boolean free = true;
                for (int j = 0; j < k && free; j++) free = passes(x + (j + 1) * w[0], top, z + (j + 1) * w[1], new int[]{-w[0], -w[1]});
                if (free) goes(go, At.of(qx, top, qz), new Goes(m.deed(), new int[]{-k * w[0], -k * w[1]}, over - 1));
            }
        }
        go.keySet().removeIf(gone::contains);
        if (go.isEmpty()) return;
        Set<Long> chunks = new TreeSet<>();
        go.forEach((at, g) -> { chunks.add(At.chunk(at)); chunks.add(At.chunk(g.foot(at))); });
        s.own(chunks);
        // what is on its way down to a foot fills it; more than lies under the edge it came from would lie higher than it lay. The others wait till those are down
        Map<Long, Long> busy = new HashMap<>();
        for (long c : chunks) for (Laws.Kept k : s.kept(c)) if (k instanceof Pours p && p.until() >= s.tick) busy.merge(p.at(), p.until(), Math::max);
        Map<Long, Integer> to = new HashMap<>();
        Map<Long, Set<Long>> ask = new TreeMap<>(), lay = new TreeMap<>();
        for (Iterator<Map.Entry<Long, Goes>> i = go.entrySet().iterator(); i.hasNext(); ) {
            var e = i.next();
            Goes g = e.getValue();
            List<Long> thin = thin(e.getKey(), g);
            if (!thin.isEmpty()) {
                // grass or water on its way is cleared first, once: what stands there again by then, or may not be broken, bears it
                if (g.cleared) i.remove(); else ask.computeIfAbsent(g.deed, d -> new TreeSet<>()).addAll(thin);
                continue;
            }
            long lies = g.foot(e.getKey());
            if (g.way != null) {
                long foot = column(lies);
                Long wait = busy.get(foot);
                if (wait == null && laid.contains(lies)) wait = s.tick;
                if (wait == null && to.merge(foot, 1, Integer::sum) > (g.falls() ? g.down : 1)) wait = s.tick;
                if (wait != null) { s.send(wait + 1 - s.tick, new Slips(g.deed, new long[]{e.getKey()}, false, g.back)); i.remove(); continue; }
            }
            Set<Long> places = ask.computeIfAbsent(g.deed, d -> new TreeSet<>());
            places.add(e.getKey());
            if (g.way != null && !g.falls()) lay.computeIfAbsent(g.deed, d -> new TreeSet<>()).add(lies);
        }
        Set<Long> no = s.kept(ask, lay), pours = new HashSet<>();
        go.forEach((at, g) -> {
            long foot = g.foot(at);
            List<Long> thin = thin(at, g);
            if (no.contains(at) || no.contains(foot) || thin.stream().anyMatch(no::contains)) return;
            if (!thin.isEmpty()) {
                boolean[] bits = new boolean[thin.size()];
                Arrays.fill(bits, true);
                s.send(1, new Dug(g.deed, thin.stream().mapToLong(a -> a).toArray(), thin.stream().mapToInt(s::at).toArray(), new float[3 * bits.length], bits, false));
                s.send(2, new Slips(g.deed, new long[]{at}, false, g.back, true, g.way == null ? 0 : g.way[0], g.way == null ? 0 : g.way[1]));
                return;
            }
            int c = s.at(at);
            long mg = by.mg(c), under = At.of(At.x(at), At.y(at) - 1, At.z(at));
            gone.add(at);
            s.note(new Note(at, s.tick, g.deed, Note.Why.SLID, 0, 0, Run.bears(by.stuff(c)), 0, "", 0));
            if (g.way == null) by.loosens(s, g.deed, at, c, mg, 0, 0, 0);
            else if (g.falls()) {
                by.loosens(s, g.deed, at, c, mg, g.way[0] * PACE, 0, g.way[1] * PACE);
                if (pours.add(column(foot))) s.put(new Pours(g.deed, column(foot), s.tick + 6 + (long) Math.ceil(Math.sqrt(2 * (g.down + 1) / Run.G))));
            } else creeps(g, at, foot, c, mg);
            Buildings.over(s, g.deed, at);
            opens(g.deed, at);
            if (At.y(under) >= by.bottom && s.at(under) != 0) lies(g.deed, under, s.at(under));
        });
    }

    /** What is not solid and stands in its way: at its foot or right under it, and where it goes off sideways, for who flies it goes by faces and stops at anything. */
    private List<Long> thin(long at, Goes g) {
        int x = At.x(at), y = At.y(at), z = At.z(at);
        List<Long> l = new ArrayList<>();
        if (g.way == null) l.add(At.of(x, y - 1, z));
        else {
            if (g.falls()) { l.add(At.of(x + g.way[0], y, z + g.way[1])); l.add(At.of(x + g.way[0], y, z)); l.add(At.of(x, y, z + g.way[1])); }
            l.add(g.foot(at));
        }
        return l.stream().distinct().filter(a -> a != at && s.at(a) != 0).sorted(Hangs.ORDER).toList();
    }

    private final Map<Slips, long[]> sorted = new IdentityHashMap<>();
    private long[] sorted(Slips m) { return sorted.computeIfAbsent(m, k -> { long[] a = k.at().clone(); Arrays.sort(a); return a; }); }

    /** Where no step is higher than a block there is nothing to fall from: the whole layer moves on by a little, and what it comes to is that its head is missing and lies at its foot. So each that goes comes to lie lower, and it ends. */
    private void creeps(Goes g, long at, long foot, int c, long mg) {
        Write.Piece p = s.take(g.deed, at, mg);
        s.lay(g.deed, foot, p, c, mg);
        lies(g.deed, foot, c);
    }

    private static void goes(Map<Long, Goes> go, long at, Goes g) { go.merge(at, g, (a, b) -> FIRST.compare(a, b) <= 0 ? a : b); }
    /** Of two ways for one block: straight down, the earlier deed, the deeper foot, and then by the way alone, never by who was looked at first. */
    private static final Comparator<Goes> FIRST = Comparator.<Goes>comparingInt(g -> g.way == null ? 0 : 1).thenComparingLong(Goes::deed).thenComparing(g -> !g.back).thenComparing(g -> !g.cleared).thenComparingInt(g -> -g.down).thenComparingInt(g -> g.way == null ? 0 : g.way[0]).thenComparingInt(g -> g.way == null ? 0 : g.way[1]);

    /** The way that was cleared for it, if it can go there yet; null: it cannot. */
    private Goes still(long at, Slips m) {
        int x = At.x(at), y = At.y(at), z = At.z(at), k = Math.max(Math.abs(m.wx()), Math.abs(m.wz()));
        double slope = slope(at);
        if (!(slope > 0) || y + 1 < by.top && !open(x, y + 1, z)) return null;
        if (k == 0) return open(x, y - 1, z) ? new Goes(m.deed(), null, 0, true, false) : null;
        int[] w = {m.wx() / k, m.wz() / k};
        for (int j = 0; j < k; j++) if (!passes(x + j * w[0], y, z + j * w[1], w)) return null;
        int over = over(x, y, z, w, k);
        return over > most(slope, k, w) ? new Goes(m.deed(), new int[]{m.wx(), m.wz()}, over - 1, true, false) : null;
    }
    /** How high it stands over the foot so many columns away. */
    private int over(int x, int y, int z, int[] w, int k) {
        int foot = y;
        while (y - foot < DEEP && open(x + k * w[0], foot - 1, z + k * w[1])) foot--;
        return y - (foot - 1);
    }

    /** Where a block that lies open goes: to the deepest foot, of those alike the first by the tick and the height, never by where in the world it is, so that no side is the usual one; null: it stays. */
    private Goes steep(long at, long deed) {
        double slope = slope(at);
        int x = At.x(at), y = At.y(at), z = At.z(at);
        if (!(slope > 0) || y + 1 < by.top && !open(x, y + 1, z)) return null;
        if (open(x, y - 1, z)) return new Goes(deed, null, 0);
        Goes best = null;
        double most = 0;
        for (int i = 0; i < WAYS.length; i++) {
            int[] w = WAYS[(int) Math.floorMod(y * 3L + s.tick + i, (long) WAYS.length)];
            for (int k = 1; k <= WIDE && passes(x + (k - 1) * w[0], y, z + (k - 1) * w[1], w); k++) {
                int over = over(x, y, z, w, k), may = most(slope, k, w);
                if (over > may && over - may > most) { most = over - may; best = new Goes(deed, new int[]{k * w[0], k * w[1]}, over - 1); }
            }
        }
        return best;
    }
}
