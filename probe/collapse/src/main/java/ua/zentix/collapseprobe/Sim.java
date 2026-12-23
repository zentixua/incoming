package ua.zentix.collapseprobe;

import com.github.stephengold.joltjni.*;
import com.github.stephengold.joltjni.enumerate.*;
import java.util.*;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The collapse model of the demo in Java, free of Minecraft: load flows through the bonds between blocks, overloaded
 * bonds break, what lost its support falls as rigid pieces (Jolt), pieces shatter by impact speed and load what is
 * under them, slender or off-balance remains topple, rubble comes to rest in the grid.
 * Input is only "these blocks are gone"; {@link #blast} is the probe's stand-in for the mod's own blast.
 */
public final class Sim {
    public static final int STANDING = 0, BODY = 1, GONE = 2, RUBBLE = 3, SETTLING = 4;
    static final float G = 11.3f, DT = 1 / 60f, CM = 2.4f, MARGIN = 1.7f;
    private static final Mat[] M = Mat.values();
    private static final int[][] N6 = {{1, 0, 0}, {0, 0, 1}, {0, 1, 0}, {-1, 0, 0}, {0, 0, -1}, {0, -1, 0}};

    private static final int[][] EDGES = {{0, 1, 1}, {0, 1, -1}, {1, 1, 0}, {-1, 1, 0}, {1, 0, 1}, {1, 0, -1}};

    public final int nx, ny, nz, n;
    public final int[] px, py, pz, mat;
    public final byte[] st;
    public final int[] grid;
    public float time;
    // world edits since the last drain: cell removed (voxel, x, y, z) and voxel at rest in a cell
    public final List<int[]> removed = new ArrayList<>(), placed = new ArrayList<>();
    /** crumbled blocks for particles: voxel, x, y, z, vx, vy, vz */
    public final List<float[]> crumbs = new ArrayList<>();
    /** places where a piece broke on a blow: x, y, z, strength 0..1 */
    public final List<float[]> dust = new ArrayList<>();
    public final Set<Body> bodies = new LinkedHashSet<>();
    public final List<Settling> settling = new ArrayList<>();
    long nsStructure, nsPhysics, nsBodies;
    private final Random rnd;
    private final float[] str, whole; private final boolean[] fixed;
    // bonds
    private final int m; private final int[] bi, bj, ba; private final float[] bk, cap, capT, dmg; private final boolean[] on;
    private final int[][] nb;
    private final double[] u, imp; private final boolean[] tag;
    private final double[] r, p, ap, dg, gk, z;

    public static final class Body {
        public int id; public int[] v; public float[] o; public float mass, radius, born; int still;
        public final Vector3f pos = new Vector3f(), vel = new Vector3f(), ang = new Vector3f(), lv = new Vector3f(), la = new Vector3f();
        public final Quaternionf rot = new Quaternionf();
        public Object mesh;
        public Vector3f at(int k) { return rot.transform(new Vector3f(o[k * 3], o[k * 3 + 1], o[k * 3 + 2])).add(pos); }
    }
    public static final class Settling { public int v; public Vector3f from; public Quaternionf q; public float t; }

    // Jolt
    private static boolean loaded;
    private final PhysicsSystem ps = new PhysicsSystem(); private final BodyInterface bif;
    private final TempAllocator tmp = new TempAllocatorMalloc(); private final JobSystem jobs;
    private final Map<Integer, Integer> sections = new HashMap<>(); private final Set<Integer> dirty = new HashSet<>();
    private final RVec3 tp = new RVec3(); private final Quat tq = new Quat(); private final Vec3 tl = new Vec3(), ta = new Vec3();

    public static synchronized void load(java.nio.file.Path so) {
        if (loaded) return; loaded = true;
        System.load(so.toString());
        JoltPhysicsObject.startCleaner(); Jolt.registerDefaultAllocator(); Jolt.newFactory(); Jolt.registerTypes();
    }

    public Sim(int nx, int ny, int nz, Map<Integer, Mat> vox, long seed, int threads) {
        this.nx = nx; this.ny = ny; this.nz = nz; n = vox.size(); rnd = new Random(seed);
        px = new int[n]; py = new int[n]; pz = new int[n]; mat = new int[n]; st = new byte[n]; str = new float[n]; fixed = new boolean[n]; whole = new float[n]; Arrays.fill(whole, 1);
        grid = new int[nx * ny * nz]; Arrays.fill(grid, -1);
        int i = 0;
        for (var e : vox.entrySet()) {
            int k = e.getKey(); px[i] = k % nx; pz[i] = k / nx % nz; py[i] = k / nx / nz; mat[i] = e.getValue().ordinal();
            str[i] = .85f + .3f * rnd.nextFloat(); grid[k] = i++;
        }
        int[] a = new int[n * 9], b = new int[n * 9], c = new int[n * 9]; int cnt = 0;
        for (i = 0; i < n; i++) for (int d = 0; d < 3; d++) {
            int j = at(px[i] + N6[d][0], py[i] + N6[d][1], pz[i] + N6[d][2]);
            if (j >= 0) { a[cnt] = i; b[cnt] = j; c[cnt++] = d; }
        }
        // blocks that touch only along an edge hold each other too: Minecraft roofs are stairs of such blocks
        for (i = 0; i < n; i++) for (int[] d : EDGES) {
            int x = px[i], y = py[i], z = pz[i], j = at(x + d[0], y + d[1], z + d[2]); if (j < 0) continue;
            boolean f = d[0] == 0 ? at(x, y + d[1], z) >= 0 || at(x, y, z + d[2]) >= 0 : d[1] == 0 ? at(x + d[0], y, z) >= 0 || at(x, y, z + d[2]) >= 0 : at(x + d[0], y, z) >= 0 || at(x, y + d[1], z) >= 0;
            if (!f) { a[cnt] = i; b[cnt] = j; c[cnt++] = 3; }
        }
        m = cnt; bi = Arrays.copyOf(a, m); bj = Arrays.copyOf(b, m); ba = Arrays.copyOf(c, m);
        bk = new float[m]; cap = new float[m]; capT = new float[m]; dmg = new float[m]; on = new boolean[m]; Arrays.fill(on, true);
        int[] deg = new int[n]; for (int e = 0; e < m; e++) { deg[bi[e]]++; deg[bj[e]]++; }
        nb = new int[n][]; for (i = 0; i < n; i++) { nb[i] = new int[deg[i]]; deg[i] = 0; }
        for (int e = 0; e < m; e++) {
            nb[bi[e]][deg[bi[e]]++] = e; nb[bj[e]][deg[bj[e]]++] = e; Mat A = M[mat[bi[e]]], B = M[mat[bj[e]]];
            bk[e] = ba[e] == 2 ? 2 * A.kv * B.kv / (A.kv + B.kv) : 2 * A.kh * B.kh / (A.kh + B.kh);
        }
        u = new double[n]; imp = new double[n]; tag = new boolean[n]; r = new double[n]; p = new double[n]; ap = new double[n]; dg = new double[n]; gk = new double[n]; z = new double[n];
        // what had no way to the ground before the event is held by its middle, where it hung
        boolean[] seen = new boolean[n]; int[] q0 = new int[n]; int t0 = 0;
        for (i = 0; i < n; i++) if (py[i] == 0) { fixed[i] = seen[i] = true; q0[t0++] = i; }
        flood(q0, 0, t0, seen);
        for (i = 0; i < n; i++) if (!seen[i]) {
            seen[i] = true; q0[0] = i; int t = flood(q0, 0, 1, seen); double X = 0, Y = 0, Z = 0; for (int k = 0; k < t; k++) { X += px[q0[k]]; Y += py[q0[k]]; Z += pz[q0[k]]; }
            int best = i; double bd = 1e18; for (int k = 0; k < t; k++) { int v = q0[k]; double d = Math.pow(px[v] - X / t, 2) + Math.pow(py[v] - Y / t, 2) + Math.pow(pz[v] - Z / t, 2); if (d < bd) { bd = d; best = v; } }
            fixed[best] = true;
        }
        solve(3000);
        for (int e = 0; e < m; e++) {
            double f = bk[e] * (u[bj[e]] - u[bi[e]]); Mat A = M[mat[bi[e]]], B = M[mat[bj[e]]]; float s = Math.min(str[bi[e]], str[bj[e]]);
            if (ba[e] == 2) {
                cap[e] = (float) (Math.min(A.cp, B.cp) * .25 + CM * Math.max(0, f)) * s; capT[e] = (float) (Math.min(A.tn, B.tn) + MARGIN * Math.max(0, -f)) * s;
            } else cap[e] = (float) (Math.min(A.sh, B.sh) + MARGIN * Math.abs(f) * .6) * s;
        }
        var bp = new BroadPhaseLayerInterfaceTable(2, 2); bp.mapObjectToBroadPhaseLayer(0, 0); bp.mapObjectToBroadPhaseLayer(1, 1);
        var pair = new ObjectLayerPairFilterTable(2); pair.enableCollision(1, 1); pair.enableCollision(0, 1);
        keep = new Object[]{bp, pair, new ObjectVsBroadPhaseLayerFilterTable(bp, 2, pair, 2)};
        ps.init(12000, 0, 65536, 32768, bp, (ObjectVsBroadPhaseLayerFilterTable) keep[2], pair); ps.setGravity(0, -G, 0);
        bif = ps.getBodyInterface();
        jobs = threads <= 1 ? new JobSystemSingleThreaded(2048) : new JobSystemThreadPool(2048, 8, threads - 1);
        var g = new BodyCreationSettings(new BoxShape(300f, 1f, 300f), new RVec3(nx / 2., -1, nz / 2.), new Quat(), EMotionType.Static, 0); g.setFriction(.9f);
        bif.createAndAddBody(g, EActivation.DontActivate);
        for (i = 0; i < n; i++) dirty.add(sec(px[i], py[i], pz[i]));
    }
    private final Object[] keep;

    private int id(int x, int y, int z) { return x + nx * (z + nz * y); }
    public boolean in(int x, int y, int z) { return x >= 0 && y >= 0 && z >= 0 && x < nx && y < ny && z < nz; }
    public int at(int x, int y, int z) { return in(x, y, z) ? grid[id(x, y, z)] : -1; }
    private static int fl(float f) { return (int) Math.floor(f); }
    private int sec(int x, int y, int z) { return (x >> 3) | (y >> 3) << 8 | (z >> 3) << 16; }

    // ---- load ----
    private void solve(int it) {
        Arrays.fill(gk, 0); Arrays.fill(dg, 0);
        for (int i = 0; i < n; i++) if (st[i] == 0 && fixed[i]) dg[i] = gk[i] = 3 * M[mat[i]].kv;
        for (int e = 0; e < m; e++) if (on[e]) { dg[bi[e]] += bk[e]; dg[bj[e]] += bk[e]; }
        mul(u, ap); double rz = 0, ff = 0;
        for (int i = 0; i < n; i++) {
            r[i] = z[i] = p[i] = 0;
            if (st[i] != 0 || dg[i] <= 0) { u[i] = 0; continue; }
            double f = M[mat[i]].w + imp[i]; ff += f * f / dg[i]; r[i] = f - ap[i]; z[i] = p[i] = r[i] / dg[i]; rz += r[i] * z[i];
        }
        for (int c = 0; c < it && rz > (it > 1000 ? 1e-6 : 1e-4) * ff; c++) {
            mul(p, ap); double pa = 0; for (int i = 0; i < n; i++) pa += p[i] * ap[i];
            double al = rz / pa, r2 = 0;
            for (int i = 0; i < n; i++) if (dg[i] > 0) { u[i] += al * p[i]; r[i] -= al * ap[i]; z[i] = r[i] / dg[i]; r2 += r[i] * z[i]; }
            double be = r2 / rz; rz = r2; for (int i = 0; i < n; i++) p[i] = z[i] + be * p[i];
        }
    }
    private void mul(double[] x, double[] y) {
        for (int i = 0; i < n; i++) y[i] = gk[i] * x[i];
        for (int e = 0; e < m; e++) if (on[e]) { double f = bk[e] * (x[bi[e]] - x[bj[e]]); y[bi[e]] += f; y[bj[e]] -= f; }
    }
    private void structure(float dt) {
        // nothing broke, no new load and nothing overloaded: the loads are the same as last time
        boolean load = false; for (double d : imp) if (d > 0) { load = true; break; }
        if (!load && !loaded0 && !changed) return;
        changed = false; loaded0 = load; boolean over = false;
        detach(); solve(120);
        List<Integer> crush = new ArrayList<>();
        for (int e = 0; e < m; e++) if (on[e]) {
            double f = bk[e] * (u[bj[e]] - u[bi[e]]), q = ba[e] == 2 ? (f > 0 ? f / cap[e] : -f / capT[e]) : Math.abs(f) / cap[e];
            if (q <= 1) continue; over = true;
            dmg[e] += (float) ((q - 1) * dt * 9 + dt * .8);
            if (dmg[e] > 1) { on[e] = false; if (ba[e] == 2 && f > 0) crush.add(rnd.nextBoolean() ? bi[e] : bj[e]); }
        }
        for (int i : crush) if (st[i] == 0) { free(i); st[i] = GONE; crumb(i, new Vector3f(px[i] + .5f, py[i] + .5f, pz[i] + .5f), 0, 0, 0); }
        Arrays.fill(imp, 0); detach(); changed |= over;
    }
    private boolean changed, loaded0;
    private void detach() {
        boolean[] seen = new boolean[n]; int[] q = new int[n]; int t = 0;
        for (int i = 0; i < n; i++) if (st[i] == 0 && fixed[i]) { seen[i] = true; q[t++] = i; }
        flood(q, 0, t, seen);
        for (int i = 0; i < n; i++) if (st[i] == 0 && !seen[i]) {
            seen[i] = true; q[0] = i; int[] c = Arrays.copyOf(q, flood(q, 0, 1, seen));
            for (int v : c) free(v);
            Vector3f lin = new Vector3f(0, -.2f, 0), ang = new Vector3f((rnd.nextFloat() - .5f) * .04f, 0, (rnd.nextFloat() - .5f) * .04f);
            List<int[]> parts = c.length > 2500 ? voronoi(c, c.length / 1200, v -> centre(v)) : List.of(c);
            for (int[] part : parts) for (int[] g : connected(part, v -> centre(v))) {
                float w = .16f; int low = 1 << 30; for (int v : g) low = Math.min(low, py[v]);
                Vector3f a = ang, l = lin;
                if (topple != null && contains(g, topple.v)) a = new Vector3f(topple.dz * w, 0, -topple.dx * w);
                Vector3f com = com(g, v -> centre(v));
                if (a != ang) l = new Vector3f(topple.dx, 0, topple.dz).mul(w * (com.y - low));
                body(g, v -> centre(v), com, new Quaternionf(), l, a);
            }
        }
        topple = null;
    }
    private static boolean contains(int[] a, int v) { for (int x : a) if (x == v) return true; return false; }
    private int flood(int[] q, int h, int t, boolean[] seen) {
        for (; h < t; h++) for (int e : nb[q[h]]) if (on[e]) {
            int j = bi[e] == q[h] ? bj[e] : bi[e]; if (!seen[j] && st[j] == 0) { seen[j] = true; q[t++] = j; }
        }
        return t;
    }

    // ---- balance: what stands above a level keeps its weight over its own foot and is not too slender ----
    private record Topple(int v, float dx, float dz) {}
    private Topple topple;
    private int[] par;
    private int find(int i) { while (par[i] != i) i = par[i] = par[par[i]]; return i; }
    private void stability() {
        boolean any = false;
        for (int i = 0; i < n; i++) if (st[i] == 0) { if (!tag[i]) for (int e : nb[i]) if (!on[e]) { tag[i] = true; break; } any |= tag[i]; }
        if (!any) return;
        par = new int[n]; double[] w = new double[n], cx = new double[n], cz = new double[n]; boolean[] hit = tag.clone(); int[] top = new int[n];
        List<List<Integer>> lv = new ArrayList<>(); for (int y = 0; y < ny; y++) lv.add(new ArrayList<>());
        for (int i = 0; i < n; i++) if (st[i] == 0) {
            par[i] = i; w[i] = M[mat[i]].w; cx[i] = w[i] * (px[i] + .5); cz[i] = w[i] * (pz[i] + .5); top[i] = py[i]; lv.get(py[i]).add(i);
        }
        for (int y = ny - 1; y >= 1; y--) {
            for (int i : lv.get(y)) for (int e : nb[i]) if (on[e]) {
                int j = bi[e] == i ? bj[e] : bi[e]; if (py[j] < y) continue;
                int a = find(i), b = find(j); if (a == b) continue;
                par[b] = a; w[a] += w[b]; cx[a] += cx[b]; cz[a] += cz[b]; hit[a] |= hit[b]; top[a] = Math.max(top[a], top[b]);
            }
            Map<Integer, List<int[]>> foot = new HashMap<>();
            for (int i : lv.get(y)) for (int e : nb[i]) if (on[e] && ba[e] == 2 && bj[e] == i) {
                int a = find(i); if (hit[a]) foot.computeIfAbsent(a, k -> new ArrayList<>()).add(new int[]{i, e});
            }
            for (var f : foot.entrySet()) {
                int a = f.getKey(); int h = top[a] - y + 1; if (h < 5) continue;
                double X = cx[a] / w[a], Z = cz[a] / w[a], best = 0, bx = 0, bz = 0;
                for (int k = 0; k < 8; k++) {
                    double dx = Math.cos(k * Math.PI / 8), dz = Math.sin(k * Math.PI / 8), lo = 1e9, hi = -1e9;
                    for (int[] c : f.getValue()) { double q = (px[c[0]] + .5) * dx + (pz[c[0]] + .5) * dz; lo = Math.min(lo, q); hi = Math.max(hi, q); }
                    lo -= .5; hi += .5; double c = X * dx + Z * dz, wd = hi - lo;
                    if (c < lo + wd * .08 || c > hi - wd * .08 || h / wd > 6.5) {
                        double q = (c - (lo + hi) / 2) / wd, s = Math.abs(q) * 4 + h / wd / 6.5; int g = q >= 0 ? 1 : -1;
                        if (s > best) { best = s; bx = dx * g; bz = dz * g; }
                    }
                }
                if (best > 0) { for (int[] c : f.getValue()) on[c[1]] = false; changed = true; topple = new Topple(f.getValue().get(0)[0], (float) bx, (float) bz); return; }
            }
        }
    }

    // ---- pieces ----
    private interface Pos { Vector3f of(int v); }
    private Vector3f centre(int v) { return new Vector3f(px[v] + .5f, py[v] + .5f, pz[v] + .5f); }
    private void free(int i) {
        grid[id(px[i], py[i], pz[i])] = -1; dirty.add(sec(px[i], py[i], pz[i])); removed.add(new int[]{i, px[i], py[i], pz[i]});
        for (int e : nb[i]) if (on[e]) { on[e] = false; changed = true; } imp[i] = 0;
    }
    private void crumb(int v, Vector3f p, float x, float y, float z) { crumbs.add(new float[]{v, p.x, p.y, p.z, x, y, z}); }
    private Vector3f com(int[] g, Pos p) {
        Vector3f c = new Vector3f(); float w = 0; for (int v : g) { float k = M[mat[v]].w; c.add(p.of(v).mul(k)); w += k; } return c.div(w);
    }
    private static int ids;
    /** p gives world centres; q is the lattice rotation the piece keeps */
    private Body body(int[] g, Pos p, Vector3f c, Quaternionf q, Vector3f l, Vector3f a) {
        Body b = new Body(); b.id = ++ids; b.v = g; b.o = new float[g.length * 3]; b.born = time; b.pos.set(c); b.rot.set(q); b.vel.set(l); b.ang.set(a);
        Quaternionf inv = new Quaternionf(q).conjugate();
        Map<Long, Integer> cells = new HashMap<>(); Vector3f o0 = null;
        for (int k = 0; k < g.length; k++) {
            Vector3f o = inv.transform(p.of(g[k]).sub(c)); b.o[k * 3] = o.x; b.o[k * 3 + 1] = o.y; b.o[k * 3 + 2] = o.z; b.mass += M[mat[g[k]]].w;
            b.radius = Math.max(b.radius, o.length()); if (o0 == null) o0 = o; st[g[k]] = BODY;
            cells.put(key(Math.round(o.x - o0.x), Math.round(o.y - o0.y), Math.round(o.z - o0.z)), k);
        }
        var bodySettings = new BodyCreationSettings(); float s = g.length > 1 ? .47f : .42f;
        List<float[]> boxes = boxes(cells);
        if (boxes.size() == 1 && g.length == 1) bodySettings.setShape(new BoxShape(s, s, s));
        else {
            var cs = new StaticCompoundShapeSettings();
            for (float[] x : boxes) cs.addShape(x[0] + o0.x, x[1] + o0.y, x[2] + o0.z, new BoxShape(x[3] - .03f, x[4] - .03f, x[5] - .03f));
            if (boxes.size() == 1) { float[] x = boxes.get(0); bodySettings.setShape(new BoxShape(x[3] - .03f, x[4] - .03f, x[5] - .03f)); }
            else bodySettings.setShape(cs.create().get().getPtr());
        }
        bodySettings.setMotionType(EMotionType.Dynamic); bodySettings.setObjectLayer(1); bodySettings.setPosition(new RVec3(c.x, c.y, c.z));
        bodySettings.setRotation(new Quat(q.x, q.y, q.z, q.w)); bodySettings.setLinearVelocity(l.x, l.y, l.z); bodySettings.setAngularVelocity(a.x, a.y, a.z);
        bodySettings.setFriction(.5f); bodySettings.setRestitution(.05f); bodySettings.setLinearDamping(.02f); bodySettings.setAngularDamping(.25f);
        bodySettings.setOverrideMassProperties(EOverrideMassProperties.CalculateInertia); bodySettings.getMassPropertiesOverride().setMass(b.mass);
        b.lv.set(l); b.la.set(a);
        jid.put(b, bif.createAndAddBody(bodySettings, EActivation.Activate)); bodies.add(b); return b;
    }
    private final Map<Body, Integer> jid = new IdentityHashMap<>();
    private void remove(Body b) { int j = jid.remove(b); bif.removeBody(j); bif.destroyBody(j); bodies.remove(b); gone.add(b); }
    public final List<Body> gone = new ArrayList<>();
    private static long key(int x, int y, int z) { return (x + 4096L) << 40 | (y + 4096L) << 20 | (z + 4096L); }
    /** greedy boxes: centre and half extents */
    private static List<float[]> boxes(Map<Long, Integer> cells) {
        List<float[]> out = new ArrayList<>(); TreeSet<Long> left = new TreeSet<>(cells.keySet());
        while (!left.isEmpty()) {
            long k = left.first(); int x = (int) (k >> 40) - 4096, y = (int) (k >> 20 & 0xFFFFF) - 4096, z = (int) (k & 0xFFFFF) - 4096, a = 1, b = 1, c = 1;
            while (all(left, x, y, z + c, 1, 1, 1)) c++;
            while (all(left, x, y + b, z, 1, 1, c)) b++;
            while (all(left, x + a, y, z, 1, b, c)) a++;
            for (int i = 0; i < a; i++) for (int j = 0; j < b; j++) for (int l = 0; l < c; l++) left.remove(key(x + i, y + j, z + l));
            out.add(new float[]{x + (a - 1) / 2f, y + (b - 1) / 2f, z + (c - 1) / 2f, a / 2f, b / 2f, c / 2f});
        }
        return out;
    }
    private static boolean all(Set<Long> s, int x, int y, int z, int a, int b, int c) {
        for (int i = 0; i < a; i++) for (int j = 0; j < b; j++) for (int k = 0; k < c; k++) if (!s.contains(key(x + i, y + j, z + k))) return false;
        return true;
    }
    private List<int[]> voronoi(int[] vs, int k, Pos p) {
        if (k <= 1) return List.of(vs); Vector3f[] s = new Vector3f[k]; for (int i = 0; i < k; i++) s[i] = p.of(vs[rnd.nextInt(vs.length)]);
        List<List<Integer>> g = new ArrayList<>(); for (int i = 0; i < k; i++) g.add(new ArrayList<>());
        for (int v : vs) { Vector3f q = p.of(v); int bi = 0; float bd = 1e9f; for (int i = 0; i < k; i++) { float d = q.distanceSquared(s[i]); if (d < bd) { bd = d; bi = i; } } g.get(bi).add(v); }
        List<int[]> out = new ArrayList<>(); for (var l : g) if (!l.isEmpty()) out.add(l.stream().mapToInt(i -> i).toArray()); return out;
    }
    /** splits by adjacency in the lattice p gives (positions one block apart) */
    private List<int[]> connected(int[] vs, Pos p) {
        if (vs.length == 1) return List.of(vs);
        Map<Long, Integer> mp = new HashMap<>(); Vector3f o = p.of(vs[0]); long[] ks = new long[vs.length];
        for (int i = 0; i < vs.length; i++) { Vector3f q = p.of(vs[i]).sub(o); mp.put(ks[i] = key(Math.round(q.x), Math.round(q.y), Math.round(q.z)), i); }
        boolean[] seen = new boolean[vs.length]; List<int[]> out = new ArrayList<>(); int[] q = new int[vs.length];
        for (int i = 0; i < vs.length; i++) if (!seen[i]) {
            int t = 0; q[t++] = i; seen[i] = true;
            for (int h = 0; h < t; h++) { long k = ks[q[h]]; for (long d : new long[]{1L << 40, -(1L << 40), 1 << 20, -(1 << 20), 1, -1}) { Integer j = mp.get(k + d); if (j != null && !seen[j]) { seen[j] = true; q[t++] = j; } } }
            int[] g = new int[t]; for (int k = 0; k < t; k++) g[k] = vs[q[k]]; out.add(g);
        }
        return out;
    }
    /** velocity of a point of the body, before the last contact */
    private static Vector3f velAt(Body b, Vector3f p) { return new Vector3f(b.la).cross(new Vector3f(p).sub(b.pos)).add(b.lv); }
    private void pieces(Body b, int[] vs, Map<Integer, Vector3f> loc, Map<Integer, Vector3f> wp, int size, float keep, float slow, float jitter) {
        for (int[] g0 : voronoi(vs, Math.round(vs.length / (float) size), v -> new Vector3f(loc.get(v)))) for (int[] g1 : connected(g0, v -> new Vector3f(loc.get(v)))) {
            int c = 0; int[] g = new int[g1.length];
            for (int v : g1) {
                if (rnd.nextFloat() > keep || M[mat[v]] == Mat.GLASS) { st[v] = GONE; crumb(v, wp.get(v), b.vel.x * .5f, b.vel.y * .3f, b.vel.z * .5f); } else g[c++] = v;
            }
            if (c == 0) continue;
            for (int[] h : c == g1.length ? List.of(g1) : connected(Arrays.copyOf(g, c), v -> new Vector3f(loc.get(v)))) {
                Vector3f com = com(h, v -> new Vector3f(wp.get(v)));
                Vector3f l = new Vector3f(b.ang).cross(new Vector3f(com).sub(b.pos)).add(b.vel).mul(slow).add((rnd.nextFloat() - .5f) * jitter, 0, (rnd.nextFloat() - .5f) * jitter);
                body(h, v -> new Vector3f(wp.get(v)), com, b.rot, l, new Vector3f(b.ang).add((rnd.nextFloat() - .5f) * jitter, (rnd.nextFloat() - .5f) * jitter * .7f, (rnd.nextFloat() - .5f) * jitter));
            }
        }
    }
    private void shatter(Body b, int size, float keep) {
        Map<Integer, Vector3f> loc = new HashMap<>(), wp = new HashMap<>();
        for (int k = 0; k < b.v.length; k++) { loc.put(b.v[k], new Vector3f(b.o[k * 3], b.o[k * 3 + 1], b.o[k * 3 + 2])); wp.put(b.v[k], b.at(k)); }
        remove(b); pieces(b, b.v, loc, wp, size, keep, 1, .8f);
    }
    /** a big piece: the struck part shatters as deep as it came in fast, the rest stays one piece */
    private void chip(Body b) {
        Map<Integer, Vector3f> loc = new HashMap<>(), wp = new HashMap<>(); List<float[]> near = new ArrayList<>(); float low = 1e9f; Vector3f lowest = null;
        for (int k = 0; k < b.v.length; k++) {
            Vector3f q = b.at(k); loc.put(b.v[k], new Vector3f(b.o[k * 3], b.o[k * 3 + 1], b.o[k * 3 + 2])); wp.put(b.v[k], q);
            if (q.y < low) { low = q.y; lowest = q; }
            boolean c = q.y < .95f || at(fl(q.x), fl(q.y - .9f), fl(q.z)) >= 0 || at(fl(q.x + .8f), fl(q.y), fl(q.z)) >= 0 || at(fl(q.x - .8f), fl(q.y), fl(q.z)) >= 0
                    || at(fl(q.x), fl(q.y), fl(q.z + .8f)) >= 0 || at(fl(q.x), fl(q.y), fl(q.z - .8f)) >= 0;
            if (c && (q.y < .95f || rnd.nextFloat() < .6f)) near.add(new float[]{q.x, q.y, q.z, Math.max(0, velAt(b, q).length() - 7) * .45f});
        }
        if (near.isEmpty()) near.add(new float[]{lowest.x, lowest.y, lowest.z, 0});
        int[] lo = new int[b.v.length], hi = new int[b.v.length]; int a = 0, c = 0;
        for (int v : b.v) {
            Vector3f q = wp.get(v); float d = 9; for (float[] x : near) d = Math.min(d, q.distance(x[0], x[1], x[2]) - x[3]);
            if (d < 1.3f + rnd.nextFloat() * .9f) lo[a++] = v; else hi[c++] = v;
        }
        remove(b);
        if (c > 0) for (int[] g : connected(Arrays.copyOf(hi, c), v -> new Vector3f(loc.get(v)))) {
            Vector3f com = com(g, v -> new Vector3f(wp.get(v))); Vector3f l = new Vector3f(b.ang).cross(new Vector3f(com).sub(b.pos)).add(b.vel);
            body(g, v -> new Vector3f(wp.get(v)), com, b.rot, l, b.ang);
        }
        if (a > 0) pieces(b, Arrays.copyOf(lo, a), loc, wp, 3, .85f, .6f, 2);
    }
    private void settle(Body b) {
        Integer[] o = new Integer[b.v.length]; Vector3f[] w = new Vector3f[o.length]; for (int k = 0; k < o.length; k++) { o[k] = k; w[k] = b.at(k); }
        Arrays.sort(o, Comparator.comparingDouble(k -> w[k].y)); remove(b);
        for (int k : o) {
            int v = b.v[k], x = fl(w[k].x), z = fl(w[k].z), y = Math.max(0, fl(w[k].y + .25f));
            if (M[mat[v]] == Mat.GLASS) { st[v] = GONE; crumb(v, w[k], 0, 0, 0); continue; }
            if (!in(x, 0, z)) { st[v] = GONE; continue; }
            while (at(x, y, z) >= 0) y++; while (y > 0 && at(x, y - 1, z) < 0) y--;
            for (int s = 0; s < 8; s++) {
                int bx = 0, by = 1 << 30, bz = 0, off = rnd.nextInt(4);
                for (int d = 0; d < 4; d++) {
                    int[] e = N6[new int[]{0, 1, 3, 4}[(d + off) & 3]]; int X = x + e[0], Z = z + e[2], Y = y;
                    if (!in(X, 0, Z) || at(X, Y, Z) >= 0) continue; while (Y > 0 && at(X, Y - 1, Z) < 0) Y--;
                    if (Y < y - 1 && Y < by) { bx = X; by = Y; bz = Z; }
                }
                if (by == 1 << 30) break; x = bx; y = by; z = bz;
            }
            if (y >= ny - 1) { st[v] = GONE; continue; }
            px[v] = x; py[v] = y; pz[v] = z; grid[id(x, y, z)] = v; st[v] = SETTLING; dirty.add(sec(x, y, z));
            var e = new Settling(); e.v = v; e.from = w[k]; e.q = new Quaternionf(b.rot); e.t = time; settling.add(e);
        }
    }

    // ---- blast stand-in: Jarrett B radius for one-brick walls, shadowed by what is in the way ----
    int blast(Scenes.Hit h) {
        double rb = 5.6 * Math.cbrt(h.w()) / Math.pow(1 + Math.pow(3180 / h.w(), 2), 1 / 6.); List<float[]> kill = new ArrayList<>();
        for (int i = 0; i < n; i++) if (st[i] == STANDING || st[i] == RUBBLE) {
            Vector3f d = centre(i).sub(h.x(), h.y(), h.z()); float L = d.length(); if (L > rb * 9) continue;
            double sh = 0; int c = (int) Math.ceil(L * 3), last = -1;
            for (int k = 1; k < c; k++) { float f = k / (float) c; int g = at(fl(h.x() + d.x * f), fl(h.y() + d.y * f), fl(h.z() + d.z * f)); if (g >= 0 && g != i && g != last) { last = g; sh += M[mat[g]].br; } }
            double I = Math.pow(rb / Math.max(L, .7), 1.6) * Math.pow(.62, sh); if (I > M[mat[i]].br * str[i]) kill.add(new float[]{i, (float) I, d.x / L, d.y / L, d.z / L, L});
        }
        open();
        for (float[] k : kill) { int i = (int) k[0]; float sp = Math.min(20, 5 * k[1] / M[mat[i]].w); remove(px[i], py[i], pz[i], k[2] * sp, k[3] * sp + 1.5f, k[4] * sp, k[5] < rb * .38); }
        close(); return kill.size();
    }

    // ---- the calls of contracts.md, in cells of this box; all from the thread that calls step() ----
    int open; private float opened;
    /** an event begins; until it closes nothing loses support, knocked-out pieces already fly */
    public void open() { open++; opened = time; active = true; }
    /** the block is knocked out with a speed in blocks a second; crushed: nothing but crumbs is left of it. False: no such block */
    public boolean remove(int x, int y, int z, float vx, float vy, float vz, boolean crushed) {
        int i = at(x, y, z); if (i < 0 || st[i] != STANDING && st[i] != RUBBLE) return false; Vector3f c = centre(i); free(i); active = true;
        if (M[mat[i]] == Mat.GLASS || crushed || rnd.nextFloat() < .45f) { st[i] = GONE; crumb(i, c, vx, vy, vz); }
        else body(new int[]{i}, q -> new Vector3f(c), c, new Quaternionf(), new Vector3f(vx, vy, vz), new Vector3f(rnd.nextFloat() * 8 - 4, rnd.nextFloat() * 8 - 4, rnd.nextFloat() * 8 - 4));
        return true;
    }
    /** the front has passed: support is solved from the next step on */
    public void close() { if (open > 0) open--; changed = true; }
    /** fire, water: the share of strength left, 0..1, counted from the whole block; 0 = burnt through, gone without a piece */
    public void weakened(int x, int y, int z, float left) {
        int i = at(x, y, z); if (i < 0 || st[i] != STANDING) return; active = true;
        if (left <= 0) { free(i); st[i] = GONE; return; }
        if (left >= whole[i]) return; float k = left / whole[i]; whole[i] = left; changed = true;
        for (int e : nb[i]) { cap[e] *= k; capT[e] *= k; if (!tag[i]) tag[i] = true; }
    }
    public boolean active; private int steps;

    private void colliders() {
        for (int s : dirty) {
            Integer old = sections.remove(s); if (old != null) { bif.removeBody(old); bif.destroyBody(old); }
            int X = (s & 255) << 3, Y = (s >> 8 & 255) << 3, Z = (s >> 16) << 3; Map<Long, Integer> c = new HashMap<>();
            for (int x = 0; x < 8; x++) for (int y = 0; y < 8; y++) for (int z = 0; z < 8; z++) if (at(X + x, Y + y, Z + z) >= 0) c.put(key(x, y, z), 0);
            if (c.isEmpty()) continue;
            var cs = new StaticCompoundShapeSettings(); var bx = boxes(c); var bs = new BodyCreationSettings();
            for (float[] b : bx) cs.addShape(b[0] + .5f, b[1] + .5f, b[2] + .5f, new BoxShape(b[3], b[4], b[5]));
            if (bx.size() == 1) { float[] b = bx.get(0); bs.setShape(new BoxShape(b[3], b[4], b[5])); bs.setPosition(new RVec3(X + b[0] + .5, Y + b[1] + .5, Z + b[2] + .5)); }
            else { bs.setShape(cs.create().get().getPtr()); bs.setPosition(new RVec3(X, Y, Z)); }
            bs.setMotionType(EMotionType.Static); bs.setObjectLayer(0); bs.setFriction(.55f);
            sections.put(s, bif.createAndAddBody(bs, EActivation.DontActivate));
        }
        dirty.clear();
    }

    /** one 1/60 s step */
    public void step() {
        time += DT; if (!active) return; steps++; long a = System.nanoTime();
        if (open > 0 && time - opened > 1) { open = 0; changed = true; System.err.println("collapse: event left open for 20 ticks, closed"); }
        if (open == 0 && steps % 9 == 0) stability();
        if (open == 0 && steps % 3 == 0) structure(.05f);
        if (steps % 6 == 0) for (int i = 0; i < n; i++) if (st[i] == RUBBLE && py[i] > 0 && at(px[i], py[i] - 1, pz[i]) < 0) {
            Vector3f c = centre(i); free(i); body(new int[]{i}, v -> new Vector3f(c), c, new Quaternionf(), new Vector3f(), new Vector3f());
        }
        long b = System.nanoTime(); nsStructure += b - a;
        for (Body q : bodies) { q.lv.set(q.vel); q.la.set(q.ang); }
        colliders(); ps.update(DT, 1, tmp, jobs); long c = System.nanoTime(); nsPhysics += c - b;
        for (Body q : new ArrayList<>(bodies)) {
            int j = jid.get(q); bif.getPositionAndRotation(j, tp, tq); bif.getLinearAndAngularVelocity(j, tl, ta);
            q.pos.set((float) tp.xx(), (float) tp.yy(), (float) tp.zz()); q.rot.set(tq.getX(), tq.getY(), tq.getZ(), tq.getW());
            q.vel.set(tl.getX(), tl.getY(), tl.getZ()); q.ang.set(ta.getX(), ta.getY(), ta.getZ());
            // the blow it took: change of velocity beyond gravity, at the centre and at the rim
            float dv = new Vector3f(q.vel).sub(q.lv).add(0, G * DT, 0).length() + (q.v.length > 120 ? 0 : .5f * q.radius * new Vector3f(q.ang).sub(q.la).length()); int s = q.v.length;
            if (dv > .05f) press(q, dv);
            if (time - q.born > .12f && s > 1 && dv > .6f + .6f / (float) Math.sqrt(s)) {
                for (int k = 0; k < Math.min(12, 1 + s / 12); k++) { Vector3f d = q.at(rnd.nextInt(s)); dust.add(new float[]{d.x, d.y, d.z, Math.min(1, dv / 8)}); }
                if (s > 120) chip(q); else shatter(q, s > 40 ? 14 : s > 8 ? 4 : 1, s > 40 ? .95f : .8f); continue;
            }
            if (s > 120 && time - q.born > .12f && steps % 6 == 0 && crushes(q)) { chip(q); continue; }
            float sp = q.vel.length() + .5f * q.ang.length(); q.still = sp < .6f ? q.still + 1 : Math.max(0, q.still - 1);
            if (q.still > (s > 40 ? 90 : 18) || time - q.born > 5 && sp < 2 && s <= 40) { if (s > 12) shatter(q, 5, .85f); else settle(q); }
        }
        for (var it = settling.iterator(); it.hasNext(); ) { var e = it.next(); if (time - e.t >= .25f) { st[e.v] = RUBBLE; placed.add(new int[]{e.v, px[e.v], py[e.v], pz[e.v]}); it.remove(); } }
        nsBodies += System.nanoTime() - c;
    }
    /** a big piece rests on so few blocks that they cannot carry it: the edge it leans on crumbles and the lean goes on */
    private boolean crushes(Body q) {
        float cap = 0; for (int k = 0; k < q.v.length; k++) { Vector3f p = q.at(k); if (p.y < .75f || at(fl(p.x), fl(p.y - .75f), fl(p.z)) >= 0) cap += M[mat[q.v[k]]].cp * str[q.v[k]]; }
        return cap > 0 && q.mass > cap;
    }
    /** the load of a blow or of resting weight on the standing blocks right under the piece */
    private void press(Body q, float dv) {
        List<Integer> under = new ArrayList<>();
        for (int k = 0; k < q.v.length; k++) { Vector3f p = q.at(k); int j = at(fl(p.x), fl(p.y - .75f), fl(p.z)); if (j >= 0 && st[j] == 0) under.add(j); }
        if (under.isEmpty()) return; double f = Math.min(150, q.mass * dv / (G * DT) * .6 / under.size()); for (int j : under) imp[j] = Math.max(imp[j], f);
    }
    /** frees the native side; the object is dead afterwards */
    public void free() { for (int j : jid.values()) { bif.removeBody(j); bif.destroyBody(j); } jid.clear(); bodies.clear(); for (int j : sections.values()) { bif.removeBody(j); bif.destroyBody(j); } sections.clear(); active = false; }
    public int count(int s) { int c = 0; for (byte b : st) if (b == s) c++; return c; }
}
