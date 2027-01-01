package solidb;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeSet;
import ua.zentix.base.api.Material;
import ua.zentix.base.api.Shock;

/** A building on flat firm ground (y = 0 stands on it), what is done to it, and what is left. */
final class Site {
    static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    /** Share of a blow that goes on through the rubble of each wall broken before (as Break has it). */
    static final double RUBBLE = .35;
    /** Part of a plate's mass that moves with its middle (as Break has it). */
    static final double MOVING = .66;
    /** Shear a joint bears against its pull. */
    static double SHEARS = 2;

    final Map<Long, Material> put = new HashMap<>();
    /** Changes the numbers of a solve, for the trials of sensitivity. */
    static java.util.function.Consumer<Solid> tune = s -> {};
    static double strength = 1;
    /** Strength of this building; below 0: {@link #strength}. */
    double own = -1;
    /** For every number that buys only accuracy: 1, and smaller is finer. */
    double fine = 1;
    /** Shaking along x, both ways, g. */
    double quake;
    private boolean[] heldAsFound;
    /** Lowest corner. */
    int[] low;

    /** Order of blocks: null by place, else shuffled. */
    Random shuffle;

    Solid s;
    Material[] mat;
    final Map<Long, Integer> at = new HashMap<>();
    /** Blocks taken by hand; blown out; fallen after. */
    final TreeSet<Integer> taken = new TreeSet<>(), blown = new TreeSet<>(), fell = new TreeSet<>();
    boolean proved;
    double msProve, msBlow, msFall;

    static long key(int x, int y, int z) { return (x + (1L << 21)) << 42 | (y + 4096L) << 22 | (z + (1L << 21)); }

    Site set(int x, int y, int z, Material m) {
        if (m == null) put.remove(key(x, y, z)); else put.put(key(x, y, z), m);
        return this;
    }

    Site box(int x0, int y0, int z0, int x1, int y1, int z1, Material m) {
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) set(x, y, z, m);
        return this;
    }

    /** Walls of a box without floor and roof. */
    Site walls(int x0, int y0, int z0, int x1, int y1, int z1, Material m) {
        return box(x0, y0, z0, x1, y1, z0, m).box(x0, y0, z1, x1, y1, z1, m).box(x0, y0, z0, x0, y1, z1, m).box(x1, y0, z0, x1, y1, z1, m);
    }

    static int kx(long k) { return (int) (k >>> 42) - (1 << 21); }
    static int ky(long k) { return (int) (k >> 22 & 0xFFFFF) - 4096; }
    static int kz(long k) { return (int) (k & 0x3FFFFF) - (1 << 21); }

    /** Turned by quarters, mirrored, moved. */
    Site moved(int quarters, boolean mirror, int dx, int dz) {
        Site t = new Site();
        put.forEach((k, m) -> { int[] p = spot(quarters, mirror, dx, dz, kx(k), kz(k)); t.set(p[0], ky(k), p[1], m); });
        return t;
    }

    static int[] spot(int quarters, boolean mirror, int dx, int dz, int x, int z) {
        if (mirror) x = -x;
        for (int q = 0; q < quarters; q++) { int h = x; x = -z; z = h; }
        return new int[]{x + dx, z + dz};
    }

    static double turnsAt(Material m) { return m.form() == Material.Form.FIRM ? 1e6 : m.bend() * m.thickness() * m.thickness() / 6000 * strength; }
    /** Over its breadth: a section one metre deep and as wide as the element is thick. */
    static double strongAt(Material m) { return m.form() == Material.Form.FIRM ? 1e6 : m.bend() * m.thickness() / 6000 * strength; }

    /** What a block bears in a joint along {@code e} turned about axis {@code c}: it is thin there if its element goes on along that axis and is open on the third, as a wall or a floor is. */
    private double bends(Material m, int i, int[] e, int c) {
        int t = 0;
        while (t < 3 && (t == c || e[2 + t] != 0)) t++;
        return e[2 + c] != 0 || t == 3 || wide(i, c) && !wide(i, t) ? turnsAt(m) : strongAt(m);
    }

    private boolean wide(int i, int c) {
        for (int d = -1; d < 2; d += 2) if (at.containsKey(key(s0.x[i] + (c == 0 ? d : 0), s0.y[i] + (c == 1 ? d : 0), s0.z[i] + (c == 2 ? d : 0)))) return true;
        return false;
    }

    private Solid s0;

    static double pulls(Material m) { return m.form() == Material.Form.FIRM ? 1e6 : m.bend() * m.thickness() / 10000 * strength; }
    static double crushes(Material m) { return m.form() == Material.Form.FIRM ? 1e6 : m.bend() * m.thickness() * 3 / 1000 * strength; }

    /** Blocks and joints; then what each joint bears as found. */
    Site found() {
        List<Long> keys = new ArrayList<>(put.keySet());
        java.util.Collections.sort(keys);
        if (shuffle != null) java.util.Collections.shuffle(keys, shuffle);
        int n = keys.size();
        int[] x = new int[n], y = new int[n], z = new int[n];
        double[] w = new double[n];
        mat = new Material[n];
        for (int i = 0; i < n; i++) {
            long k = keys.get(i);
            at.put(k, i);
            x[i] = kx(k); y[i] = ky(k); z[i] = kz(k);
            mat[i] = put.get(k);
            w[i] = mat[i].mass() * 9.81 / 1000;
        }
        List<int[]> js = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            if (y[i] == 0) js.add(new int[]{-1, i, 0, 1, 0});
            for (int[] d : new int[][]{{1, 0, 0}, {0, 1, 0}, {0, 0, 1}, {1, 1, 0}, {1, -1, 0}, {1, 0, 1}, {1, 0, -1}, {0, 1, 1}, {0, 1, -1}}) {
                Integer o = at.get(key(x[i] + d[0], y[i] + d[1], z[i] + d[2]));
                if (o == null) continue;
                int many = Math.abs(d[0]) + Math.abs(d[1]) + Math.abs(d[2]);
                // over an edge only where no third block joins the two
                if (many == 2) {
                    int[] p = d[0] != 0 ? new int[]{d[0], 0, 0} : new int[]{0, d[1], 0}, q = {d[0] - p[0], d[1] - p[1], d[2] - p[2]};
                    if (at.containsKey(key(x[i] + p[0], y[i] + p[1], z[i] + p[2])) || at.containsKey(key(x[i] + q[0], y[i] + q[1], z[i] + q[2]))) continue;
                }
                js.add(new int[]{i, o, d[0], d[1], d[2]});
            }
        }
        int m = js.size();
        int[] a = new int[m], b = new int[m];
        double[] k = new double[6 * m], up = new double[6 * m], down = new double[6 * m], ra = new double[3 * m], rb = new double[3 * m];
        Solid q = new Solid(x, y, z, w, a, b, k, up, down, ra, rb);
        // nearer to rigid joints, to no slope past the limit and to a sharp net; and the solver's own
        q.yield *= fine; q.hard *= fine; q.net *= fine; q.shed *= fine; q.exact *= fine; q.felt *= fine; q.gentle = Math.pow(q.gentle, fine);
        tune.accept(q);
        s0 = q;
        low = box();
        double mine = own < 0 ? 1 : own / strength;
        for (int j = 0; j < m; j++) {
            int[] e = js.get(j);
            a[j] = e[0]; b[j] = e[1];
            Material B = mat[b[j]], A = a[j] < 0 ? B : mat[a[j]];
            boolean edge = Math.abs(e[2]) + Math.abs(e[3]) + Math.abs(e[4]) == 2;
            double pull = mine * Math.min(pulls(A), pulls(B)), crush = mine * Math.min(crushes(A), crushes(B));
            if (edge) pull /= 2;
            for (int c = 0; c < 3; c++) {
                ra[3 * j + c] = e[2 + c] * .5; rb[3 * j + c] = -e[2 + c] * .5;
                int o = 6 * j + c;
                k[o] = pull / q.yield;
                // a joint is a metre wide and as thick as the element; over its thin side it bends easily, over its breadth not
                double strong = mine * Math.min(bends(A, a[j] < 0 ? b[j] : a[j], e, c), bends(B, b[j], e, c)) / (edge ? 4 : 1);
                k[o + 3] = strong / q.yield;
                up[o + 3] = down[o + 3] = strong;
                if (edge) up[o] = down[o] = e[2 + c] == 0 ? pull : 2 * pull;
                else if (e[2 + c] == 0) up[o] = down[o] = SHEARS * pull;
                else { up[o] = pull; down[o] = crush; }
            }
        }
        s = q;
        long t = System.nanoTime();
        // what hangs in the air as found is held by the place
        for (int i : s.adrift()) s.held[i] = true;
        heldAsFound = s.held.clone();
        proved = s.prove();
        msProve = (System.nanoTime() - t) / 1e6;
        return this;
    }

    /** As found again: a proof serves many trials. */
    Site again() {
        java.util.Arrays.fill(s.here, true);
        System.arraycopy(heldAsFound, 0, s.held, 0, s.n);
        java.util.Arrays.fill(s.push, 0);
        taken.clear(); blown.clear(); fell.clear();
        quake = 0;
        s.stuck = 0;
        return this;
    }

    /** x0 y0 z0 x1 y1 z1 of all blocks. */
    int[] box() {
        int[] b = {1 << 30, 1 << 30, 1 << 30, -(1 << 30), -(1 << 30), -(1 << 30)};
        for (long k : put.keySet()) { int[] p = {kx(k), ky(k), kz(k)}; for (int c = 0; c < 3; c++) { b[c] = Math.min(b[c], p[c]); b[3 + c] = Math.max(b[3 + c], p[c]); } }
        return b;
    }

    Site take(int x0, int y0, int z0, int x1, int y1, int z1) {
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) {
            Integer i = at.get(key(x, y, z));
            if (i != null && s.here[i]) { s.here[i] = false; taken.add(i); }
        }
        return this;
    }

    /** What stands after; the hold of a thing that hung in the air stays with its larger part. */
    Site fall() {
        long t = System.nanoTime();
        hold();
        if (quake > 0) {
            // both ways from the same building, or the first would weigh more than the second
            boolean[] was = s.here.clone();
            TreeSet<Integer> both = new TreeSet<>();
            for (int way = -1; way < 2; way += 2) { System.arraycopy(was, 0, s.here, 0, s.n); shake(way * quake, 0); both.addAll(s.settle()); }
            System.arraycopy(was, 0, s.here, 0, s.n);
            for (int i : both) s.here[i] = false;
            fell.addAll(both);
            java.util.Arrays.fill(s.push, 0);
        }
        fell.addAll(s.settle());
        msFall = (System.nanoTime() - t) / 1e6;
        return this;
    }

    private void hold() {
        int n = s.n;
        boolean any = false;
        for (boolean h : s.held) any |= h;
        if (!any) return;
        int[] p = new int[n];
        for (int i = 0; i < n; i++) p[i] = i;
        // as found, and as it is now
        int[] was = p.clone();
        for (int j = 0; j < s.m; j++) if (s.a[j] >= 0) {
            was[Solid.root(was, s.a[j])] = Solid.root(was, s.b[j]);
            if (s.on(j)) p[Solid.root(p, s.a[j])] = Solid.root(p, s.b[j]);
        }
        int[] size = new int[n];
        long[] low = new long[n];
        java.util.Arrays.fill(low, Long.MAX_VALUE);
        for (int i = 0; i < n; i++) if (s.here[i]) { int r = Solid.root(p, i); size[r]++; low[r] = Math.min(low[r], key(s.x[i], s.y[i], s.z[i])); }
        Map<Integer, Integer> best = new HashMap<>();
        for (int i = 0; i < n; i++) if (s.here[i] && s.held[i] && Solid.root(p, i) == i) best.merge(Solid.root(was, i), i, (q, r) -> size[q] > size[r] || size[q] == size[r] && low[q] < low[r] ? q : r);
        for (int i = 0; i < n; i++) if (s.held[i] && s.here[i] && best.get(Solid.root(was, i)) != Solid.root(p, i)) s.held[i] = false;
    }

    // ---- a charge: a stand-in for front and gas, both of them the foundation's

    /** The steady push, Pa, that a plate must bear to outlast a pulse of {@code p} Pa and {@code i} Pa s: Break's rule turned round. */
    static double needs(double p, double i, double mass, double limit) {
        double lo = 0, hi = p;
        for (int k = 0; k < 60; k++) {
            double r = (lo + hi) / 2, q = p / r;
            double g = q <= 1 ? 0 : q < 2 ? 16.0 / 3 * (q - 1) * (q - 1) * (q - 1) / (q * q * q * q) : 1 - 4 / (3 * q);
            if (i * i * g > 2 * MOVING * mass * r * limit) lo = r; else hi = r;
        }
        return hi;
    }

    Site blow(double cx, double cy, double cz, double kg) {
        long t0 = System.nanoTime();
        boolean[] asked = new boolean[s.n], was = s.held.clone();
        for (int round = 0; round < 40; round++) {
            java.util.Arrays.fill(s.push, 0);
            // the gas goes on into what has been opened, thinner, and out by what is open to the sky
            double[] gas = gas((int) Math.floor(cx), (int) Math.floor(cy), (int) Math.floor(cz), kg);
            boolean any = false;
            boolean[] now = new boolean[s.n];
            List<Integer> weak = new ArrayList<>();
            for (int i = 0; i < s.n; i++) if (s.here[i] && !asked[i] && !was[i]) {
                for (int d = 0; d < 6; d++) {
                    int ax = s.x[i] + D[d][0], ay = s.y[i] + D[d][1], az = s.z[i] + D[d][2];
                    Integer o = at.get(key(ax, ay, az));
                    if (o != null && s.here[o] || ay < 0) continue;
                    double fx = s.x[i] + .5 + D[d][0] * .501 - cx, fy = s.y[i] + .5 + D[d][1] * .501 - cy, fz = s.z[i] + .5 + D[d][2] * .501 - cz, r = Math.sqrt(fx * fx + fy * fy + fz * fz);
                    double cos = -(fx * D[d][0] + fy * D[d][1] + fz * D[d][2]) / r, limit = Math.max(mat[i].thickness() / 2, 2 * mat[i].turn()), q = 0;
                    if (cos > .01) {
                        double share = sight(cx, cy, cz, fx, fy, fz);
                        if (share > 0) {
                            double p = Shock.peak(Math.max(.3, r), kg), im = Shock.impulse(Math.max(.3, r), kg), full = Shock.reflected(p) * cos * cos + p * (1 + cos * cos - 2 * cos);
                            q = needs(full * share, im * share * full / p, mat[i].mass(), limit);
                        }
                    }
                    if (gas[0] > 0 && room.contains(key(ax, ay, az))) q = Math.max(q, needs(gas[0], gas[1], mat[i].mass(), limit));
                    // a pane, a flower, a crown bend within their own block, where no joint is: Break's rule for them
                    Material M = mat[i];
                    boolean alone = M.form() != Material.Form.PLATE && M.form() != Material.Form.FIRM;
                    if (alone && q > (M.form() == Material.Form.PANE ? 32 / 6. * M.bend() * M.thickness() * M.thickness() : M.bend()) * (own < 0 ? strength : own)) { weak.add(i); continue; }
                    if (q > 50) {
                        for (int c = 0; c < 3; c++) s.push[3 * i + c] -= D[d][c] * q / 1000;
                        now[i] = true;
                        any = true;
                    }
                }
            }
            if (!any && weak.isEmpty()) break;
            // a blow is over before the rest of the house has moved: what it does not touch is a firm hold
            for (int i = 0; i < s.n; i++) { s.held[i] = was[i] || !now[i]; asked[i] |= now[i]; }
            s.solve(true);
            if (Solid.trace) { double big = 0, most = 0; int c0 = 0; for (int i = 0; i < s.n; i++) { if (now[i]) c0++; big = Math.max(big, s.left[i]); for (int c = 0; c < 3; c++) most = Math.max(most, Math.abs(s.push[3 * i + c])); } System.out.println("round " + round + " pushed " + c0 + " hardest " + most + " kN, left " + big + " weak " + weak.size() + " stuck " + s.stuck); }
            boolean lost = !weak.isEmpty();
            for (int i : weak) { s.here[i] = false; blown.add(i); }
            for (int i = 0; i < s.n; i++) if (now[i] && s.left[i] > s.shed) { s.here[i] = false; blown.add(i); lost = true; }
            if (!lost) break;
        }
        System.arraycopy(was, 0, s.held, 0, s.n);
        java.util.Arrays.fill(s.push, 0);
        msBlow = (System.nanoTime() - t0) / 1e6;
        return this;
    }

    /** Share of a blow that comes from the charge to a place; a way along the very edge of blocks is shut if one of them stands. */
    private double sight(double cx, double cy, double cz, double fx, double fy, double fz) {
        double r = Math.sqrt(fx * fx + fy * fy + fz * fz);
        int walls = 0;
        boolean in = false;
        int steps = (int) Math.ceil(r / (.05 * fine));
        for (int q = 0; q < steps; q++) {
            double t = (q + .5) / steps, x = cx + fx * t, y = cy + fy * t, z = cz + fz * t, e = 1e-6;
            if (y < 0) return 0;
            boolean rubble = false;
            for (int ax = (int) Math.floor(x - e); ax <= (int) Math.floor(x + e); ax++) for (int ay = (int) Math.floor(y - e); ay <= (int) Math.floor(y + e); ay++) for (int az = (int) Math.floor(z - e); az <= (int) Math.floor(z + e); az++) {
                Integer o = at.get(key(ax, ay, az));
                if (o == null) continue;
                if (s.here[o]) return 0;
                rubble |= blown.contains(o);
            }
            // one wall, however slanted the way through it
            if (rubble && !in) walls++;
            in = rubble;
        }
        return Math.pow(RUBBLE, walls);
    }

    private java.util.Set<Long> room = new java.util.HashSet<>();

    /** Still gas in the room of the charge: pressure Pa and push Pa s; doors, one block wide, are its way out. */
    double[] gas(int x, int y, int z, double kg) {
        room = new java.util.HashSet<>();
        int x0 = 1 << 30, x1 = -x0, y1 = 0, z0 = x0, z1 = -x0;
        for (int i = 0; i < s.n; i++) { x0 = Math.min(x0, s.x[i]); x1 = Math.max(x1, s.x[i]); z0 = Math.min(z0, s.z[i]); z1 = Math.max(z1, s.z[i]); y1 = Math.max(y1, s.y[i]); }
        java.util.ArrayDeque<int[]> q = new java.util.ArrayDeque<>();
        q.add(new int[]{x, y, z});
        room.add(key(x, y, z));
        int out = 0;
        while (!q.isEmpty()) {
            int[] c = q.poll();
            for (int[] d : D) {
                int ax = c[0] + d[0], ay = c[1] + d[1], az = c[2] + d[2];
                if (ay < 0 || full(ax, ay, az) || room.contains(key(ax, ay, az))) continue;
                if (ax <= x0 || ax >= x1 || az <= z0 || az >= z1 || ay >= y1) { out++; continue; }
                if (full(ax + 1, ay, az) && full(ax - 1, ay, az) || full(ax, ay, az + 1) && full(ax, ay, az - 1) || full(ax + 1, ay, az) && full(ax - 1, ay, az)) { out++; continue; }
                room.add(key(ax, ay, az));
                q.add(new int[]{ax, ay, az});
            }
        }
        double v = room.size(), p = .4 * 15e6 * kg / v, area = Math.max(out, .2);
        return new double[]{p, p / 2 * Math.min(.3, 2 * v / (area * 340))};
    }

    int roomSize() { return room.size(); }

    private boolean full(int x, int y, int z) {
        Integer o = at.get(key(x, y, z));
        return o != null && s.here[o];
    }

    /** A steady push on every block by its weight (a shake), or on faces open to one side (wind). */
    Site shake(double gx, double gz) {
        for (int i = 0; i < s.n; i++) { s.push[3 * i] = gx * s.w[i]; s.push[3 * i + 2] = gz * s.w[i]; }
        return this;
    }

    Site wind(int dx, int dz, double pa) {
        for (int i = 0; i < s.n; i++) if (!full(s.x[i] - dx, s.y[i], s.z[i] - dz)) { s.push[3 * i] = dx * pa / 1000 * mat[i].cover(); s.push[3 * i + 2] = dz * pa / 1000 * mat[i].cover(); }
        return this;
    }

    int size() { return s.n; }
    int lost() { return blown.size() + fell.size(); }
    double share() { return 100. * lost() / (s.n - taken.size()); }

    /** Lost blocks in a box. */
    int lostIn(int x0, int y0, int z0, int x1, int y1, int z1) {
        int c = 0;
        for (TreeSet<Integer> t : List.of(blown, fell)) for (int i : t) if (s.x[i] >= x0 && s.x[i] <= x1 && s.y[i] >= y0 && s.y[i] <= y1 && s.z[i] >= z0 && s.z[i] <= z1) c++;
        return c;
    }

    int blocksIn(int x0, int y0, int z0, int x1, int y1, int z1) {
        int c = 0;
        for (int i = 0; i < s.n; i++) if (s.x[i] >= x0 && s.x[i] <= x1 && s.y[i] >= y0 && s.y[i] <= y1 && s.z[i] >= z0 && s.z[i] <= z1) c++;
        return c;
    }

    /** The places lost, for comparing runs. */
    TreeSet<Long> places() {
        TreeSet<Long> t = new TreeSet<>();
        for (int i : blown) t.add(key(s.x[i], s.y[i], s.z[i]));
        for (int i : fell) t.add(key(s.x[i], s.y[i], s.z[i]));
        return t;
    }

    /** Slices of the building: # stands, o fell, * blown, . taken. */
    String slice(char axis, int at0) {
        int x0 = 1 << 30, x1 = -x0, y1 = 0;
        for (int i = 0; i < s.n; i++) { int h = axis == 'x' ? s.z[i] : s.x[i]; x0 = Math.min(x0, h); x1 = Math.max(x1, h); y1 = Math.max(y1, s.y[i]); }
        StringBuilder b = new StringBuilder();
        for (int y = y1; y >= 0; y--) {
            for (int h = x0; h <= x1; h++) {
                Integer i = axis == 'x' ? at.get(key(at0, y, h)) : at.get(key(h, y, at0));
                b.append(i == null ? ' ' : s.here[i] ? '#' : taken.contains(i) ? '.' : blown.contains(i) ? '*' : 'o');
            }
            b.append('\n');
        }
        return b.toString();
    }
}
