import java.util.*;
import ua.zentix.together.fire.Burn;
import ua.zentix.together.fire.Burn.Stuff;

/** Runs the law alone, no game: how houses, gaps and woods burn. ./lab.sh; the lines it prints are the promises the unit tests of the library will hold. */
public final class Lab {
    final Map<Long, Stuff> blocks = new HashMap<>(); final int[] gone = {0}; Burn burn; double worst;
    void put(int x, int y, int z, Stuff s) { if (s == Stuff.AIR) blocks.remove(Burn.key(x, y, z)); else blocks.put(Burn.key(x, y, z), s); }
    Lab start(long seed) { burn = new Burn((x, y, z) -> y < 0 ? Stuff.STONE : blocks.getOrDefault(Burn.key(x, y, z), Stuff.AIR), c -> { gone[0]++; put(c.x, c.y, c.z, Stuff.AIR); }, seed); return this; }
    /** the wooden house of the common scene */
    void house(int X, int Z) {
        for (int x = 0; x < 15; x++) for (int z = 0; z < 9; z++) put(X + x, 0, Z + z, x == 0 || z == 0 || x == 14 || z == 8 ? Stuff.STONE : Stuff.BOARDS);
        for (int s = 0; s < 2; s++) for (int k = 1; k <= 4; k++) for (int x = 0; x < 15; x++) for (int z = 0; z < 9; z++) {
            int y = s * 4 + k; boolean ex = x == 0 || x == 14, ez = z == 0 || z == 8, post = ez && x % 7 == 0 || ex && z == 4 || x == 7 && z == 4;
            if (k == 4) { put(X + x, y, Z + z, ez || ex || x == 7 ? Stuff.LOG : Stuff.BOARDS); continue; } if (post) { put(X + x, y, Z + z, Stuff.LOG); continue; }
            if (!ex && !ez) { if (x == 7 && z != 2 && z != 6) put(X + x, y, Z + z, Stuff.BOARDS); continue; } if (s == 0 && z == 0 && x == 10 && k < 3) continue;
            put(X + x, y, Z + z, k == 2 && (ez ? x % 7 == 2 || x % 7 == 3 || x % 7 == 5 : z == 2 || z == 6) ? Stuff.GLASS : Stuff.BOARDS);
        }
        for (int i = 0; i <= 5; i++) for (int x = -1; x <= 15; x++) if (i == 5) put(X + x, 13, Z + 4, Stuff.THIN); else { put(X + x, 8 + i, Z + i - 1, Stuff.THIN); put(X + x, 8 + i, Z + 9 - i, Stuff.THIN); }
        for (int x : new int[]{0, 14}) for (int i = 1; i <= 4; i++) for (int z = i; z < 9 - i; z++) put(X + x, 8 + i, Z + z, Stuff.BOARDS);
        for (int x = 9; x <= 12; x++) for (int z = 3; z <= 6; z++) put(X + x, 0, Z + z, Stuff.CLOTH);
    }
    void tree(int x, int z, int h) { for (int y = h - 3; y <= h + 1; y++) for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) { int w = y > h - 1 ? 1 : 2; if (Math.abs(a) <= w && Math.abs(b) <= w && Math.abs(a) + Math.abs(b) < 2 * w) put(x + a, y, z + b, Stuff.LEAVES); } for (int y = 0; y < h; y++) put(x, y, z, Stuff.LOG); }
    int fuel(int x0, int x1) { int n = 0; for (var e : blocks.entrySet()) { int x = (int) (e.getKey() >> 38); if (x >= x0 && x < x1 && e.getValue().ordinal() >= 1 && e.getValue().ordinal() <= 6) n++; } return n; }
    int burning() { int n = 0; for (var c : burn.cells()) if (c.stage == Burn.Stage.BURNS) n++; return n; }
    void step(double dt) { long t = System.nanoTime(); burn.step(dt); worst = Math.max(worst, (System.nanoTime() - t) / 1e6); }

    public static void main(String[] a) {
        for (double dt : new double[]{.1, 1.2}) {
            Lab l = new Lab(); l.house(0, 0); int all = l.fuel(-9, 99); l.start(7); l.burn.light(11, 0, 5); l.burn.light(11, 0, 6); StringBuilder s = new StringBuilder(); double out = 0; int most = 0;
            for (double t = 0; t < 600; t += dt) { l.step(dt); int n = l.burning(); most = Math.max(most, n); if (n > 0) out = t; if ((int) (t / 20) != (int) ((t - dt) / 20)) s.append(' ').append(n).append('/').append(l.gone[0]); }
            System.out.printf(Locale.ROOT, "house, step %.1f s: burning/gone every 20 s:%s; most %d, out after %.0f s, %d of %d fuel blocks left, worst step %.1f ms%n", dt, s, most, out, l.fuel(-9, 99), all, l.worst);
        }
        for (double wind : new double[]{0, 3, 8}) {
            StringBuilder s = new StringBuilder();
            for (int gap = 2; gap <= 10; gap++) {
                Lab l = new Lab(); l.house(0, 0); int z0 = 9 + gap; for (int y = 0; y < 9; y++) for (int z = z0; z < z0 + 9; z++) for (int x : new int[]{0, 14}) l.put(x, y, z, Stuff.BOARDS); for (int y = 0; y < 9; y++) for (int x = 0; x < 15; x++) { l.put(x, y, z0, Stuff.BOARDS); l.put(x, y, z0 + 8, Stuff.BOARDS); }
                for (int x = 0; x < 15; x++) for (int z = z0; z < z0 + 9; z++) l.put(x, 9, z, Stuff.THIN); int[] n = {0, 0}; l.start(7); l.burn.windZ = wind; l.burn.light(11, 0, 5); l.burn.light(11, 0, 6); double when = 0;
                for (double t = 0; t < 420 && when == 0; t += .7) { l.step(.7); for (var c : l.burn.cells()) if (c.z >= z0 && c.stage == Burn.Stage.BURNS) when = t; } s.append(String.format(Locale.ROOT, "  %d m %s", gap, when > 0 ? "caught at " + (int) when : "stands"));
            }
            System.out.println("neighbour's wall behind the eaves, wind " + wind + " m/s:" + s);
        }
        for (double damp : new double[]{0, .3, .6, .9}) for (double wind : new double[]{0, 4}) {
            Lab l = new Lab(); Random r = new Random(3); for (int x = 0; x < 60; x += 5) for (int z = 0; z < 60; z += 5) l.tree(x + r.nextInt(3), z + r.nextInt(3), 5 + r.nextInt(3)); for (int x = -3; x < 63; x++) for (int z = -3; z < 63; z++) if (r.nextInt(5) < 2 && !l.blocks.containsKey(Burn.key(x, 0, z))) l.put(x, 0, z, Stuff.GRASS);
            int all = l.fuel(-9, 99); l.start(7); l.burn.damp = damp; l.burn.windX = wind; for (int k = 0; k < 4; k++) { l.put(8 + k, 0, 30, Stuff.BOARDS); l.burn.light(8 + k, 0, 30); } double out = 0; int most = 0; long c = System.nanoTime(); int n = 0;
            for (double t = 0; t < 600; t += 1) { l.step(1); int b = l.burning(); most = Math.max(most, b); if (b > 0) out = t; else if (t > 5) break; n++; }
            System.out.printf(Locale.ROOT, "wood of 144 trees, damp %.1f, wind %.0f: %d of %d fuel blocks burnt, most at once %d, out after %.0f s, step mean %.1f worst %.1f ms%n", damp, wind, all - l.fuel(-9, 99), all, most, out, (System.nanoTime() - c) / 1e6 / n, l.worst);
        }
    }
}
