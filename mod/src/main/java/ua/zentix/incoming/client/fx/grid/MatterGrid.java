package ua.zentix.incoming.client.fx.grid;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * Probe P1 "matter grid" ({@code docs/design/smoke-options.md} section 3): smoke and dust as extinction in world-aligned
 * cells of one size, stored in sparse 16^3 bricks allocated only where matter is, and moved cell to cell by one
 * conservative law. Each fixed step (20 Hz on motion age) is split into CFL sub-steps; each sub-step is three
 * dimensionally split flux-form passes (order alternating per step) whose face flux is MUSCL advection with a van Leer
 * limiter plus eddy diffusion, with Stokes settling per bin on the vertical pass. Solid cells hold nothing and their
 * faces carry no air flux; settling through an upward solid face deposits the matter there. After each step the state
 * is rounded to fp16 stochastically (direction from a hash of cell, step and bin, the same on every client), so slow
 * settling is not lost below fp16 precision and the GPU kernel's storage is mirrored exactly.
 *
 * <p>This is the reference the GL 4.3 compute kernel mirrors, and the probe's density-field gates run on it. A pass
 * reads only the previous pass's state, so the result does not depend on the brick order or thread count.
 * Minecraft-free; blocks come through {@link Blocks}.
 */
public final class MatterGrid implements StrikeSource.Sink {
    /** Cells per brick edge, cells per brick. */
    public static final int B = 16, N = B * B * B;
    /** Bins: soot, fine dust, coarse dust. */
    public static final int SOOT = 0, FINE = 1, COARSE = 2, BINS = 3;
    /** Stokes settling speed per bin, m/s (section 3: soot 0, fine 0.003, coarse 0.30). */
    public static final double[] SETTLE = {0, 0.003, 0.30};
    /** Largest diffusion number (2 K h / c^2) of a sub-step: below 1 keeps the explicit face diffusion positive. */
    public static final double CFL = 0.9;
    /**
     * Largest Courant number of a sub-step. The advective flux is flux-form semi-Lagrangian (Lin and Rood 1996; Leonard,
     * Lock and MacVean 1996): a face passes the whole upwind cells its air crosses in the sub-step plus the MUSCL fraction
     * of the next one, so it stays conservative past Courant 1 and the 20 Hz step needs one or two sub-steps where the
     * Courant-1 scheme needed 7-9 (gate 4). Reads {@link #APRON} cells from each neighbour brick along the pass.
     */
    public static final double COURANT = 3.5;
    /**
     * Largest velocity gradient along a pass's axis times the sub-step: a split pass at Courant past 1 drains a cell whose
     * downstream face moves faster than its upstream one by more than the cell holds (1D divergence), and the clamp
     * would create matter; 0.5 keeps the line's compression and stretching within a factor two per pass.
     */
    public static final double STRAIN = 0.5;
    /** Cells a pass reads beyond its brick along the axis: the swept whole cells, the fraction's cell and its slope. */
    public static final int APRON = (int) Math.ceil(COURANT) + 2;
    /** Cells from a brick face within which matter makes the neighbour brick live for the next pass (matter moves at most this far). */
    static final int MARGIN = (int) Math.ceil(COURANT) + 1;
    /**
     * Smallest stored extinction, 1/m: below it a cell holds either this or nothing, chosen stochastically with the
     * value's share (unbiased), so the diffusion tail ends and empty bricks free themselves. 1e-6/m over 1 km is tau 0.001.
     */
    public static final float FLOOR = 1e-6f;
    /**
     * Bytes the GPU kernel moves per cell and sub-step: three split passes, each reading the RGBA16F state with its
     * apron along the pass axis ({@link #APRON} cells each side of 16) and writing it once.
     */
    public static final double BYTES_PER_CELL_STEP = 3 * (8 * (B + 2.0 * APRON) / B + 8);

    /** Solid blocks (1 m), shared input; cells of other sizes sample the block at their centre. */
    public interface Blocks {
        boolean solid(int x, int y, int z);

        Blocks NONE = (x, y, z) -> false;

        /** Everything below world height {@code floor} (m) is solid: the open-field ground. */
        static Blocks floor(double floor) {
            int f = (int) Math.floor(floor);
            return (x, y, z) -> y < f;
        }
    }

    /** A brick: brick coordinates, state per bin, solid flags (null: no solid cell). */
    static final class Brick {
        final int bx, by, bz;
        float[] q = new float[BINS * N], next = new float[BINS * N];
        final boolean[] solid;
        /** Bits set during a pass: matter within two cells of the low/high face per axis (x lo, x hi, y lo, ...). */
        int edges;
        boolean any;

        Brick(int bx, int by, int bz, boolean[] solid) {
            this.bx = bx;
            this.by = by;
            this.bz = bz;
            this.solid = solid;
        }
    }

    public final double cell;
    final Blocks blocks;
    Flow flow;
    final Map<Long, Brick> bricks = new HashMap<>();
    /** Fixed steps taken: the rounding hash's step input. */
    long steps;
    /** Counters: cell sub-steps (cells in stepped bricks x sub-steps), sub-steps, deposited and floored extinction (m^2), clamped negatives. */
    public long cellSteps, subSteps;
    public double deposited, clamped;
    private long passCells, passes;

    /** Optional open domain (world box x0, y0, z0, x1, y1, z1): no brick outside it, matter crossing its sides leaves. */
    double[] domain;

    /** Limits the grid to a world box with open sides (a scene's window); returns this. */
    public MatterGrid within(double x0, double y0, double z0, double x1, double y1, double z1) {
        domain = new double[] {x0, y0, z0, x1, y1, z1};
        return this;
    }

    private boolean outside(int bx, int by, int bz) {
        if (domain == null) return false;
        double s = B * cell;
        return (bx + 1) * s <= domain[0] || bx * s >= domain[3] || (by + 1) * s <= domain[1] || by * s >= domain[4] || (bz + 1) * s <= domain[2]
                || bz * s >= domain[5];
    }

    /** Drives this grid with {@code f} from the next step (the same law, e.g. a flow projected among blocks). */
    public MatterGrid drive(Flow f) {
        flow = f;
        return this;
    }

    public MatterGrid(double cell, Blocks blocks, Flow flow) {
        this.cell = cell;
        this.blocks = blocks;
        this.flow = flow;
    }

    static long key(int bx, int by, int bz) {
        return ((long) (bx & 0x1FFFFF) << 42) | ((long) (by & 0x1FFFFF) << 21) | (bz & 0x1FFFFF);
    }

    Brick brick(int bx, int by, int bz) {
        return bricks.get(key(bx, by, bz));
    }

    Brick obtain(int bx, int by, int bz) {
        long k = key(bx, by, bz);
        Brick b = bricks.get(k);
        if (b == null) {
            boolean[] solid = null;
            for (int i = 0; i < N; i++) {
                int x = i % B, y = (i / B) % B, z = i / (B * B);
                if (blocks.solid(blockOf(bx * B + x), blockOf(by * B + y), blockOf(bz * B + z))) {
                    if (solid == null) solid = new boolean[N];
                    solid[i] = true;
                }
            }
            b = new Brick(bx, by, bz, solid);
            bricks.put(k, b);
        }
        return b;
    }

    private int blockOf(int cellIndex) {
        return (int) Math.floor((cellIndex + 0.5) * cell);
    }

    public int bricks() {
        return bricks.size();
    }

    /** Cells stored (allocated bricks x 16^3). */
    public long cells() {
        return (long) bricks.size() * N;
    }

    /** Total extinction of bin {@code s} in the grid, m^2. */
    public double total(int s) {
        double v = cell * cell * cell, sum = 0;
        for (Brick b : sorted()) for (int i = 0; i < N; i++) sum += b.q[s * N + i];
        return sum * v;
    }

    /** Extinction of bin {@code s} at the cell containing (x, y, z), 1/m. */
    public double at(int s, double x, double y, double z) {
        int ix = (int) Math.floor(x / cell), iy = (int) Math.floor(y / cell), iz = (int) Math.floor(z / cell);
        Brick b = brick(Math.floorDiv(ix, B), Math.floorDiv(iy, B), Math.floorDiv(iz, B));
        return b == null ? 0 : b.q[s * N + idx(Math.floorMod(ix, B), Math.floorMod(iy, B), Math.floorMod(iz, B))];
    }

    static int idx(int x, int y, int z) {
        return x + B * (y + B * z);
    }

    /**
     * Adds a Gaussian of extinction {@code e[bin]} (m^2) centred at (cx, cy, cz) with deviations sh (x, z) and sv (y),
     * exactly integrated over each cell to 4 sigma; mass that would land in solid cells is put back on the open cells in
     * proportion (no matter is created or lost at blocks).
     */
    @Override
    public void deposit(double cx, double cy, double cz, double sh, double sv, double[] e) {
        double tot = 0;
        for (double v : e) tot += v;
        if (!(tot > 0)) return;
        sh = Math.max(sh, 0.25 * cell);
        sv = Math.max(sv, 0.25 * cell);
        int x0 = (int) Math.floor((cx - 4 * sh) / cell), x1 = (int) Math.floor((cx + 4 * sh) / cell);
        int y0 = (int) Math.floor((cy - 4 * sv) / cell), y1 = (int) Math.floor((cy + 4 * sv) / cell);
        int z0 = (int) Math.floor((cz - 4 * sh) / cell), z1 = (int) Math.floor((cz + 4 * sh) / cell);
        double[] wx = shares(x0, x1, cx, sh), wy = shares(y0, y1, cy, sv), wz = shares(z0, z1, cz, sh);
        double open = 0, all = 0;
        for (int z = z0; z <= z1; z++)
            for (int y = y0; y <= y1; y++)
                for (int x = x0; x <= x1; x++) {
                    double w = wx[x - x0] * wy[y - y0] * wz[z - z0];
                    all += w;
                    if (!blocks.solid(blockOf(x), blockOf(y), blockOf(z))) open += w;
                }
        if (!(open > 0)) return;
        double scale = 1 / (open * cell * cell * cell);
        for (int z = z0; z <= z1; z++)
            for (int y = y0; y <= y1; y++)
                for (int x = x0; x <= x1; x++) {
                    double w = wx[x - x0] * wy[y - y0] * wz[z - z0];
                    if (w < 1e-9 * all || outside(Math.floorDiv(x, B), Math.floorDiv(y, B), Math.floorDiv(z, B))) continue;
                    Brick b = obtain(Math.floorDiv(x, B), Math.floorDiv(y, B), Math.floorDiv(z, B));
                    int i = idx(Math.floorMod(x, B), Math.floorMod(y, B), Math.floorMod(z, B));
                    if (b.solid != null && b.solid[i]) continue;
                    for (int s = 0; s < BINS; s++) b.q[s * N + i] += (float) (e[s] * w * scale);
                    b.any = true;
                    b.edges |= edgeBits(Math.floorMod(x, B), Math.floorMod(y, B), Math.floorMod(z, B));
                }
    }

    private double[] shares(int i0, int i1, double c, double s) {
        double[] w = new double[i1 - i0 + 1];
        for (int i = i0; i <= i1; i++) w[i - i0] = share(i * cell, (i + 1) * cell, c, s);
        return w;
    }

    static double share(double a, double b, double c, double s) {
        double r = 1 / (Math.sqrt(2) * s);
        return 0.5 * (erf((b - c) * r) - erf((a - c) * r));
    }

    /** erf to 1.2e-7 (Numerical Recipes erfc Chebyshev). */
    static double erf(double x) {
        double z = Math.abs(x), t = 1 / (1 + 0.5 * z);
        double r = t * Math.exp(-z * z - 1.26551223 + t * (1.00002368 + t * (0.37409196 + t * (0.09678418 + t * (-0.18628806 + t * (0.27886807
                + t * (-1.13520398 + t * (1.48851587 + t * (-0.82215223 + t * 0.17087277)))))))));
        return x >= 0 ? 1 - r : r - 1;
    }

    /**
     * One fixed step of {@code dt} s ending at motion age {@code t + dt}: as many equal sub-steps as the flow's bounds
     * need for the CFL limit (a function of shared inputs only), then the stochastic fp16 rounding.
     */
    public void step(double t, double dt) {
        int n = subStepsOf(flow, t, dt, cell);
        double h = dt / n;
        for (int i = 0; i < n; i++) subStep(t + i * h, h);
        round();
        steps++;
    }

    /** Sub-steps of a step of {@code dt} s from {@code t} under {@code flow} (shared inputs only: the same on every client). */
    public static int subStepsOf(Flow flow, double t, double dt, double cell) {
        double u = flow.maxSpeed(t + 0.5 * dt), k = flow.maxDiffusivity(t + 0.5 * dt, cell);
        return Math.max(subSteps(u, k, dt, cell), (int) Math.ceil(flow.maxStrain(t + 0.5 * dt) * dt / STRAIN));
    }

    /** Sub-steps of a step: the Courant number within {@link #COURANT} and the diffusion number within {@link #CFL}. */
    public static int subSteps(double u, double k, double dt, double cell) {
        double courant = (u + SETTLE[COARSE]) * dt / cell, diffusion = 2 * k * dt / (cell * cell);
        // the large-Courant flux takes whole cells exactly; within a cell (Courant below 1) advection and diffusion share
        // the positivity bound, as in the Courant-1 scheme: n sub-steps hold min(courant / n, 1) + diffusion / n <= CFL
        int n = Math.max(1, (int) Math.ceil(courant / COURANT));
        while (Math.min(courant / n, 1) + diffusion / n > CFL) n++;
        return n;
    }

    private void subStep(double t, double h) {
        int order = (int) (steps & 1);
        for (int p = 0; p < 3; p++) {
            int axis = order == 0 ? p : 2 - p;
            halo();
            pass(axis, t + 0.5 * h, h);
        }
        subSteps++;
    }

    /** Bricks in key order (a fixed order: sums and allocation never depend on hash iteration). */
    List<Brick> sorted() {
        long[] keys = new long[bricks.size()];
        int i = 0;
        for (long k : bricks.keySet()) keys[i++] = k;
        Arrays.sort(keys);
        List<Brick> out = new ArrayList<>(keys.length);
        for (long k : keys) out.add(bricks.get(k));
        return out;
    }

    /** Allocates the neighbours a pass may move matter into: every brick with matter within two cells of a face. */
    private void halo() {
        List<Brick> list = sorted();
        for (Brick b : list) {
            if (!b.any) continue;
            int e = b.edges;
            int xl = (e & 1) != 0 ? -1 : 0, xh = (e & 2) != 0 ? 1 : 0, yl = (e & 4) != 0 ? -1 : 0, yh = (e & 8) != 0 ? 1 : 0,
                    zl = (e & 16) != 0 ? -1 : 0, zh = (e & 32) != 0 ? 1 : 0;
            for (int dz = zl; dz <= zh; dz++)
                for (int dy = yl; dy <= yh; dy++)
                    for (int dx = xl; dx <= xh; dx++) if ((dx != 0 || dy != 0 || dz != 0) && !outside(b.bx + dx, b.by + dy, b.bz + dz)) obtain(b.bx + dx, b.by + dy, b.bz + dz);
        }
    }

    private static int edgesOf(Brick b) {
        int e = 0;
        for (int s = 0; s < BINS; s++)
            for (int i = 0; i < N; i++) {
                if (b.q[s * N + i] == 0) continue;
                int x = i % B, y = (i / B) % B, z = i / (B * B);
                e |= edgeBits(x, y, z);
            }
        return e;
    }

    static int edgeBits(int x, int y, int z) {
        int e = 0;
        if (x < MARGIN) e |= 1;
        if (x >= B - MARGIN) e |= 2;
        if (y < MARGIN) e |= 4;
        if (y >= B - MARGIN) e |= 8;
        if (z < MARGIN) e |= 16;
        if (z >= B - MARGIN) e |= 32;
        return e;
    }

    /**
     * Whether a brick can hold matter after a pass along {@code axis}: it has matter, or its neighbour along the axis has
     * matter within {@link #MARGIN} cells of the face they share (nothing else can reach it in a split pass).
     */
    private boolean live(Brick b, int axis) {
        if (b.any) return true;
        Brick lo = brick(b.bx - (axis == 0 ? 1 : 0), b.by - (axis == 1 ? 1 : 0), b.bz - (axis == 2 ? 1 : 0));
        Brick hi = brick(b.bx + (axis == 0 ? 1 : 0), b.by + (axis == 1 ? 1 : 0), b.bz + (axis == 2 ? 1 : 0));
        return lo != null && lo.any && (lo.edges & (2 << 2 * axis)) != 0 || hi != null && hi.any && (hi.edges & (1 << 2 * axis)) != 0;
    }

    /** Whether any brick could receive matter this pass (it has matter or a neighbour with matter). */
    private boolean live(Brick b) {
        if (b.any) return true;
        for (int d = 0; d < 6; d++) {
            Brick n = brick(b.bx + (d == 0 ? -1 : d == 1 ? 1 : 0), b.by + (d == 2 ? -1 : d == 3 ? 1 : 0), b.bz + (d == 4 ? -1 : d == 5 ? 1 : 0));
            if (n != null && n.any) return true;
        }
        return false;
    }

    private void pass(int axis, double t, double h) {
        List<Brick> list = sorted();
        boolean[] active = new boolean[list.size()];
        for (int i = 0; i < active.length; i++) active[i] = live(list.get(i), axis);
        double[] dep = new double[list.size()], clamp = new double[list.size()];
        long cellsNow = 0;
        for (boolean a : active) if (a) cellsNow += N;
        // cell sub-steps: the mean of the three passes' stepped cells
        passCells += cellsNow;
        if (++passes % 3 == 0) {
            cellSteps += passCells / 3;
            passCells = 0;
        }
        IntStream.range(0, list.size()).parallel().forEach(i -> {
            Brick b = list.get(i);
            if (!active[i]) {
                System.arraycopy(b.q, 0, b.next, 0, b.q.length);
                return;
            }
            double[] r = passBrick(b, axis, t, h);
            dep[i] = r[0];
            clamp[i] = r[1];
        });
        for (int i = 0; i < list.size(); i++) {
            Brick b = list.get(i);
            float[] tmp = b.q;
            b.q = b.next;
            b.next = tmp;
            deposited += dep[i];
            clamped += clamp[i];
        }
    }

    /** One brick's pass along {@code axis}: returns deposited extinction (m^2) and clamped negative extinction (m^2). */
    private double[] passBrick(Brick b, int axis, double t, double h) {
        Brick lo = brick(b.bx - (axis == 0 ? 1 : 0), b.by - (axis == 1 ? 1 : 0), b.bz - (axis == 2 ? 1 : 0));
        Brick hi = brick(b.bx + (axis == 0 ? 1 : 0), b.by + (axis == 1 ? 1 : 0), b.bz + (axis == 2 ? 1 : 0));
        final int a = APRON, len = B + 2 * a;
        float[] line = new float[len];
        boolean[] sol = new boolean[len];
        double[] u = new double[B + 1], k = new double[B + 1], f = new double[B + 1], vel = new double[3], dif = new double[2];
        double c = cell, vol = c * c * c, dep = 0, clamp = 0, span = B * c;
        Flow flow = this.flow.near(b.bx * span - c, b.by * span - c, b.bz * span - c, (b.bx + 1) * span + c, (b.by + 1) * span + c, (b.bz + 1) * span + c, t);
        int edges = 0;
        boolean any = false;
        for (int a1 = 0; a1 < B; a1++)
            for (int a2 = 0; a2 < B; a2++) {
                // solids along the line (APRON cells from each neighbour; a missing brick is open and empty)
                for (int j = -a; j < B + a; j++) sol[j + a] = solidAt(b, lo, hi, axis, j, a1, a2);
                // face velocities and diffusivities: face f lies between cells f-1 and f
                for (int fc = 0; fc <= B; fc++) {
                    double[] p = facePoint(b, axis, fc, a1, a2);
                    flow.velocity(p[0], p[1], p[2], t, vel);
                    flow.diffusivity(p[0], p[1], p[2], t, c, dif);
                    boolean wall = sol[fc + a - 1] || sol[fc + a];
                    u[fc] = wall ? 0 : vel[axis];
                    k[fc] = wall ? 0 : axis == 1 ? dif[1] : dif[0];
                }
                for (int s = 0; s < BINS; s++) {
                    boolean empty = true;
                    for (int j = -a; j < B + a; j++) {
                        line[j + a] = valueAt(b, lo, hi, axis, s, j, a1, a2);
                        empty &= line[j + a] == 0;
                    }
                    if (empty) {
                        for (int j = 0; j < B; j++) b.next[s * N + cellIndex(axis, j, a1, a2)] = 0;
                        continue;
                    }
                    double vs = axis == 1 ? SETTLE[s] : 0;
                    for (int fc = 0; fc <= B; fc++) f[fc] = faceFlux(line, sol, fc + a, (u[fc] - vs) * h / c, k[fc] * h / (c * c), vs * h / c);
                    for (int j = 0; j < B; j++) {
                        int i = cellIndex(axis, j, a1, a2);
                        if (sol[j + a]) {
                            b.next[s * N + i] = 0;
                            continue;
                        }
                        double v = line[j + a] - (f[j + 1] - f[j]);
                        // settled matter leaving through this cell's lower face into a solid cell is deposited (counted once, here)
                        if (axis == 1 && sol[j + a - 1] && f[j] < 0) dep += -f[j] * vol;
                        if (v < 0) {
                            clamp += -v * vol;
                            v = 0;
                        }
                        b.next[s * N + i] = (float) v;
                        if (v != 0) {
                            any = true;
                            int x = axis == 0 ? j : a1, y = axis == 0 ? a1 : axis == 1 ? j : a2, z = axis == 2 ? j : a2;
                            edges |= edgeBits(x, y, z);
                        }
                    }
                }
            }
        b.any = any;
        b.edges = edges;
        return new double[] {dep, clamp};
    }

    /**
     * Flux through the face between {@code line[r - 1]} and {@code line[r]} (cell units, positive toward r): flux-form
     * semi-Lagrangian advection at Courant number {@code nu} (the whole upwind cells the air crosses, stopping at a solid
     * cell, plus the MUSCL van Leer fraction of the next), minus the diffusion number {@code kd} times the jump. A solid
     * cell on either side passes nothing but settling ({@code vs}, Courant units) onto an upward solid face, which deposits.
     * The GPU kernel ({@code grid/transport.comp}) mirrors this line for line.
     */
    static double faceFlux(float[] line, boolean[] sol, int r, double nu, double kd, double vs) {
        int l = r - 1;
        // the flow's bound sets the sub-steps, so |nu| <= COURANT; the clamp only keeps reads inside the apron
        nu = Math.max(-(APRON - 2), Math.min(APRON - 2, nu));
        if (sol[l] && sol[r]) return 0;
        if (sol[l] || sol[r]) return vs > 0 && sol[l] ? -vs * line[r] : 0;
        double flux = 0;
        if (nu > 0) {
            int n = (int) Math.floor(nu);
            double fr = nu - n;
            int cIdx = l;
            for (int m = 0; m < n; m++, cIdx--) {
                if (sol[cIdx]) {
                    fr = 0;
                    break;
                }
                flux += line[cIdx];
            }
            if (fr > 0 && !sol[cIdx]) {
                double dl = sol[cIdx - 1] ? 0 : line[cIdx] - line[cIdx - 1], dr = sol[cIdx + 1] ? 0 : line[cIdx + 1] - line[cIdx];
                flux += fr * (line[cIdx] + 0.5 * (1 - fr) * vanLeer(dl, dr));
            }
        } else if (nu < 0) {
            int n = (int) Math.floor(-nu);
            double fr = -nu - n;
            int cIdx = r;
            for (int m = 0; m < n; m++, cIdx++) {
                if (sol[cIdx]) {
                    fr = 0;
                    break;
                }
                flux -= line[cIdx];
            }
            if (fr > 0 && !sol[cIdx]) {
                double dl = sol[cIdx - 1] ? 0 : line[cIdx] - line[cIdx - 1], dr = sol[cIdx + 1] ? 0 : line[cIdx + 1] - line[cIdx];
                flux -= fr * (line[cIdx] - 0.5 * (1 - fr) * vanLeer(dl, dr));
            }
        }
        return flux - kd * (line[r] - line[l]);
    }

    static double vanLeer(double a, double b) {
        return a * b > 0 ? 2 * a * b / (a + b) : 0;
    }

    /** Brick-local cell index of position {@code j} along {@code axis} on line (a1, a2): x lines are (y, z), y lines (x, z), z lines (x, y). */
    static int cellIndex(int axis, int j, int a1, int a2) {
        return switch (axis) {
            case 0 -> idx(j, a1, a2);
            case 1 -> idx(a1, j, a2);
            default -> idx(a1, a2, j);
        };
    }

    private double[] facePoint(Brick b, int axis, int fc, int a1, int a2) {
        double c = cell;
        double ox = b.bx * B * c, oy = b.by * B * c, oz = b.bz * B * c;
        return switch (axis) {
            case 0 -> new double[] {ox + fc * c, oy + (a1 + 0.5) * c, oz + (a2 + 0.5) * c};
            case 1 -> new double[] {ox + (a1 + 0.5) * c, oy + fc * c, oz + (a2 + 0.5) * c};
            default -> new double[] {ox + (a1 + 0.5) * c, oy + (a2 + 0.5) * c, oz + fc * c};
        };
    }

    private float valueAt(Brick b, Brick lo, Brick hi, int axis, int s, int j, int a1, int a2) {
        Brick src = j < 0 ? lo : j >= B ? hi : b;
        if (src == null) return 0;
        return src.q[s * N + cellIndex(axis, Math.floorMod(j, B), a1, a2)];
    }

    private boolean solidAt(Brick b, Brick lo, Brick hi, int axis, int j, int a1, int a2) {
        Brick src = j < 0 ? lo : j >= B ? hi : b;
        if (src == null) {
            // a missing neighbour: read the blocks themselves (it may be a wall nobody has allocated yet)
            int bx = b.bx * B, by = b.by * B, bz = b.bz * B;
            int x = axis == 0 ? bx + j : bx + a1, y = axis == 1 ? by + j : by + (axis == 0 ? a1 : a2), z = axis == 2 ? bz + j : bz + a2;
            return blocks.solid(blockOf(x), blockOf(y), blockOf(z));
        }
        return src.solid != null && src.solid[cellIndex(axis, Math.floorMod(j, B), a1, a2)];
    }

    /**
     * Stochastic rounding of every stored value to fp16 (and below {@link #FLOOR} to 0 or the floor), unbiased, with the
     * direction from a hash of the cell's world index, the step and the bin: the same on every client. Frees bricks left
     * with no matter and no matter beside them.
     */
    private void round() {
        List<Brick> list = sorted();
        list.parallelStream().forEach(b -> {
            if (!b.any) return;
            boolean any = false;
            for (int s = 0; s < BINS; s++)
                for (int i = 0; i < N; i++) {
                    float v = b.q[s * N + i];
                    if (v == 0) continue;
                    int x = b.bx * B + i % B, y = b.by * B + (i / B) % B, z = b.bz * B + i / (B * B);
                    double r = unit(x, y, z, steps, s);
                    float out;
                    if (v < FLOOR) out = r < v / FLOOR ? FLOOR : 0;
                    else out = toHalf(v, r);
                    b.q[s * N + i] = out;
                    any |= out != 0;
                }
            b.any = any;
            b.edges = any ? edgesOf(b) : 0;
        });
        List<Long> drop = new ArrayList<>();
        for (Brick b : list) if (!b.any && !live(b)) drop.add(key(b.bx, b.by, b.bz));
        for (long k : drop) bricks.remove(k);
    }

    /** v rounded to one of its two fp16 neighbours, up with probability equal to its position between them. */
    static float toHalf(float v, double r) {
        short h = Float.floatToFloat16(v);
        float near = Float.float16ToFloat(h);
        if (near == v) return v;
        float lo, hi;
        if (near < v) {
            lo = near;
            hi = Float.float16ToFloat((short) (h + 1));
        } else {
            hi = near;
            lo = Float.float16ToFloat((short) (h - 1));
        }
        return r < (v - lo) / (hi - lo) ? hi : lo;
    }

    /** A uniform number in [0, 1) from a cell, step and bin (splitmix64): shared by every client. */
    static double unit(int x, int y, int z, long step, int s) {
        long h = x * 0x9E3779B97F4A7C15L ^ y * 0xC2B2AE3D27D4EB4FL ^ z * 0x165667B19E3779F9L ^ step * 0x27D4EB2F165667C5L ^ s;
        h ^= h >>> 30;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 27;
        h *= 0x94D049BB133111EBL;
        h ^= h >>> 31;
        return (h >>> 11) * 0x1.0p-53;
    }

    /**
     * Orthographic column optical depth along z (summed over bins) on cell columns: {@code out[iy][ix]} for cell indices
     * x0..x0+w-1, y0..y0+h-1. The probe's density-field view (no renderer).
     */
    public double[][] tauAlongZ(int x0, int y0, int w, int hgt) {
        double[][] out = new double[hgt][w];
        for (Brick b : sorted()) {
            if (!b.any) continue;
            for (int i = 0; i < N; i++) {
                int x = b.bx * B + i % B - x0, y = b.by * B + (i / B) % B - y0;
                if (x < 0 || y < 0 || x >= w || y >= hgt) continue;
                double v = b.q[i] + b.q[N + i] + b.q[2 * N + i];
                out[y][x] += v * cell;
            }
        }
        return out;
    }

    /** Copies this grid's state into a grid of cells twice as large (each coarse cell the mean of its eight): conservative. */
    public MatterGrid coarser(Flow flow) {
        MatterGrid g = new MatterGrid(cell * 2, blocks, flow);
        g.steps = steps;
        g.cellSteps = cellSteps;
        g.subSteps = subSteps;
        g.deposited = deposited;
        g.clamped = clamped;
        for (Brick b : sorted()) {
            if (!b.any) continue;
            for (int i = 0; i < N; i++) {
                int x = b.bx * B + i % B, y = b.by * B + (i / B) % B, z = b.bz * B + i / (B * B);
                int cx = Math.floorDiv(x, 2), cy = Math.floorDiv(y, 2), cz = Math.floorDiv(z, 2);
                Brick t = g.obtain(Math.floorDiv(cx, B), Math.floorDiv(cy, B), Math.floorDiv(cz, B));
                int j = idx(Math.floorMod(cx, B), Math.floorMod(cy, B), Math.floorMod(cz, B));
                for (int s = 0; s < BINS; s++) {
                    float v = b.q[s * N + i];
                    if (v == 0) continue;
                    t.q[s * N + j] += v / 8;
                    t.any = true;
                }
            }
        }
        // matter whose coarse cell is solid moves to open cells of the same coarse brick in proportion: kept, not lost
        for (Brick t : g.sorted()) {
            if (t.solid == null || !t.any) continue;
            for (int s = 0; s < BINS; s++) {
                double lost = 0, open = 0;
                for (int i = 0; i < N; i++) {
                    if (t.solid[i]) {
                        lost += t.q[s * N + i];
                        t.q[s * N + i] = 0;
                    } else if (t.q[s * N + i] > 0) open += t.q[s * N + i];
                }
                if (lost > 0 && open > 0) for (int i = 0; i < N; i++) if (!t.solid[i]) t.q[s * N + i] *= (float) (1 + lost / open);
            }
        }
        return g;
    }
}
