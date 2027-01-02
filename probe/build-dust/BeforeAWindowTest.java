package ua.zentix.destruction.law;

import org.junit.jupiter.api.Test;
import java.util.*;

/**
 * A charge before a brick wall with windows: what goes, and what each block round it has had (kPa, Pa s). Goes into mod/laws/src/test/java/ua/zentix/destruction/law to be run:
 * ./gradlew :laws:test --tests '*BeforeAWindow*' -i | grep CASE
 */
class BeforeAWindowTest {
    static void run(String name, boolean window, int storeys, int depth, int cx, int out, double kg, boolean cross) {
        Map<Long, Stuff> is = new HashMap<>();
        List<int[]> blocks = new ArrayList<>();
        for (int n = 0; n < storeys; n++) for (int x = 0; x < 25; x++) for (int z = 0; z < depth; z++) {
            boolean side = x == 0 || z == 0 || x == 24 || z == depth - 1, wall = side || cross && x % 8 == 0 && z != depth / 2;
            for (int k = 0; k < 4; k++) {
                if (k < 3 && !wall) continue;
                Stuff s = k == 3 ? Stuffs.CONCRETE : window && side && k == 1 && (x + z) % 4 > 1 && x % 8 != 0 ? Stuffs.GLASS : Stuffs.BRICK;
                is.put(key(x, 4 * n + k, z), s); blocks.add(new int[]{x, 4 * n + k, z});
            }
        }
        Cells c = (x, y, z) -> y < 0 ? Stuff.UNKNOWN : is.getOrDefault(key(x, y, z), Stuff.AIR);
        int y = storeys > 2 ? 9 : 1;
        Blown b = Blown.begin(c, blocks, cx, y, -out, kg);
        b.on(Double.MAX_VALUE);
        List<Blown.Gone> g = b.answer();
        Map<String, Integer> by = new TreeMap<>();
        for (Blown.Gone o : g) by.merge(c.at(o.x(), o.y(), o.z()).name(), 1, Integer::sum);
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < b.s.n; i++) if (b.s.z[i] == 0 && Math.abs(b.s.x[i] - cx) < 3 && Math.abs(b.s.y[i] - y) < 2) s.append(String.format(Locale.ROOT, " (%d,%d %s %.0fkPa %.0f)", b.s.x[i], b.s.y[i], c.at(b.s.x[i], b.s.y[i], 0).name(), b.most[6 * i + 5] / 1000, b.had[6 * i + 5]));
        System.out.println("CASE " + name + " " + kg + " kg " + out + " off: " + by + s);
    }
    static long key(int x, int y, int z) { return (long) (x + 1000) << 40 | (long) (y + 1000) << 20 | z + 1000; }

    @Test void cases() {
        for (double kg : new double[]{8, 50}) for (boolean w : new boolean[]{false, true}) run(w ? "windows, one storey" : "blind, one storey", w, 1, 13, 10, 1, kg, true);
        run("windows, six storeys", true, 6, 13, 10, 1, 50, true);
        run("windows, six storeys", true, 6, 13, 10, 3, 50, true);
        run("blind, six storeys", false, 6, 13, 10, 1, 50, true);
    }
}
