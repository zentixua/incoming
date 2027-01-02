package ua.zentix.laws.core;

import ua.zentix.destruction.law.Doors;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.laws.plain.PlainFacts;
import ua.zentix.laws.seam.*;

import java.util.*;

import static ua.zentix.laws.plain.PlainFacts.*;

/**
 * More never does less: some charges at a building, and the same with one more; by the law alone, no claim and no engine. Two small cases first, then pairs drawn by chance. Args: pairs from, to. A pair is told where one charge more takes
 * less by over 2 % of the building. Not met by the law at 1b2efe431: charges of one moment push against each other, and a few thousandths of a second apart they do not.
 */
final class More {
    record Charge(int x, int y, int z, double kg, double at) { Charge(int x, int y, int z, double kg) { this(x, y, z, kg, 0); } }
    private static final PlainFacts FACTS = new PlainFacts();
    private static final Solvers LAW = Doors.with(FACTS);

    /** How many blocks go. */
    static int goes(Map<Long, Integer> town, List<Charge> charges) {
        ua.zentix.destruction.law.Cells is = (x, y, z) -> y < 0 ? FACTS.stuff(SOIL) : FACTS.stuff(town.getOrDefault(At.of(x, y, z), AIR));
        long[] at = town.keySet().stream().sorted(Hangs.ORDER).mapToLong(a -> a).toArray();
        int top = Arrays.stream(at).mapToInt(At::y).max().orElse(0) + 3;
        List<Struck.Came> came = new ArrayList<>();
        for (Charge q : charges) {
            Front.Curve curve = FACTS.substance("tnt").curve(q.kg);
            Front.Field f = LAW.front().run(new Front.Land() {
                @Override public Stuff at(int x, int y, int z) { return is.at(x + q.x, y + q.y, z + q.z); }
                @Override public int top(int x, int z) { int y = top; while (y >= -1 && is.at(x + q.x, y, z + q.z) == Stuff.AIR) y--; return y - q.y; }
                @Override public int low() { return -q.y - 8; }
                @Override public int high() { return top - q.y; }
            }, 0, 0, 0, curve);
            came.add(new Struck.Burst(q.at, q.x, q.y, q.z, q.kg * TNT, q.kg * 10.4e6, q.kg, curve, new Front.Field() {
                @Override public void breaks(Front.Each each) { throw new UnsupportedOperationException(); }
                @Override public Front.Brings brings(int x, int y, int z, int face) { return f.brings(x - q.x, y - q.y, z - q.z, face); }
            }));
        }
        Struck.Work w = LAW.struck().begin(new Building(is, Arrays.stream(at).mapToInt(At::x).toArray(), Arrays.stream(at).mapToInt(At::y).toArray(), Arrays.stream(at).mapToInt(At::z).toArray()), new boolean[at.length], came);
        w.on(1e9);
        return w.gone().size();
    }

    private static void box(Map<Long, Integer> t, int x0, int y0, int z0, int x1, int y1, int z1, int c) { for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) if (c == AIR) t.remove(At.of(x, y, z)); else t.put(At.of(x, y, z), c); }

    /** A free stair of stone, three wide: each step stands on the corner of the one before. */
    static Map<Long, Integer> stair() { Map<Long, Integer> t = new HashMap<>(); for (int y = 0; y < 17; y++) box(t, Math.max(0, y - 1), y, 0, Math.min(15, y), y, 2, STONE); return t; }

    /** So many storeys, a door, panes. */
    static Map<Long, Integer> house(int w, int d, int storeys, int wall, int floor) {
        Map<Long, Integer> t = new HashMap<>();
        for (int s = 0; s < storeys; s++) {
            int y = 4 * s;
            box(t, 0, y, 0, w - 1, y + 2, d - 1, wall); box(t, 1, y, 1, w - 2, y + 2, d - 2, AIR); box(t, 0, y + 3, 0, w - 1, y + 3, d - 1, floor);
            for (int x = 2; x < w - 2; x += 3) { box(t, x, y + 1, 0, x, y + 1, 0, GLASS); box(t, x, y + 1, d - 1, x, y + 1, d - 1, GLASS); }
        }
        box(t, w / 2, 0, 0, w / 2, 1, 0, AIR);
        return t;
    }

    private static void tells(String name, Map<Long, Integer> t, Charge one, Charge more) {
        int alone = goes(t, List.of(one)), both = goes(t, List.of(one, more)), apart = goes(t, List.of(one, new Charge(more.x, more.y, more.z, more.kg, .005)));
        System.out.printf(Locale.ROOT, "%s of %d: %.0f kg takes %d; %.0f kg takes %d; both at once %d; the second 5 ms later %d%n", name, t.size(), one.kg, alone, more.kg, goes(t, List.of(more)), both, apart);
    }

    public static void main(String[] a) {
        tells("free stair", stair(), new Charge(-3, 0, -1, 8), new Charge(11, 0, 2, 19));
        tells("cabin", house(8, 7, 1, BOARDS, BOARDS), new Charge(6, 0, 2, 1), new Charge(4, 0, 9, 19));
        int from = Integer.parseInt(a[0]), to = Integer.parseInt(a[1]), less = 0;
        double worst = 0, kgs[] = {1, 4, 8, 19};
        for (int k = from; k < to; k++) {
            Random r = new Random(k * 7919L + 13);
            int kind = r.nextInt(5), w = 7 + r.nextInt(5), d = 7 + r.nextInt(4), walls = new int[]{BOARDS, BRICK, STONE}[r.nextInt(3)];
            Map<Long, Integer> t = kind == 0 ? stair() : house(w, d, 1 + kind / 3, walls, r.nextBoolean() ? BOARDS : walls);
            int wide = kind == 0 ? 16 : w, deep = kind == 0 ? 3 : d, n = 1 + r.nextInt(2);
            boolean once = r.nextInt(4) > 0;
            List<Charge> l = new ArrayList<>();
            while (l.size() <= n) {
                int x = r.nextInt(wide + 8) - 4, y = r.nextInt(3) == 0 ? 1 : 0, z = r.nextInt(deep + 8) - 4;
                if (!t.containsKey(At.of(x, y, z))) l.add(new Charge(x, y, z, kgs[r.nextInt(4)], once ? 0 : .05 * r.nextInt(12)));
            }
            int some = goes(t, l.subList(0, n)), all = goes(t, l);
            double by = 100. * (some - all) / t.size();
            worst = Math.max(worst, by);
            if (by <= 2) continue;
            less++;
            System.out.printf(Locale.ROOT, "   %d, %s: %d of %d go by %d, %d with one more: %s%n", k, kind == 0 ? "stair" : w + " x " + d + ", " + (1 + kind / 3) + " storeys of " + FACTS.name(walls), some, t.size(), n, all, l);
        }
        System.out.printf(Locale.ROOT, "one charge more takes less: bad %d of %d, the worst by %.0f %%%n", less, to - from, worst);
    }
}
