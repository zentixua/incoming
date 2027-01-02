package front;

import java.util.*;

import ua.zentix.base.api.Material;
import ua.zentix.destruction.law.Stuff;

/** Every answer of the front in many places, each scene summed up in one number: two builds that print the same lines answer alike to the last bit. */
final class Same {
    interface Made { Stuff at(int x, int y, int z); }

    public static void main(String[] a) {
        Stuff rock = Stuff.of(Material.FIRM, 1), glass = Stuff.of(Material.GLASS, 1);
        for (Time.Place p : Time.PLACES) one(p.name(), (x, y, z) -> p.solid().at(x, y, z) ? rock : Stuff.AIR, p.top(), p.kg(), p.reach());
        for (String s : "go57 go55 57 55 46 in1 street7 street5 in3 in5 turn3 side3 cave".split(" ")) {
            Scenes.Case c = Scenes.of(s);
            int ox = (int) Math.floor(c.at()[0]), oy = (int) Math.floor(c.at()[1]), oz = (int) Math.floor(c.at()[2]);
            one(s, (x, y, z) -> c.solid().at(x + ox, y + oy, z + oz) ? rock : Stuff.AIR, c.box()[4] - oy, c.kg(), 60);
        }
        // caves, mazes and towns by chance, some of them of what breaks
        for (int q = 0; q < 24; q++) {
            int seed = q;
            int k = seed % 4, n = 3 + seed % 5, kg = 4 << seed % 6;
            long salt = seed * 7919L;
            Made m = switch (k) {
                case 0 -> (x, y, z) -> y < 0 || y > 6 + seed % 3 || hash(Math.floorDiv(x, n), Math.floorDiv(y, n), Math.floorDiv(z, n), salt) % 100 < 45 && Math.abs(x) + Math.abs(z) > 2 ? rock : Stuff.AIR;
                case 1 -> (x, y, z) -> y < 0 ? rock : y < 5 + hash(Math.floorDiv(x + 2, n + 6), 0, Math.floorDiv(z + 2, n + 6), salt) % 9 && Math.floorMod(x + 2, n + 6) >= n && Math.floorMod(z + 2, n + 6) >= n ? hash(x, y, z, salt) % 5 == 0 ? glass : rock : Stuff.AIR;
                case 2 -> (x, y, z) -> y == -1 || y == 3 || (Math.floorMod(x + 1, n + 1) == n || Math.floorMod(z + 1, n + 1) == n) && hash(Math.floorDiv(x + 1, n + 1), y > 1 ? 1 : 0, Math.floorDiv(z + 1, n + 1), salt) % 3 > 0 ? (y == 3 || (x + z) % 7 == 0) && y >= 0 ? glass : rock : y < 0 || y > 3 ? rock : Stuff.AIR;
                default -> (x, y, z) -> y < (int) (4 * Math.sin(x / (3. + n)) + 4 * Math.cos(z / (4. + n))) - 7 || y < 10 && y > -6 && hash(Math.floorDiv(x, 5), 1, Math.floorDiv(z, 5), salt) % 4 == 0 && Math.abs(x) + Math.abs(z) > 5 ? rock : Stuff.AIR;
            };
            one("chance " + seed, m, 14, kg, seed % 3 == 0 ? 90 : 48);
        }
    }

    private static long hash(long x, long y, long z, long s) { long h = (x * 73856093 ^ y * 19349663 ^ z * 83492791 ^ s) * 0x9E3779B97F4A7C15L; h ^= h >>> 29; return (h * 0xBF58476D1CE4E5B9L >>> 33); }

    private static void one(String name, Made m, int top, double kg, int reach) {
        long[] out = {7, 0};
        OneFront f = new OneFront(new OneFront.Land() {
            public Stuff at(int x, int y, int z) { return m.at(x, y, z); }
            public int top(int x, int z) { int y = top; while (y > -16 && !m.at(x, y, z).solid()) y--; return y; }
            public int low() { return -15; }
            public int high() { return top; }
        }, 0, 0, 0, OneFront.Wave.tnt(kg), reach);
        f.field((x, y, z, r) -> { out[0] += ((x * 31L + y) * 31 + z) * 0x9E3779B97F4A7C15L ^ Float.floatToIntBits(r) * 0xBF58476D1CE4E5B9L; out[1]++; });
        long all = out[0];
        int[] led = {0};
        for (int x = -66; x <= 66; x++) for (int z = -66; z <= 66; z++) for (int y = -14; y <= top + 2; y++) {
            float p = f.share(x, y, z, false), i = f.share(x, y, z, true);
            double s = f.seconds(x, y, z);
            all = (all * 31 + Float.floatToIntBits(p)) * 31 + Float.floatToIntBits(i);
            all = all * 31 + Double.hashCode(s);
            if (s >= 0) { led[0]++; for (int k = 0; k < 3; k++) all = all * 31 + Double.hashCode(f.onto(x, y, z, k == 0 ? 1 : 0, k == 1 ? 1 : 0, k == 2 ? 1 : 0)); }
        }
        System.out.printf("%-30s %7d broken %7d led by ways %x%n", name, out[1], led[0], all);
    }
}
