package ua.zentix.destruction.law;
import org.junit.jupiter.api.Test;
import java.util.*;
/** How fast the law sends off a small house with a charge in it: least, middle, most. Run as BeforeAWindowTest, grep PACE. */
class PaceTest {
    static long key(int x, int y, int z) { return (long) (x + 1000) << 40 | (long) (y + 1000) << 20 | z + 1000; }
    @Test void pace() {
        for (Stuff w : new Stuff[]{Stuffs.BRICK, Stuffs.BOARDS}) for (double kg : new double[]{4, 19}) {
            Map<Long, Stuff> is = new HashMap<>(); List<int[]> l = new ArrayList<>();
            for (int x = 0; x <= 10; x++) for (int y = 0; y < 4; y++) for (int z = 0; z <= 8; z++) {
                boolean side = x == 0 || x == 10 || z == 0 || z == 8;
                if (y < 3 && !side || x == 5 && z == 8 && y < 2) continue;
                is.put(key(x, y, z), y == 3 ? Stuffs.BOARDS : y == 1 && z % 8 == 0 && x % 3 == 2 && x < 9 ? Stuffs.GLASS : w); l.add(new int[]{x, y, z});
            }
            Cells c = (x, y, z) -> y < 0 ? Stuff.UNKNOWN : is.getOrDefault(key(x, y, z), Stuff.AIR);
            Blown b = Blown.begin(c, l, 5, 0, 4, kg);
            b.on(Double.MAX_VALUE);
            Map<String, List<Double>> by = new TreeMap<>();
            Map<Long, Integer> at = new HashMap<>();
            for (int i = 0; i < b.s.n; i++) at.put(key(b.s.x[i], b.s.y[i], b.s.z[i]), i);
            double[] first = {9, 0};
            int fell = 0;
            for (Blown.Gone g : b.answer()) { if (g.fell()) { fell++; continue; } int i = at.get(key(g.x(), g.y(), g.z())); by.computeIfAbsent(c.at(g.x(), g.y(), g.z()).name(), k -> new ArrayList<>()).add(b.pace[i]); first[0] = Math.min(first[0], g.when()); first[1] = Math.max(first[1], g.when()); }
            StringBuilder s = new StringBuilder();
            by.forEach((n, v) -> { Collections.sort(v); s.append(String.format(Locale.ROOT, " %s %d: %.1f %.1f %.1f m/s;", n, v.size(), v.get(0), v.get(v.size() / 2), v.get(v.size() - 1))); });
            System.out.printf(Locale.ROOT, "PACE %s %.0f kg, %d fell:%s %.3f..%.3f s%n", w.name(), kg, fell, s, first[0], first[1]);
        }
    }
}
