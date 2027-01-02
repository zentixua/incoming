package ua.zentix.blast.law;

import java.util.List;
import ua.zentix.base.api.Shock;
import ua.zentix.destruction.law.Break;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.laws.front.OneFront;

/**
 * The front of a burst as it comes to bodies: through doors, round corners and back off the walls beside them, by the engine's own front ({@link OneFront}). Only as far as a body can lose anything by it, and over bare land not worked at all: there
 * it is the open's.
 */
public final class Reach {
    /** Less is no harm, m/s of the chest; and as far as so quick a chest is looked for. */
    private static final double FEELS = 3;
    /** Blocks beside a body in which a wall is looked for: an echo from farther comes when the front has passed. */
    private static final int WALLS = 6;
    /** Blocks under the lowest of them through which the front still finds a way round. */
    private static final int UNDER = 2;
    /** Blocks beside the straight way to a body: a shade farther from it takes nothing of what comes there that he could tell. */
    private static final int ASIDE = 2;
    private static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    private final Cells cells;
    private final double x, y, z, kg;
    private final int ox, oy, oz;
    /** Null: the open's. */
    private final OneFront front;
    public final double far;
    /** s by metre, when first asked for. */
    private float[] arrival;

    /** What came to one. {@code share}: of the open's push. */
    public record Comes(Harm.Felt felt, double push, double share) {}

    /** @param kg working charge ({@link Charge#working}) */
    private Reach(Cells cells, double x, double y, double z, double kg, OneFront front, double far) {
        this.cells = cells;
        this.x = x;
        this.y = y;
        this.z = z;
        this.kg = kg;
        this.front = front;
        this.far = far;
        ox = Charge.floor(x);
        oy = Charge.floor(y);
        oz = Charge.floor(z);
    }

    /** As far as a front of that working charge hurts or moves anybody, m. */
    public static double far(double kg) {
        // most charges of a salvo weigh the same
        double[] last = known;
        if (last[0] == kg) return last[1];
        double r = 1;
        while (Chest.speed(Harm.turned(Shock.peak(r, kg)), Harm.lasts(Shock.peak(r, kg), Shock.impulse(r, kg))) > FEELS) r *= 1.05;
        known = new double[]{kg, r};
        return r;
    }

    private static volatile double[] known = {0, 1};

    /** Over land where nothing stands in anybody's way ({@link #clear}): nothing is worked. */
    public static Reach open(Cells cells, double x, double y, double z, double kg) {
        return new Reach(cells, x, y, z, kg, null, far(kg));
    }

    /** @param bodies x, y, z of each: as far as the farthest of them it is worked */
    public static Reach of(Cells cells, double x, double y, double z, double kg, List<double[]> bodies) {
        double far = far(kg), most = 0;
        int ox = Charge.floor(x), oy = Charge.floor(y), oz = Charge.floor(z), low = oy;
        for (double[] b : bodies) {
            double d = dist(b[0], b[1], b[2], x, y, z);
            if (d > far) continue;
            most = Math.max(most, d);
            low = Math.min(low, Charge.floor(b[1]));
        }
        int m = (int) Math.ceil(most) + 1;
        if (most == 0) return open(cells, x, y, z, kg);
        int[] tops = new int[(2 * m + 1) * (2 * m + 1)];
        int bottom = Math.max(low - UNDER, oy - m), over = Integer.MIN_VALUE;
        for (int a = -m; a <= m; a++) for (int c = -m; c <= m; c++) {
            int h = oy + m;
            while (h >= bottom && !stands(cells, ox + a, h, oz + c)) h -= cells instanceof Empty e && e.empty(ox + a, h, oz + c) ? (h & 15) + 1 : 1;
            h = Math.max(h, bottom - 1);
            tops[(a + m) * (2 * m + 1) + c + m] = h;
            over = Math.max(over, h);
        }
        // over the highest block the front takes all for open sky and lit; over a charge that has a roof it is not, and is worked as well
        int top = Math.max(roof(cells, ox, oy, oz, m) ? oy + m : over, bottom);
        OneFront f = new OneFront(new OneFront.Land() {
            @Override
            public Stuff at(int a, int b, int c) {
                return cells.at(a, b, c);
            }

            @Override
            public int top(int a, int c) {
                a += m - ox;
                c += m - oz;
                return a < 0 || c < 0 || a > 2 * m || c > 2 * m ? bottom - 1 : tops[a * (2 * m + 1) + c];
            }

            @Override
            public int low() {
                return bottom;
            }

            @Override
            public int high() {
                return top;
            }
        }, ox, oy, oz, OneFront.Wave.tnt(kg), m);
        f.field((a, b, c, s) -> {});
        return new Reach(cells, x, y, z, kg, f, far);
    }

    /** No lower than the highest block of a column. */
    public interface Tops {
        int at(int x, int z);
    }

    /** Nothing stands round the way from the charge to a body, over the lower of them: what comes there is the open's. */
    public boolean clear(double x, double y, double z, Tops tops) {
        int bx = Charge.floor(x), by = Charge.floor(y), bz = Charge.floor(z);
        int low = Math.min(oy, by), high = Math.max(oy, by) + ASIDE;
        double wx = bx - ox, wz = bz - oz, l = wx * wx + wz * wz;
        for (int b = low; b <= high; b++) if (stands(cells, bx, b, bz)) return false;
        for (int a = Math.min(ox, bx) - ASIDE; a <= Math.max(ox, bx) + ASIDE; a++) for (int c = Math.min(oz, bz) - ASIDE; c <= Math.max(oz, bz) + ASIDE; c++) {
            // only what is near the line itself, not the whole box
            double t = l == 0 ? 0 : Math.clamp(((a - ox) * wx + (c - oz) * wz) / l, 0, 1);
            if (sq(a - ox - t * wx) + sq(c - oz - t * wz) > ASIDE * ASIDE + .5) continue;
            if (tops.at(a, c) < low) continue;
            for (int b = low; b <= high; b++) if (stands(cells, a, b, c)) return false;
        }
        return true;
    }

    /** Whether something stands over the charge, up to so many blocks. */
    public static boolean roof(Cells cells, int x, int y, int z, int high) {
        for (int k = 1; k <= high; k++) if (stands(cells, x, y + k, z)) return true;
        return false;
    }

    /** What is not in memory stands in nobody's way. */
    private static boolean stands(Cells cells, int x, int y, int z) {
        Stuff s = cells.at(x, y, z);
        return s != Stuff.UNKNOWN && s.solid();
    }

    /** Land that knows whole cubes of 16 without a block in them. */
    public interface Empty extends Cells {
        boolean empty(int x, int y, int z);
    }

    /** What comes to the least hidden of these heights of a body, and back to it from the walls beside it. Null: nothing it would feel. */
    public Comes at(double bx, double[] heights, double bz, double width) {
        double chest = 0, at = 0, r = 0;
        for (double h : heights) {
            double d = Math.max(.5, dist(bx, h, bz, x, y, z)), share = d > far ? 0 : share(bx, h, bz, false);
            if (share <= 0) continue;
            double c = Chest.speed(Harm.turned(Shock.peak(d, kg) * share), Harm.lasts(Shock.peak(d, kg) * share, Shock.impulse(d, kg) * share(bx, h, bz, true)));
            if (r > 0 && c <= chest) continue;
            chest = c;
            at = h;
            r = d;
        }
        if (r == 0) return null;
        double push = share(bx, at, bz, true), peak = Shock.peak(r, kg) * share(bx, at, bz, false), impulse = Shock.impulse(r, kg) * push, thrown = Harm.thrown(peak, Harm.lasts(peak, impulse), width);
        if (chest < 2 * Harm.CHEST_DEATH) chest = Math.max(chest, echoes(bx, at, bz, peak, impulse, r));
        return new Comes(new Harm.Felt(chest, thrown, true, 0), Harm.push(thrown), push);
    }

    private double share(double bx, double by, double bz, boolean impulse) {
        return front == null ? 1 : front.share(Charge.floor(bx), Charge.floor(by), Charge.floor(bz), impulse);
    }

    /**
     * The chest under the front and all that comes back of it: each wall beside the body stands for a charge as far behind it as the true one is before it, as strong as makes the pressure on the wall itself the one it is by {@link Break#onFace}; in a
     * corner the walls mirror each other. The ground is in the working charge already.
     */
    private double echoes(double bx, double by, double bz, double peak, double impulse, double r) {
        double[] b = {bx, by, bz}, c = {x, y, z};
        double[][] walls = new double[6][];
        double longest = Harm.lasts(peak, impulse);
        int any = 0;
        for (int k = 0; k < 6; k++) {
            if (k == 3) continue;
            int axis = k / 2, way = (k & 1) == 0 ? 1 : -1;
            int px = Charge.floor(bx), py = Charge.floor(by), pz = Charge.floor(bz);
            for (int n = 1; n <= WALLS; n++) {
                px += D[k][0];
                py += D[k][1];
                pz += D[k][2];
                if (!stands(cells, px, py, pz)) continue;
                double wall = (axis == 0 ? px : axis == 1 ? py : pz) + (way > 0 ? 0 : 1), own = Math.abs(wall - c[axis]), his = Math.abs(wall - b[axis]);
                // the charge is behind it: what comes through is in the front already
                if ((wall - c[axis]) * way <= 0) break;
                double t = own / (own + his);
                double[] hit = {bx, by, bz};
                for (int i = 0; i < 3; i++) hit[i] = i == axis ? wall - .5 * way : c[i] + (b[i] - c[i]) * t;
                double rw = Math.max(.5, dist(hit[0], hit[1], hit[2], x, y, z)), open = Shock.peak(rw, kg), s = share(hit[0], hit[1], hit[2], false);
                if (s * open < 1000) break;
                walls[k] = new double[]{2 * wall - c[axis], Break.onFace(s * open, own / rw) / (s * open) - 1, s, share(hit[0], hit[1], hit[2], true)};
                any++;
                break;
            }
        }
        if (any == 0) return 0;
        double[] top = new double[28], lasts = new double[28], comes = new double[28];
        int n = 0;
        double first = when(r), end = first + longest;
        top[n] = Harm.turned(peak);
        lasts[n] = longest;
        comes[n++] = first;
        for (int i = -1; i < 2; i++) for (int j = -1; j < 2; j++) for (int k = -1; k < 2; k++) {
            double[] q = i < 0 ? null : walls[i], u = j < 0 ? null : walls[2 + j], v = k < 0 ? null : walls[4 + k];
            if (q == null && i >= 0 || u == null && j >= 0 || v == null && k >= 0 || i < 0 && j < 0 && k < 0) continue;
            double gain = 1, s = 1, late = 1;
            double[] m = c.clone();
            for (int a = 0; a < 3; a++) {
                double[] w = a == 0 ? q : a == 1 ? u : v;
                if (w == null) continue;
                m[a] = w[0];
                gain *= w[1];
                s = Math.min(s, w[2]);
                late = Math.min(late, w[3]);
            }
            double way = dist(bx, by, bz, m[0], m[1], m[2]), p = Shock.peak(way, kg) * s, l = Harm.lasts(p, Shock.impulse(way, kg) * late), at = when(way);
            // it adds nothing a chest could tell
            if (p * gain < .05 * peak || at > first + longest && p * gain < peak) continue;
            top[n] = p * gain;
            lasts[n] = l;
            comes[n++] = at;
            end = Math.max(end, at + l);
        }
        if (n == 1) return 0;
        // finer than the quickest of them falls off, and no finer than a chest can tell
        int steps = (int) Math.clamp((end - first) / 1e-4, 64, 300);
        double[] t = new double[steps + 1], p = new double[steps + 1];
        for (int i = 0; i <= steps; i++) {
            t[i] = first + (end - first) * i / steps;
            for (int k = 0; k < n; k++) p[i] += Chest.falls(top[k], lasts[k], t[i] - comes[k]);
        }
        return Chest.speed(t, p, steps + 1);
    }

    /** s after the burst. */
    private double when(double r) {
        if (arrival == null) arrival = Shock.arrival(2 * ((int) Math.ceil(far) + WALLS) + 2, kg);
        int i = Math.min(arrival.length - 2, (int) r);
        return arrival[i] + (r - i) * (arrival[i + 1] - arrival[i]);
    }

    private static double dist(double a, double b, double c, double x, double y, double z) {
        return Math.sqrt(sq(a - x) + sq(b - y) + sq(c - z));
    }

    private static double sq(double v) {
        return v * v;
    }
}
