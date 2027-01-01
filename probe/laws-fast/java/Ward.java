package ua.zentix.destruction.law;

import swift.Sweep;

import java.util.*;
import java.util.stream.*;

/** A town on flat ground: houses of some kinds, turned and not, on a grid; a place without houses in the middle. What everything here is measured on. */
final class Ward implements Sweep.Land {
    record House(int id, int kind, Town town, int x, int z, int wide, int deep, int high, List<int[]> at) {}

    static final int HIGH = 64;
    final int half, side;
    final byte[] what;
    final int[] tops;
    final Stuff[] names = new Stuff[64];
    int known = 1;
    final List<House> houses = new ArrayList<>();
    final int world;

    /** {@code half}: metres from the middle to the rim. */
    Ward(int half, int pitch, int clear, long seed, int world) {
        this.half = half;
        this.world = world;
        side = 2 * half;
        what = new byte[side * side * HIGH];
        tops = new int[side * side];
        Arrays.fill(tops, -1);
        names[0] = Stuff.AIR;
        Town[] kinds = kinds();
        int[][] size = new int[kinds.length][2];
        List<List<int[]>> ats = new ArrayList<>();
        for (int k = 0; k < kinds.length; k++) { List<int[]> at = Trial.blocks(kinds[k]); ats.add(at); size[k][0] = at.stream().mapToInt(b -> b[0]).max().orElse(0) + 1; size[k][1] = at.stream().mapToInt(b -> b[2]).max().orElse(0) + 1; }
        Random r = new Random(seed);
        for (int x = -half + 2; x + 18 < half; x += pitch) for (int z = -half + 2; z + 18 < half; z += pitch) {
            int k = r.nextInt(kinds.length);
            if (Math.max(Math.abs(x + size[k][0] / 2), Math.abs(z + size[k][1] / 2)) < clear + 9) continue;
            houses.add(new House(houses.size(), k, kinds[k], x, z, size[k][0], size[k][1], ats.get(k).stream().mapToInt(b -> b[1]).max().orElse(0) + 1, ats.get(k)));
            for (int[] b : ats.get(k)) set(x + b[0], b[1], z + b[2], kinds[k].at(b[0], b[1], b[2]));
        }
    }

    /** Somebody takes a block out of a house: from now on it is a house of its own kind. */
    House mined(int id, int k) {
        House h = houses.get(id);
        int[] b = h.at.get(k);
        Town t = new Town();
        List<int[]> at = new ArrayList<>();
        for (int[] c : h.at) if (c != b) { t.set(c[0], c[1], c[2], h.town.at(c[0], c[1], c[2])); at.add(c); }
        set(h.x + b[0], b[1], h.z + b[2], Stuff.AIR);
        int c = (h.x + b[0] + half) * side + h.z + b[2] + half;
        tops[c] = -1;
        for (int y = 0; y < HIGH; y++) if (what[c * HIGH + y] != 0) tops[c] = y;
        House n = new House(id, 1000 + id, t, h.x, h.z, h.wide, h.deep, h.high, at);
        houses.set(id, n);
        return n;
    }

    private static Town[] kinds;
    /** Six houses of two storeys, in three stuffs and two ways round, and five storeys of concrete. */
    static synchronized Town[] kinds() {
        if (kinds != null) return kinds;
        List<Town> l = new ArrayList<>();
        for (Object[] o : Home.OF) for (int way = 0; way < 2; way++) {
            Town t = (Town) o[1], u = new Town();
            for (int[] b : Trial.blocks(t)) if (way == 0) u.set(b[0], b[1], b[2], t.at(b[0], b[1], b[2])); else u.set(b[2], b[1], 16 - b[0], t.at(b[0], b[1], b[2]));
            l.add(u);
        }
        l.add(Trial.storeys(2));
        return kinds = l.toArray(new Town[0]);
    }

    void set(int x, int y, int z, Stuff s) {
        int c = 0;
        while (c < known && names[c] != s) c++;
        if (c == known) names[known++] = s;
        what[((x + half) * side + z + half) * HIGH + y] = (byte) c;
        int k = (x + half) * side + z + half;
        if (s != Stuff.AIR) tops[k] = Math.max(tops[k], y);
    }

    public Stuff at(int x, int y, int z) {
        if (y < 0) return Stuffs.SOIL;
        if (y >= HIGH || x < -half || z < -half || x >= half || z >= half) return Stuff.AIR;
        return names[what[((x + half) * side + z + half) * HIGH + y]];
    }

    public int top(int x, int z) { return x < -half || z < -half || x >= half || z >= half ? -1 : tops[(x + half) * side + z + half]; }
    public int low() { return -4; }
    public int high() { return world; }

    /** Fields of the front, then every house's box: what it costs. kg (a heap on the ground), half the town, threads. */
    public static void main(String[] a) {
        double kg = Double.parseDouble(a[0]);
        int half = Integer.parseInt(a[1]);
        Ward w = new Ward(half, 24, 14, 1, 319);
        int reach = Math.min((int) (half * 1.42), Sweep.reach(1.8 * kg, true));
        System.out.printf(Locale.ROOT, "%d houses; %.0f kg on the ground, panes go to %d m, walls to %d%n", w.houses.size(), kg, Sweep.reach(1.8 * kg, true), Sweep.reach(1.8 * kg, false));
        for (int again = 0; again < 3; again++) {
            Sweep f = new Sweep(w, 0, 1, 0, 1.8 * kg, reach);
            long z = System.nanoTime();
            int[] gone = new int[1];
            f.field((x, y, q, s) -> gone[0]++);
            double field = (System.nanoTime() - z) / 1e6;
            z = System.nanoTime();
            double most = 0;
            long cells = 0;
            for (House h : w.houses) { long y = System.nanoTime(); var b = f.box(h.x, h.z, h.x + h.wide - 1, h.z + h.deep - 1, (x, v, q, s) -> {}); most = Math.max(most, (System.nanoTime() - y) / 1e6); }
            System.out.printf(Locale.ROOT, "fields %.0f ms (%d blocks go by its own rule within 64 m), a house's box %.1f ms in the mean, %.1f at most%n", field, gone[0], (System.nanoTime() - z) / 1e6 / w.houses.size(), most);
        }
    }
}
