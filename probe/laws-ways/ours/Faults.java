package front;

import java.util.*;
import java.util.concurrent.atomic.*;
import java.util.stream.*;

import ua.zentix.base.api.Material;
import ua.zentix.destruction.law.Stuff;

/**
 * Five faults a fresh reader found in the rule between walls (#1780), each as a trial with its line. Faults [which, of hole none turn listed one] [scenes] [seed] [say]. Drawn scenes: a town, crooked streets, a maze under a roof, caves, pillars.
 * hole: a charge in a house's outer wall or close by it, other houses across a yard: nowhere over there more than 1.5 times the open front at the mouth of their alley. none: no answer that is no number.
 * turn: turned and mirrored the same to 1 in 100. listed: how far the asker looks changes no place within 5 blocks by over 5 in 100. one: one block put or taken changes no place 9 blocks off or more by over 1.5 times; told apart by how far off.
 */
final class Faults {
    static final Stuff ROCK = Stuff.of(Material.FIRM, 1);
    static final int H = 100, UP = 40, DOWN = 8;

    /** A piece of made-up land, rigid; turned eight ways. */
    static final class Scene implements OneFront.Land {
        final String name; final BitSet b; final int k; int high;
        Scene(String n) { name = n; b = new BitSet(); k = 0; }
        Scene(Scene s, int k, boolean copy) { name = s.name; b = copy ? (BitSet) s.b.clone() : s.b; this.k = k; high = s.high; }
        private static int key(int x, int y, int z) { return ((x + H) * (2 * H + 1) + z + H) * (UP + DOWN) + y + DOWN; }
        private static boolean in(int x, int y, int z) { return x >= -H && x <= H && z >= -H && z <= H && y >= -DOWN && y < UP; }
        Scene box(int x0, int y0, int z0, int x1, int y1, int z1, boolean on) { for (int x = Math.max(-H, x0); x <= Math.min(H, x1); x++) for (int z = Math.max(-H, z0); z <= Math.min(H, z1); z++) for (int y = Math.max(-DOWN, y0); y <= Math.min(UP - 1, y1); y++) { b.set(key(x, y, z), on); if (on) high = Math.max(high, y); } return this; }
        static int[] turn(int k, int x, int z) { int a = (k & 1) == 0 ? x : -x, c = (k & 2) == 0 ? z : -z; return (k & 4) == 0 ? new int[]{a, c} : new int[]{c, a}; }
        static int[] back(int k, int x, int z) { if ((k & 4) != 0) { int t = x; x = z; z = t; } return new int[]{(k & 1) == 0 ? x : -x, (k & 2) == 0 ? z : -z}; }
        boolean is(int x, int y, int z) { if (k != 0) { int[] p = back(k, x, z); x = p[0]; z = p[1]; } return in(x, y, z) ? b.get(key(x, y, z)) : y < 0; }
        public Stuff at(int x, int y, int z) { return is(x, y, z) ? ROCK : Stuff.AIR; }
        public int top(int x, int z) { int y = high; while (y >= -DOWN && !is(x, y, z)) y--; return y; }
        public int low() { return -DOWN; }
        public int high() { return high; }
    }

    static Scene draw(Random r, int kind) {
        Scene s = new Scene(new String[]{"town", "crooked", "maze", "caves", "pillars"}[kind]);
        s.box(-H, -DOWN, -H, H, -1, H, true);
        int p = 2 + r.nextInt(5), h = 3 + r.nextInt(9), w = 4 + r.nextInt(9);
        switch (kind) {
            case 0 -> { int a = r.nextInt(w + p), c = r.nextInt(w + p); for (int x = -H - a; x <= H; x += w + p) for (int z = -H - c; z <= H; z += w + p) { int q = h + r.nextInt(3); s.box(x, 0, z, x + w - 1, q, z + w - 1, true); if (r.nextBoolean()) s.box(x + 1, 0, z + 1, x + w - 2, q - 1, z + w - 2, false).box(x, 0, z + 1, x, 1, z + 1, false); } }
            case 1 -> { for (int q = 0; q < 900; q++) { int x = r.nextInt(2 * H) - H, z = r.nextInt(2 * H) - H, a = 2 + r.nextInt(7), c = 2 + r.nextInt(7); s.box(x, 0, z, x + a, 2 + r.nextInt(h), z + c, true); } s.box(-1 - r.nextInt(2), 0, -H, 1 + r.nextInt(3), UP - 1, H, false); }
            case 2 -> { int c = p + 1; s.box(-H, 4, -H, H, 5, H, true); for (int x = -H; x <= H; x += c) for (int z = -H; z <= H; z += c) { if (r.nextInt(5) < 3) s.box(x, 0, z, x, 3, z + c, true); if (r.nextInt(5) < 3) s.box(x, 0, z, x + c, 3, z, true); } }
            case 3 -> { s.box(-H, 0, -H, H, 12, H, true); int x = 0, y = 1, z = 0; for (int q = 0; q < 260; q++) { int a = 1 + r.nextInt(3); s.box(x - a, Math.max(0, y - a), z - a, x + a, y + a, z + a, false); int d = r.nextInt(5); int l = 1 + r.nextInt(5); if (d == 0) x += l; if (d == 1) x -= l; if (d == 2) z += l; if (d == 3) z -= l; if (d == 4) y = Math.clamp(y + r.nextInt(3) - 1, 0, 9); if (Math.abs(x) > H - 9 || Math.abs(z) > H - 9) { x = 0; z = 0; } } }
            default -> { int c = 3 + r.nextInt(4); for (int x = -H; x <= H; x += c) for (int z = -H; z <= H; z += c) s.box(x, 0, z, x, 2 * h, z, true); }
        }
        // the charge has room for itself
        return s.box(0, 0, 0, 0, 0, 0, false);
    }

    static OneFront run(OneFront.Land s, double kg, int reach, int cy) { OneFront f = new OneFront(s, 0, cy, 0, OneFront.Wave.tnt(kg), reach); f.field((x, y, z, r) -> {}); return f; }

    static double peak(OneFront f, int x, int y, int z, int cy) { double v = y - cy; return f.wave.peak(Math.max(.5, Math.sqrt(x * x + v * v + z * z))) * f.share(x, y, z, false); }

    /** Whether a front led by walls is beside a place. */
    static boolean near(OneFront f, int x, int y, int z) { for (int a = -1; a < 2; a++) for (int b = -1; b < 2; b++) for (int c = -1; c < 2; c++) if (f.seconds(x + a, y + b, z + c) >= 0) return true; return false; }

    interface Trial { String at(int j, Random r); }

    static void each(String name, String line, int n, long seed, boolean say, Trial t) {
        AtomicInteger bad = new AtomicInteger();
        String[] out = new String[n];
        IntStream.range(0, n).parallel().forEach(j -> { out[j] = t.at(j, new Random(seed * 7919 + j)); if (out[j] != null) bad.incrementAndGet(); });
        System.out.printf("%-7s %4d of %d over the line: %s%n", name, bad.get(), n, line);
        if (say) for (int j = 0; j < n; j++) if (out[j] != null) System.out.println("   " + j + " " + out[j]);
    }

    public static void main(String[] a) {
        Locale.setDefault(Locale.ROOT);
        String which = a.length > 0 ? a[0] : "all";
        int n = a.length > 1 ? Integer.parseInt(a[1]) : 100;
        long seed = a.length > 2 ? Long.parseLong(a[2]) : 1;
        boolean say = a.length > 3, all = which.equals("all");
        if (all || which.equals("hole")) each("hole", "across a yard over 1.5 times the open front at the mouth", 48, seed, say, (j, r) -> {
            int away = 8 + 4 * (j / 2 % 3), wide = 2 + j / 6 % 2, deep = j % 2, cz = j / 12 % 2 == 0 ? 0 : 1, kg = j / 24 == 0 ? 1 : 4;
            Scene s = new Scene("hole").box(-H, -DOWN, -H, H, -1, H, true).box(-4, 0, -6 - 6 * deep, 4, 3, 0, true).box(-3, 0, -5 - 6 * deep, 3, 2, -1, false).box(0, 1, 0, 0, 1, 0, false);
            if (deep == 1) s.box(-3, 0, -5, -1, 2, -1, true).box(1, 0, -5, 3, 2, -1, true).box(0, 2, -5, 0, 2, -1, true);
            s.box(-6, 0, away, -1, 3, away + 9, true).box(wide - 1, 0, away, 6, 3, away + 9, true).box(0, 1, cz, 0, 1, cz, false);
            OneFront f = new OneFront(s, 0, 1, cz, OneFront.Wave.tnt(kg), 32);
            f.field((x, y, z, q) -> {});
            double top = 0, mouth = f.wave.peak(away - cz - .5);
            String w = "";
            for (int x = -8; x <= 8; x++) for (int z = away - 1; z < away + 10; z++) for (int y = 0; y < 4; y++) if (!s.is(x, y, z)) { double v = f.wave.peak(Math.sqrt(x * x + (y - 1) * (y - 1) + (z - cz) * (z - cz))) * f.share(x, y, z, false); if (v > top) { top = v; w = x + "," + y + "," + z; } }
            return top > 1.5 * mouth ? String.format("yard %d, way %d wide, charge %s %s, %d kg: %.0f kPa at %s, open at the mouth %.0f", away, wide, cz == 0 ? "in the wall" : "before it", deep == 1 ? "with a way behind" : "", kg, top / 1e3, w, mouth / 1e3) : null;
        });
        if (all || which.equals("none")) each("none", "answers that are no number", 4 * n, seed, say, (j, r) -> {
            Scene s;
            if (j % 2 == 0) s = draw(r, j / 2 % 5);
            else {
                // a closed corridor with a door beside the charge, a yard, an alley
                int wide = 1 + r.nextInt(3), arm = 2 + r.nextInt(6), hall = 6 + r.nextInt(12), deep = 4 + r.nextInt(8);
                s = new Scene("corridor").box(-H, -DOWN, -H, H, -1, H, true).box(-arm - 1, 0, -1, arm + 1, 3, wide, true).box(-arm, 0, 0, arm, 2, wide - 1, false).box(1, 0, wide, 1, 1, wide, false)
                    .box(-7, 0, wide + hall, -1, 3, wide + hall + deep, true).box(wide, 0, wide + hall, wide + 6, 3, wide + hall + deep, true);
            }
            double kg = Math.pow(10, r.nextDouble() * 4 - 1.3);
            int reach = 10 + r.nextInt(30);
            OneFront f = run(s, kg, reach, 0);
            for (int x = -reach; x <= reach; x++) for (int z = -reach; z <= reach; z++) for (int y = -2; y <= s.high + 1; y++) {
                float p = f.share(x, y, z, false), i = f.share(x, y, z, true);
                double t = f.seconds(x, y, z), o = f.onto(x, y, z, 1, 0, 0);
                if (!(p >= 0 && p < 1e6 && i >= 0 && i < 1e6 && t < 1e3 && t > -2 && o >= 0 && o < 1.001)) return s.name + " " + kg + " kg at " + x + "," + y + "," + z + ": " + p + " " + i + " " + t + " " + o;
            }
            return null;
        });
        if (all || which.equals("turn")) each("turn", "turned or mirrored another front, by over 1 in 100", n, seed, say, (j, r) -> {
            Scene s = draw(r, j % 5);
            double kg = Math.pow(10, r.nextDouble() * 3 - .3), worst = 0;
            int reach = 10 + r.nextInt(30);
            OneFront f = run(s, kg, reach, 0);
            String w = "";
            for (int k = 1; k < 8; k++) {
                OneFront g = run(new Scene(s, k, false), kg, reach, 0);
                for (int x = -reach; x <= reach; x++) for (int z = -reach; z <= reach; z++) for (int y = -2; y <= s.high + 1; y++) {
                    if (s.is(x, y, z)) continue;
                    int[] p = Scene.turn(k, x, z);
                    for (int i = 0; i < 2; i++) { double u = f.share(x, y, z, i == 1), v = g.share(p[0], y, p[1], i == 1), d = Math.abs(u - v) / Math.max(.01, u); if (d > worst) { worst = d; w = (i == 1 ? "push " : "peak ") + x + "," + y + "," + z + " turn " + k + " " + u + " / " + v; } }
                }
            }
            return worst > .01 ? s.name + " " + reach + " " + w : null;
        });
        if (all || which.equals("listed")) each("listed", "within 5 blocks another front when the asker looks farther", n, seed, say, (j, r) -> {
            Scene s = draw(r, j % 5);
            double kg = Math.pow(10, r.nextDouble() * 3 - .3), worst = 0;
            int near = 7 + r.nextInt(9);
            OneFront f = run(s, kg, near, 0), g = run(s, kg, 64, 0);
            String w = "";
            for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) for (int y = 0; y <= Math.min(5, s.high + 1); y++) {
                if (s.is(x, y, z)) continue;
                for (int i = 0; i < 2; i++) { double u = f.share(x, y, z, i == 1), v = g.share(x, y, z, i == 1), d = Math.abs(u - v) / Math.max(.01, v); if (d > worst) { worst = d; w = (i == 1 ? "push " : "peak ") + x + "," + y + "," + z + " looked " + near + ": " + u + ", 64: " + v; } }
            }
            return worst > .05 ? s.name + " " + w : null;
        });
        if (all || which.equals("one")) {
          for (boolean touches : new boolean[]{false, true}) {
            int[] far = new int[4];
            each("one", touches ? "one block anywhere changes a place 9 off or more by over 1.5 times" : "the same, a block that touches no way", n, seed, say, (j, r) -> {
                Scene s = draw(r, new int[]{0, 1, 2, 3, 1}[j % 5]);
                double kg = Math.pow(10, r.nextDouble() * 3 - .3), worst = 0;
                int reach = 15 + r.nextInt(20), q = 0;
                OneFront f = run(s, kg, reach, 0);
                String w = "";
                for (int t = 0; t < 12; t++) {
                    int x, y, z, tries = 0;
                    do { x = r.nextInt(2 * reach) - reach; z = r.nextInt(2 * reach) - reach; y = r.nextInt(Math.min(UP - 1, s.high + 1)); } while (x * x + y * y + z * z < 9 || !touches && tries++ < 200 && near(f, x, y, z));
                    if (tries > 200) continue;
                    Scene u = new Scene(s, 0, true);
                    boolean off = s.is(x, y, z);
                    u.box(x, y, z, x, y, z, !off);
                    OneFront g = run(u, kg, reach, 0);
                    for (int X = -reach; X <= reach; X++) for (int Z = -reach; Z <= reach; Z++) for (int Y = 0; Y <= s.high + 1; Y++) {
                        if (Math.abs(X - x) + Math.abs(Y - y) + Math.abs(Z - z) < 9 || s.is(X, Y, Z) || X * X + Z * Z > reach * reach) continue;
                        double p = peak(f, X, Y, Z, 0), v = peak(g, X, Y, Z, 0);
                        // a closed place that gets a hole is another place
                        if (off && p == 0) continue;
                        double d = Math.abs(Math.log((v + 2000) / (p + 2000)));
                        if (d > worst) { worst = d; w = String.format("%s %d,%d,%d: at %d,%d,%d %.1f to %.1f kPa, open %.1f", off ? "taken" : "put", x, y, z, X, Y, Z, p / 1e3, v / 1e3, f.open(X, Y, Z, false) * f.wave.peak(Math.sqrt(X * X + Y * Y + Z * Z)) / 1e3); }
                    }
                }
                synchronized (far) { far[worst < Math.log(1.1) ? 0 : worst < Math.log(1.5) ? 1 : worst < Math.log(3) ? 2 : 3]++; }
                return worst > Math.log(1.5) ? String.format("%.1f times, %s %s reach %d, %.1f kg", Math.exp(worst), s.name, w, reach, kg) : null;
            });
            System.out.printf("        the most one block of twelve did in a scene: under 1.1 times %d, to 1.5 %d, to 3 %d, more %d%n", far[0], far[1], far[2], far[3]);
          }
        }
    }
}
