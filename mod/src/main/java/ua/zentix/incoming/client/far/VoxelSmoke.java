package ua.zentix.incoming.client.far;

import net.minecraft.client.renderer.LightTexture;
import ua.zentix.incoming.client.fx.layer.FxAtlas;
import ua.zentix.incoming.client.fx.layer.FxQuads;
import ua.zentix.incoming.client.render.FarDraw;

import java.util.Arrays;

/**
 * Prototype (strike-smoke review, alternative "voxel"): the frame's planned smoke and dust puffs drawn as translucent
 * cubes on the world's block grid instead of baked billboards. Each puff is the Gaussian of its matter (σ from its quad
 * half-size); its density is deposited into a sparse grid of cubes whose edge is a power of two (0.25–8 m), chosen
 * from the puff's distance (a cube about {@link #CUBE_PX} pixels); a cube's opacity is 1 − e^(−ρs) across it. A cube shows its camera-facing faces, shaded as vanilla shades block
 * faces (top 1, north/south 0.8, east/west 0.6, bottom 0.5) plus the sun through the cubes between it and the sun.
 * Cost is capped: the frame's puffs are kept and deposited at draw; when their cubes exceed {@link #CAP} the whole
 * frame takes cubes twice as large (one size per distance for every cloud: a size chosen per puff would mix grids inside a
 * cloud, and faces of one grid then show through the other as thin slabs).
 * On by default on this prototype branch (the laptop rig films its jar); {@code INCOMING_VOXEL=0} draws the baked puffs
 * (prototype only, not a setting).
 */
public final class VoxelSmoke {
    static volatile boolean ON = !"0".equals(System.getenv("INCOMING_VOXEL"));
    /** Target cube edge on screen, pixels. */
    static volatile double CUBE_PX = numberEnv("INCOMING_VOXEL_PX", 12);
    /** Puff σ per quad half-size (the baked frame's edge at ~3.7σ reaches 0.88 of the half-size). */
    static volatile double SIGMA = numberEnv("INCOMING_VOXEL_SIGMA", 0.24);
    /** presentation: cube opacity in this many steps (0 — continuous), as a pixel sprite's few alpha levels. */
    static volatile double STEPS = numberEnv("INCOMING_VOXEL_STEPS", 0);
    /** As vanilla culls faces between translucent blocks of one kind: a face only where the cube in front is thin (1 — on). */
    static volatile double HULL = numberEnv("INCOMING_VOXEL_HULL", 1);
    /** Deposit reach in σ; the Gaussian is lowered to zero there (no pop at the cut). */
    static final double REACH = 2.6;
    /** Hard cost cap: cubes a frame. */
    static volatile int CAP = (int) numberEnv("INCOMING_VOXEL_CAP", 16000);
    static final int MIN_LEVEL = -2, MAX_LEVEL = 5;

    /** Devtest switch ({@code dw voxel=1}, {@code voxelpx}, {@code voxelsigma}, {@code voxelsteps}, {@code voxelhull}): false — not a voxel key. */
    public static boolean set(String key, double value) {
        switch (key) {
            case "voxel" -> ON = value != 0;
            case "voxelpx" -> CUBE_PX = value;
            case "voxelsigma" -> SIGMA = value;
            case "voxelsteps" -> STEPS = value;
            case "voxelhull" -> HULL = value;
            default -> {
                return false;
            }
        }
        return true;
    }

    private static double numberEnv(String key, double fallback) {
        String v = System.getenv(key);
        return v == null ? fallback : Double.parseDouble(v);
    }

    private int size = 1 << 16;
    private long[] keys = new long[size];
    private int[] slot = new int[size];
    private int n;
    private double[] rho = new double[4096], r = new double[4096], g = new double[4096], b = new double[4096];
    private long[] cellKey = new long[4096];
    private int lodBias, refused;
    /** The frame's puffs: x, y, z from the eye, σh, σv, r, g, b, a, lying (1/0). */
    private static final int P = 10;
    private double[] puffs = new double[P * 1024];
    private int puffCount;
    private double ex, ey, ez, far, pixel;
    private FarView view;
    /** Cubes and faces of the last frame, refused deposits. */
    int lastCubes, lastFaces, lastRefused, lastBias;
    /** Deposit time of the last frame, ms. */
    double lastDepositMs;

    void begin(FarView view) {
        this.view = view;
        ex = view.camera().x;
        ey = view.camera().y;
        ez = view.camera().z;
        far = view.far();
        pixel = view.pixel();
        puffCount = 0;
    }

    private static long key(int level, int x, int y, int z) {
        // 21 bits x, 13 bits y, 21 bits z (relative to a 2^20 offset), 3 bits level, +1 so 0 is empty
        return ((((long) (level - MIN_LEVEL) & 7) << 55) | (((long) (x + (1 << 20)) & 0x1FFFFF) << 34)
                | (((long) (y + (1 << 12)) & 0x1FFF) << 21) | ((long) (z + (1 << 20)) & 0x1FFFFF)) + 1;
    }

    private int find(long k, boolean add) {
        int mask = size - 1, h = (int) (mix(k) & mask);
        while (true) {
            long at = keys[h];
            if (at == k) return slot[h];
            if (at == 0) {
                if (!add) return -1;
                if (n >= CAP) {
                    refused++;
                    return -1;
                }
                if (n * 2 >= size) {
                    grow();
                    return find(k, true);
                }
                if (n == rho.length) {
                    int m = Math.min(CAP, 2 * n);
                    rho = Arrays.copyOf(rho, m);
                    r = Arrays.copyOf(r, m);
                    g = Arrays.copyOf(g, m);
                    b = Arrays.copyOf(b, m);
                    cellKey = Arrays.copyOf(cellKey, m);
                }
                keys[h] = k;
                slot[h] = n;
                cellKey[n] = k;
                rho[n] = r[n] = g[n] = b[n] = 0;
                return n++;
            }
            h = (h + 1) & mask;
        }
    }

    private static long mix(long k) {
        k ^= k >>> 33;
        k *= 0xff51afd7ed558ccdL;
        k ^= k >>> 33;
        return k;
    }

    private void grow() {
        size *= 2;
        keys = new long[size];
        slot = new int[size];
        int mask = size - 1;
        for (int i = 0; i < n; i++) {
            int h = (int) (mix(cellKey[i]) & mask);
            while (keys[h] != 0) h = (h + 1) & mask;
            keys[h] = cellKey[i];
            slot[h] = i;
        }
    }

    /**
     * A puff at (dx, dy, dz) from the eye with Gaussian σh, σv and colour (r, g, b) in sky light, its middle seen at
     * opacity a along a horizontal path (already with air haze).
     */
    void add(double dx, double dy, double dz, double sh, double sv, float cr, float cg, float cb, float a, boolean lying) {
        if (a < 0.002f || sh <= 0 || sv <= 0) return;
        if ((puffCount + 1) * P > puffs.length) puffs = Arrays.copyOf(puffs, puffs.length * 2);
        int o = puffCount++ * P;
        puffs[o] = dx;
        puffs[o + 1] = dy;
        puffs[o + 2] = dz;
        puffs[o + 3] = sh;
        puffs[o + 4] = sv;
        puffs[o + 5] = cr;
        puffs[o + 6] = cg;
        puffs[o + 7] = cb;
        puffs[o + 8] = a;
        puffs[o + 9] = lying ? 1 : 0;
    }

    /** Cube level of a puff at distance d before the frame's cost bias: a cube about {@link #CUBE_PX} pixels. */
    private int level(double d) {
        return (int) Math.ceil(Math.log(Math.max(1e-3, d * pixel * CUBE_PX)) / Math.log(2) - 1e-9);
    }

    /**
     * The frame's puffs into the grid, one cube size per distance for the whole frame: the last frame's bias, one step finer when
     * that grid (about 8 times the cubes) fits under {@link #CAP}, one step coarser at once while the cap refuses cubes.
     */
    private void deposit() {
        if (lodBias > 0 && 8 * n < 0.8 * CAP) lodBias--;
        while (true) {
            if (n > 0) Arrays.fill(keys, 0);
            n = 0;
            refused = 0;
            for (int i = 0; i < puffCount && refused == 0; i++) {
                int o = i * P;
                put(puffs[o], puffs[o + 1], puffs[o + 2], puffs[o + 3], puffs[o + 4], puffs[o + 5], puffs[o + 6], puffs[o + 7], puffs[o + 8], puffs[o + 9] > 0);
            }
            if (refused == 0 || lodBias >= MAX_LEVEL - MIN_LEVEL) return;
            lodBias++;
        }
    }

    /** Peak density of a puff seen at opacity a: a lying puff's opacity is across the layer (vertical), an upright one's across the puff. */
    private static double rho0(double sh, double sv, double a, boolean lying) {
        return -Math.log(1 - Math.min(a, 0.995)) / (Math.sqrt(2 * Math.PI) * (lying ? sv : sh));
    }

    private void put(double dx, double dy, double dz, double sh, double sv, double cr, double cg, double cb, double a, boolean lying) {
        double rho0 = rho0(sh, sv, a, lying);
        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        int level = Math.max(MIN_LEVEL, Math.min(MAX_LEVEL, level(d) + lodBias));
        double s = Math.scalb(1.0, level);
        double wx = ex + dx, wy = ey + dy, wz = ez + dz;
        double rx = REACH * sh, ry = REACH * sv;
        int x0 = (int) Math.floor((wx - rx) / s), x1 = (int) Math.floor((wx + rx) / s);
        int y0 = (int) Math.floor((wy - ry) / s), y1 = (int) Math.floor((wy + ry) / s);
        int z0 = (int) Math.floor((wz - rx) / s), z1 = (int) Math.floor((wz + rx) / s);
        double cut = Math.exp(-0.5 * REACH * REACH), norm = 1 / (1 - cut);
        for (int ix = x0; ix <= x1; ix++) {
            double qx = ((ix + 0.5) * s - wx) / sh;
            for (int iz = z0; iz <= z1; iz++) {
                double qz = ((iz + 0.5) * s - wz) / sh, qh = qx * qx + qz * qz;
                if (qh > REACH * REACH) continue;
                for (int iy = y0; iy <= y1; iy++) {
                    double qy = ((iy + 0.5) * s - wy) / sv, q = qh + qy * qy;
                    if (q >= REACH * REACH) continue;
                    double p = rho0 * (Math.exp(-0.5 * q) - cut) * norm;
                    // below 0.1 % opacity across the cube: not a cube of its own
                    if (p * s < 1e-3) continue;
                    int c = find(key(level, ix, iy, iz), true);
                    if (c < 0) return; // over the cap: the frame retries with larger cubes
                    rho[c] += p;
                    r[c] += p * cr;
                    g[c] += p * cg;
                    b[c] += p * cb;
                }
            }
        }
    }

    /** Where the cube faces go: the layer ({@link #draw}) or a probe. Corners from the eye, colour premultiplied. */
    interface Faces {
        void face(float key, float[] corners, float r, float g, float b, float a, float unfold);
    }

    private final float[] corners = new float[12];

    /** The frame's cubes into the layer. */
    void draw(FxQuads out) {
        FxAtlas.Sprite white = FxAtlas.white();
        // prototype: full resolution (the half pass would soften the cube edges); the particles' part
        FxQuads.Part was = out.part(FxQuads.Part.PARTICLES);
        faces((key, c, fr, fg, fb, a, unfold) -> {
            out.quad(key);
            out.vertex(c[0], c[1], c[2], white.u0(), white.v0(), fr, fg, fb, a, 0, unfold, LightTexture.FULL_BRIGHT, 0);
            out.vertex(c[3], c[4], c[5], white.u1(), white.v0(), fr, fg, fb, a, 0, unfold, LightTexture.FULL_BRIGHT, 0);
            out.vertex(c[6], c[7], c[8], white.u1(), white.v1(), fr, fg, fb, a, 0, unfold, LightTexture.FULL_BRIGHT, 0);
            out.vertex(c[9], c[10], c[11], white.u0(), white.v1(), fr, fg, fb, a, 0, unfold, LightTexture.FULL_BRIGHT, 0);
        });
        out.part(was);
    }

    /** The frame's puffs into cubes, then their faces. */
    void faces(Faces sink) {
        long t0 = System.nanoTime();
        deposit();
        lastDepositMs = (System.nanoTime() - t0) / 1e6;
        int faces = 0;
        FarView.Sun sun = view.sun();
        float sw = sun.w();
        // the sun's step from cube to cube: one cube along its largest component, the others rounded in proportion
        double m = Math.max(Math.abs(sun.x()), Math.max(Math.abs(sun.y()), Math.abs(sun.z())));
        if (m > 0) {
            sunX = (int) Math.round(sun.x() / m);
            sunY = (int) Math.round(sun.y() / m);
            sunZ = (int) Math.round(sun.z() / m);
            sunStep = Math.sqrt(sunX * sunX + sunY * sunY + sunZ * sunZ);
        }
        if (memo.length < 4 * n) memo = new double[4 * Math.max(n, 1024)];
        Arrays.fill(memo, 0, 4 * n, Double.NaN);
        float[] k4 = corners;
        for (int c = 0; c < n; c++) {
            long k = cellKey[c] - 1;
            int level = (int) ((k >>> 55) & 7) + MIN_LEVEL;
            int ix = (int) ((k >>> 34) & 0x1FFFFF) - (1 << 20), iy = (int) ((k >>> 21) & 0x1FFF) - (1 << 12), iz = (int) (k & 0x1FFFFF) - (1 << 20);
            double s = Math.scalb(1.0, level);
            double alpha = 1 - Math.exp(-rho[c] * s);
            if (STEPS > 0) alpha = Math.round(alpha * STEPS) / STEPS;
            if (alpha < 0.008) continue;
            float cr = (float) (r[c] / rho[c]), cg = (float) (g[c] / rho[c]), cb = (float) (b[c] / rho[c]);
            // sun through the cubes toward it, along the sun's direction from cube to cube
            double sunT = 1;
            if (sw > 0) {
                int o = find(key(level, ix + sunX, iy + sunY, iz + sunZ), false);
                sunT = o >= 0 ? Math.exp(-toSun(o)) : 1;
            }
            double cx = (ix + 0.5) * s - ex, cy = (iy + 0.5) * s - ey, cz = (iz + 0.5) * s - ez;
            double dist = Math.sqrt(cx * cx + cy * cy + cz * cz), unfold = FarDraw.fold(dist, far);
            float h = (float) (0.5 * s * unfold);
            float px = (float) (cx * unfold), py = (float) (cy * unfold), pz = (float) (cz * unfold);
            // the faces the eye sees: the side of each axis facing it
            for (int axis = 0; axis < 3; axis++) {
                double toward = axis == 0 ? -cx : axis == 1 ? -cy : -cz;
                if (Math.abs(toward) < 0.5 * s) continue; // the eye inside the cube's slab: no face on this axis
                int sign = toward > 0 ? 1 : -1;
                double nx = axis == 0 ? sign : 0, ny = axis == 1 ? sign : 0, nz = axis == 2 ? sign : 0;
                float a = (float) alpha;
                if (HULL > 0) {
                    // hidden behind a dense neighbour toward the eye: no face (vanilla culls faces between translucent blocks)
                    int o = find(key(level, ix + (int) nx, iy + (int) ny, iz + (int) nz), false);
                    if (o >= 0 && 1 - Math.exp(-rho[o] * s) > 0.02) continue;
                    // the face shows the matter behind it along its axis
                    a = (float) (1 - Math.exp(-behind(c, axis, -sign)));
                    if (STEPS > 0) a = (float) (Math.round(a * STEPS) / STEPS);
                    if (a < 0.008f) continue;
                }
                // presentation: vanilla's block face shade, and the sun on the face through the cubes toward it
                double shade = axis == 1 ? (sign > 0 ? 1.0 : 0.5) : axis == 2 ? 0.8 : 0.6;
                double lit = shade * (1 - 0.45 * sw) + sw * 0.9 * sunT * Math.max(0, nx * sun.x() + ny * sun.y() + nz * sun.z());
                float fr = (float) Math.min(1, cr * lit * a), fg = (float) Math.min(1, cg * lit * a), fb = (float) Math.min(1, cb * lit * a);
                float fx = px + (float) nx * h, fy = py + (float) ny * h, fz = pz + (float) nz * h;
                float key = (float) Math.sqrt(fx * fx + fy * fy + fz * fz);
                // two in-plane axes of the face
                float ux = axis == 0 ? 0 : h, uy = axis == 0 ? h : 0, uz = 0;
                float vx = 0, vy = axis == 2 ? h : 0, vz = axis == 2 ? 0 : h;
                k4[0] = fx - ux - vx; k4[1] = fy - uy - vy; k4[2] = fz - uz - vz;
                k4[3] = fx + ux - vx; k4[4] = fy + uy - vy; k4[5] = fz + uz - vz;
                k4[6] = fx + ux + vx; k4[7] = fy + uy + vy; k4[8] = fz + uz + vz;
                k4[9] = fx - ux + vx; k4[10] = fy - uy + vy; k4[11] = fz - uz + vz;
                sink.face(key, k4, fr, fg, fb, a, (float) unfold);
                faces++;
            }
        }
        lastCubes = n;
        lastFaces = faces;
        lastRefused = refused;
        lastBias = lodBias;
    }

    private int sunX, sunY, sunZ;
    private double sunStep = 1;
    /** Per cube: optical depth from it away from the eye along x, y, z (index 3c + axis), and toward the sun (3n + c). */
    private double[] memo = new double[4096];

    /** Optical depth from cube c through the cubes beyond it along the axis, in direction dir (±1): each cube's once a frame. */
    private double behind(int c, int axis, int dir) {
        double t = memo[3 * c + axis];
        if (!Double.isNaN(t)) return t;
        long k = cellKey[c] - 1;
        int level = (int) ((k >>> 55) & 7) + MIN_LEVEL;
        int ix = (int) ((k >>> 34) & 0x1FFFFF) - (1 << 20), iy = (int) ((k >>> 21) & 0x1FFF) - (1 << 12), iz = (int) (k & 0x1FFFFF) - (1 << 20);
        int o = find(key(level, ix + (axis == 0 ? dir : 0), iy + (axis == 1 ? dir : 0), iz + (axis == 2 ? dir : 0)), false);
        t = rho[c] * Math.scalb(1.0, level) + (o >= 0 ? behind(o, axis, dir) : 0);
        memo[3 * c + axis] = t;
        return t;
    }

    /** Optical depth from cube c (itself included) toward the sun, cube to cube by the sun's step. */
    private double toSun(int c) {
        double t = memo[3 * n + c];
        if (!Double.isNaN(t)) return t;
        long k = cellKey[c] - 1;
        int level = (int) ((k >>> 55) & 7) + MIN_LEVEL;
        int ix = (int) ((k >>> 34) & 0x1FFFFF) - (1 << 20), iy = (int) ((k >>> 21) & 0x1FFF) - (1 << 12), iz = (int) (k & 0x1FFFFF) - (1 << 20);
        int o = find(key(level, ix + sunX, iy + sunY, iz + sunZ), false);
        t = rho[c] * Math.scalb(1.0, level) * sunStep + (o >= 0 ? toSun(o) : 0);
        memo[3 * n + c] = t;
        return t;
    }

    String describe() {
        return String.format(java.util.Locale.ROOT, "voxel cubes %d faces %d refused %d lod+%d deposit %.2f ms", lastCubes, lastFaces, lastRefused, lastBias, lastDepositMs);
    }
}
