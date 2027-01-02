package front;
import ua.zentix.destruction.law.*;
import java.util.*;
/** The front at the same places of drawn houses, turned and mirrored all eight ways. Args: how many, seed, charge at most so far, kg at most, solid (1: nothing breaks). */
public final class Mir {
    static int[] turn(int k, int x, int z) { int a = (k & 1) == 0 ? x : -x, b = (k & 2) == 0 ? z : -z; return (k & 4) == 0 ? new int[]{a, b} : new int[]{b, a}; }
    public static void main(String[] v) {
        int n = Integer.parseInt(v[0]), other = 0, scenes = 0; long seed = Long.parseLong(v[1]); double far = Double.parseDouble(v[2]), most = Double.parseDouble(v[3]), worst = 0; boolean solid = v[4].equals("1"); String where = "";
        int[] by = new int[8];
        for (int j = 0; j < n; j++) {
            Random r = new Random(seed * 1000003 + j);
            int w = 7 + r.nextInt(12), d = 7 + r.nextInt(8), h = 4 + r.nextInt(6);
            double g = 2 * Math.PI * r.nextDouble(), off = 12 + r.nextDouble() * (far - 12);
            int cx = (int) (off * Math.cos(g)), cz = (int) (off * Math.sin(g));
            double kg = Math.pow(most, r.nextDouble());
            Stuff of = solid ? Stuff.of(ua.zentix.base.api.Material.FIRM, 1) : r.nextBoolean() ? Stuffs.BOARDS : Stuffs.BRICK;
            Map<Long, Stuff> m = new HashMap<>();
            for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) for (int y = 0; y <= h; y++) if (y == h || x == 0 || z == 0 || x == w - 1 || z == d - 1) m.put(((long) (x + 500) << 40) | ((long) y << 20) | (z + 500), y < h && y % 3 == 1 && (x + z) % 4 == 2 ? (solid ? Stuff.AIR : Stuffs.GLASS) : of);
            float[][] got = new float[8][];
            for (int k = 0; k < 8; k++) {
                Map<Long, Stuff> q = new HashMap<>();
                int K = k; m.forEach((c, s) -> { int[] p = turn(K, (int) (c >> 40) - 500, (int) (c & 0xfffff) - 500); q.put(((long) (p[0] + 500) << 40) | (c >> 20 & 0xfffff) << 20 | (p[1] + 500), s); });
                int[] c = turn(k, cx, cz);
                OneFront.Land l = new OneFront.Land() {
                    public Stuff at(int x, int y, int z) { if (y < 0) return Stuff.UNKNOWN; if (Math.abs(x) > 400 || Math.abs(z) > 400) return Stuff.AIR; Stuff s = q.get(((long) (x + 500) << 40) | ((long) y << 20) | (z + 500)); return s == null ? Stuff.AIR : s; }
                    public int top(int x, int z) { for (int y = 10; y >= 0; y--) if (at(x, y, z) != Stuff.AIR) return y; return -1; }
                    public int low() { return -3; } public int high() { return 11; } };
                OneFront f = new OneFront(l, c[0], 1, c[1], OneFront.Wave.tnt(kg), (int) off + 26);
                f.field((x, y, z, s) -> {});
                float[] o = new float[2 * (w + 4) * (d + 4) * (h + 3)]; int i = 0;
                for (int x = -2; x < w + 2; x++) for (int z = -2; z < d + 2; z++) for (int y = 0; y < h + 3; y++) { int[] p = turn(k, x, z); o[i++] = f.share(p[0], y, p[1], false); o[i++] = f.share(p[0], y, p[1], true); }
                got[k] = o;
            }
            boolean bad = false;
            for (int k = 1; k < 8; k++) { double b = 0; for (int i = 0; i < got[0].length; i++) b = Math.max(b, Math.abs(got[k][i] - got[0][i])); if (b > .002) { bad = true; by[k]++; } if (b > worst) { worst = b; where = String.format(Locale.ROOT, "scene %d turn %d charge %d %d, %.0f kg, %d x %d x %d", j, k, cx, cz, kg, w, d, h); } }
            if (bad) other++;
        }
        System.out.printf(Locale.ROOT, "%d of %d scenes other when turned, by turn %s; worst share apart %.3f (%s)%n", other, n, Arrays.toString(by), worst, where);
    }
}
