package ua.zentix.destruction.law;

import swift.Sweep;

import java.util.*;

/** A made-up city on flat ground: flats of nine storeys in the middle, brick of five round them, then two storeys and cabins. Drawn from a seed. */
final class City implements Sweep.Land {
    record Kind(String name, Town town, int[][] at, int wide, int deep, int high) {}
    record House(int id, Kind kind, int x, int z) {
        int wide() { return kind.wide; }
        int deep() { return kind.deep; }
        int high() { return kind.high; }
        int[][] at() { return kind.at; }
        /** Metres from a place to its nearest wall. */
        double near(double px, double pz) { return Math.hypot(Math.max(0, Math.max(x - px, px - x - wide() + 1)), Math.max(0, Math.max(z - pz, pz - z - deep() + 1))); }
    }
    /** The land as one house sees it: its own corner at nought. */
    Cells from(House h) { return (x, y, z) -> at(x + h.x, y, z + h.z); }

    /** A front that remembers what its finest cells took, by column of 16. */
    static final class Front {
        final Sweep sweep;
        private final Map<Long, int[]> by = new HashMap<>();
        Front(City c, int x, int y, int z, Sweep.Wave w, int reach) { sweep = new Sweep(c, x, y, z, w, reach); }
        void note(int x, int y, int z, float d) { by.merge(Town.key(x >> 4, 0, z >> 4), new int[]{x, y, z}, (a, b) -> { int[] r = Arrays.copyOf(a, a.length + 3); System.arraycopy(b, 0, r, a.length, 3); return r; }); }
        int[] early(House h) {
            if (by.isEmpty()) return null;
            int[] r = new int[64];
            int n = 0;
            for (int cx = h.x >> 4; cx <= h.x + h.wide() - 1 >> 4; cx++) for (int cz = h.z >> 4; cz <= h.z + h.deep() - 1 >> 4; cz++) {
                int[] l = by.get(Town.key(cx, 0, cz));
                if (l != null) for (int k = 0; k < l.length; k += 3) if (l[k + 1] >= 0 && l[k] >= h.x && l[k] < h.x + h.wide() && l[k + 2] >= h.z && l[k + 2] < h.z + h.deep()) { if (n == r.length) r = Arrays.copyOf(r, 2 * n); r[n++] = l[k] - h.x << 16 | l[k + 1] << 8 | l[k + 2] - h.z; }
            }
            return n == 0 ? null : Arrays.copyOf(r, n);
        }
    }

    static final int HIGH = 48, WORLD = 319;
    final int half, side;
    final byte[] what;
    final short[] tops;
    final Stuff[] names = new Stuff[64];
    int known = 1;
    final List<House> houses = new ArrayList<>();

    City(int half) {
        this.half = half;
        side = 2 * half;
        what = new byte[side * side * HIGH];
        tops = new short[side * side];
        Arrays.fill(tops, (short) -1);
        names[0] = Stuff.AIR;
    }

    /** @param pitch metres from house to house where two storeys stand */
    static City drawn(int half, int pitch, long seed) {
        City c = new City(half);
        Kind[] k = kinds();
        Random r = new Random(seed);
        // blocks of 96 m, streets of 10 between them
        for (int bx = -half + 4; bx + 96 <= half; bx += 96) for (int bz = -half + 4; bz + 96 <= half; bz += 96) {
            double out = Math.hypot(bx + 48, bz + 48) / half;
            if (out < .3) for (int i = 0; i < 3; i++) for (int j = 0; j < 2; j++) c.put(k[r.nextInt(4) == 0 ? 1 : 0], bx + 4 + 29 * i, bz + 4 + 42 * j);
            else if (out < .5) for (int i = 0; i < 4; i++) for (int j = 0; j < 2; j++) c.put(k[2], bx + 2 + 22 * i, bz + 4 + 42 * j);
            else for (int i = 0; i < 86 / pitch; i++) for (int j = 0; j < 86 / pitch; j++) c.put(k[3 + r.nextInt(k.length - 3)], bx + i * pitch + r.nextInt(2), bz + j * pitch + r.nextInt(2));
        }
        return c;
    }

    House put(Kind k, int x, int z) {
        House h = new House(houses.size(), k, x, z);
        houses.add(h);
        for (int i = 0; i < k.at[0].length; i++) set(x + k.at[0][i], k.at[1][i], z + k.at[2][i], k.town.at(k.at[0][i], k.at[1][i], k.at[2][i]));
        return h;
    }
    void set(int x, int y, int z, Stuff s) {
        int c = 0, k = (x + half) * side + z + half;
        while (c < known && names[c] != s) c++;
        if (c == known) names[known++] = s;
        what[k * HIGH + y] = (byte) c;
        if (s != Stuff.AIR) tops[k] = (short) Math.max(tops[k], y);
        else { tops[k] = -1; for (int q = 0; q < HIGH; q++) if (what[k * HIGH + q] != 0) tops[k] = (short) q; }
    }
    public Stuff at(int x, int y, int z) { return y < 0 ? Stuffs.SOIL : y >= HIGH || x < -half || z < -half || x >= half || z >= half ? Stuff.AIR : names[what[((x + half) * side + z + half) * HIGH + y]]; }
    public int top(int x, int z) { return x < -half || z < -half || x >= half || z >= half ? -1 : tops[(x + half) * side + z + half]; }
    public int low() { return -4; }
    public int high() { return WORLD; }

    static Kind kind(String name, Town t) {
        List<int[]> l = Trial.blocks(t);
        l.sort(Comparator.<int[]>comparingInt(p -> p[1]).thenComparingInt(p -> p[0]).thenComparingInt(p -> p[2]));
        int[][] at = Run.columns(l);
        return new Kind(name, t, at, max(at[0]), max(at[2]), max(at[1]));
    }
    private static int max(int[] a) { int m = 0; for (int v : a) m = Math.max(m, v + 1); return m; }

    /** So many storeys of three and a floor; bearing walls across every {@code bay}, a wall along the middle, windows in the long sides. */
    static Town flats(int storeys, int long_, int deep, int bay, Stuff wall, Stuff floor) {
        Town t = new Town();
        for (int s = 0; s < storeys; s++) {
            int y = 4 * s;
            t.box(0, y, 0, deep - 1, y + 2, long_ - 1, wall).box(1, y, 1, deep - 2, y + 2, long_ - 2, Stuff.AIR);
            for (int z = bay; z < long_ - 1; z += bay) t.box(1, y, z, deep - 2, y + 2, z, wall);
            t.box(deep / 2, y, 1, deep / 2, y + 2, long_ - 2, wall);
            for (int z = bay / 2; z < long_ - 1; z += bay) {
                for (int x : new int[]{0, deep - 1}) t.box(x, y + 1, z, x, y + 1, z + 1, Stuffs.GLASS);
                t.box(deep / 2, y, z, deep / 2, y + 1, z, Stuff.AIR);
            }
            t.box(0, y + 3, 0, deep - 1, y + 3, long_ - 1, floor);
        }
        t.box(0, 0, bay / 2, 0, 1, bay / 2, Stuff.AIR);
        return t;
    }
    /** Posts and floors of concrete, a skin of brick with windows between them. */
    static Town frame(int storeys, int long_, int deep) {
        Town t = new Town();
        for (int s = 0; s < storeys; s++) {
            int y = 4 * s;
            t.box(0, y, 0, deep - 1, y + 2, long_ - 1, Stuffs.BRICK).box(1, y, 1, deep - 2, y + 2, long_ - 2, Stuff.AIR);
            for (int z = 2; z < long_ - 2; z += 5) for (int x : new int[]{0, deep - 1}) t.box(x, y + 1, z, x, y + 1, z + 1, Stuffs.GLASS);
            for (int z = 0; z < long_; z += 5) for (int x : new int[]{0, (deep - 1) / 2, deep - 1}) t.box(x, y, z, x, y + 2, z, Stuffs.CONCRETE);
            t.box(0, y + 3, 0, deep - 1, y + 3, long_ - 1, Stuffs.CONCRETE);
        }
        return t;
    }
    /** One room or two, one storey. */
    static Town cabin(Stuff wall, Stuff roof) {
        Town t = new Town().box(0, 0, 0, 10, 2, 7, wall).box(1, 0, 1, 9, 2, 6, Stuff.AIR).box(5, 0, 1, 5, 2, 6, wall).box(5, 0, 3, 5, 1, 3, Stuff.AIR).box(0, 3, 0, 10, 3, 7, roof);
        for (int x : new int[]{2, 8}) for (int z : new int[]{0, 7}) t.set(x, 1, z, Stuffs.GLASS);
        return t.box(0, 0, 3, 0, 1, 3, Stuff.AIR);
    }
    private static Kind[] kinds;
    static synchronized Kind[] kinds() {
        if (kinds != null) return kinds;
        List<Kind> l = new ArrayList<>();
        l.add(kind("nine storeys of panels", flats(9, 36, 13, 6, Stuffs.CONCRETE, Stuffs.CONCRETE)));
        l.add(kind("nine storeys on posts", frame(9, 36, 13)));
        l.add(kind("five storeys of brick", flats(5, 36, 13, 9, Stuffs.BRICK, Stuffs.CONCRETE)));
        for (Object[] o : Home.OF) for (int way = 0; way < 2; way++) {
            Town t = (Town) o[1], u = new Town();
            for (int[] b : Trial.blocks(t)) if (way == 0) u.set(b[0], b[1], b[2], t.at(b[0], b[1], b[2])); else u.set(b[2], b[1], 16 - b[0], t.at(b[0], b[1], b[2]));
            l.add(kind(o[0] + (way == 0 ? "" : " turned"), u));
        }
        l.add(kind("cabin of boards", cabin(Stuffs.BOARDS, Stuffs.BOARDS)));
        return kinds = l.toArray(new Kind[0]);
    }
}
