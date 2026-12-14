package ua.zentix.incoming.client.fx.grid;

/**
 * Mass-consistent wind among blocks ({@code docs/design/smoke-options.md} section 3, "Wind at blocks"; Sherman 1978,
 * QUIC-URB): the world wind on a box of cells, with no flux through solid faces, projected onto a divergence-free field
 * by a pressure-like potential: u = u* - grad phi, with sum over open faces of (phi_n - phi) = c^2 div u* in every open
 * cell, phi = 0 on the box's open sides and top, no flux at solids. Solved by conjugate gradients for a fixed number of
 * iterations from zero, so the field is a deterministic function of the blocks and the wind (shared inputs). Removing
 * only the normal component at walls (slip) leaves a convergent field that piles matter against an upwind wall.
 *
 * <p>Face velocities are stored per axis; {@link #velocity} returns the component of the face the point lies on, which
 * is exactly what the grid's split passes read. Outside the box: the plain wind. Minecraft-free.
 */
public final class ProjectedWind implements Flow {
    /** Conjugate-gradient iterations: fixed (deterministic), enough for a box of ~100 cells across (residual below 1e-4 of the start). */
    public static final int ITERATIONS = 400;

    final double c;
    final int ix0, iy0, iz0, nx, ny, nz;
    final double[] ux, uy, uz;
    final boolean[] solid;
    final StrikeFlow.Wind wind;
    /** The whole prescribed flow among blocks when set ({@link #of}), else only the wind. */
    Flow base;
    /** The last solution's potential: the next solve starts from it (deterministic for the same update times). */
    double[] phi;
    /** Divergence left in the field: max |div u| c over open cells, before and after (m/s). */
    public double divBefore, divAfter;

    public ProjectedWind(double cell, double x0, double y0, double z0, double x1, double y1, double z1, MatterGrid.Blocks blocks, StrikeFlow.Wind wind) {
        this(cell, x0, y0, z0, x1, y1, z1, blocks, wind, false);
    }

    /** With {@code zones}: the local wind solver near blocks ({@link #frontEddies}) before the projection. */
    public ProjectedWind(double cell, double x0, double y0, double z0, double x1, double y1, double z1, MatterGrid.Blocks blocks, StrikeFlow.Wind wind,
                         boolean zones) {
        this.c = cell;
        this.zones = zones;
        this.wind = wind;
        ix0 = (int) Math.floor(x0 / c);
        iy0 = (int) Math.floor(y0 / c);
        iz0 = (int) Math.floor(z0 / c);
        nx = (int) Math.ceil(x1 / c) - ix0;
        ny = (int) Math.ceil(y1 / c) - iy0;
        nz = (int) Math.ceil(z1 / c) - iz0;
        solid = new boolean[nx * ny * nz];
        for (int k = 0; k < nz; k++)
            for (int j = 0; j < ny; j++)
                for (int i = 0; i < nx; i++)
                    solid[id(i, j, k)] = blocks.solid((int) Math.floor((ix0 + i + 0.5) * c), (int) Math.floor((iy0 + j + 0.5) * c),
                            (int) Math.floor((iz0 + k + 0.5) * c));
        ux = new double[(nx + 1) * ny * nz];
        uy = new double[nx * (ny + 1) * nz];
        uz = new double[nx * ny * (nz + 1)];
        phi = new double[nx * ny * nz];
        double[] w = new double[2];
        for (int k = 0; k < nz; k++)
            for (int j = 0; j < ny; j++) {
                wind.at((iy0 + j + 0.5) * c, w);
                for (int i = 0; i <= nx; i++) ux[fx(i, j, k)] = blockedX(i, j, k) ? 0 : w[0];
            }
        for (int k = 0; k <= nz; k++)
            for (int j = 0; j < ny; j++) {
                wind.at((iy0 + j + 0.5) * c, w);
                for (int i = 0; i < nx; i++) uz[fz(i, j, k)] = blockedZ(i, j, k) ? 0 : w[1];
            }
        kb = new double[nx * ny * nz];
        if (zones) frontEddies();
        divBefore = maxDiv();
        project();
        divAfter = maxDiv();
    }

    /**
     * The local wind solver near blocks (QUIC-URB, Pardyjak and Brown): empirical zones in the initial field, then the
     * mass-consistent projection. Röckle (1990) front eddy: in front of every block face the wind meets, an ellipsoid of
     * length Lf = 2W / (1 + 0.8 W/H) and height 0.6 H where the near-ground air flows back toward the wind (the front
     * vortex), and the projection closes it into the rotor that turns matter down the face, upwind and up over the roof
     * instead of holding it against the face. Its turbulence (kb) mixes the pocket at 0.1 u_H min(H, W) (est.). Off with
     * {@code zones} false (the plain projection of #963).
     */
    final boolean zones;
    /** Back-flow at the ground in the front eddy, share of the wind at the block's height (est., after QUIC-URB's front-eddy profile). */
    static final double BACKFLOW = 0.4;
    /** Pocket turbulence: K = this x u_H x min(H, W), m^2/s (est.). */
    static final double POCKET_K = 0.1;
    /** Extra eddy diffusivity of the block zones per cell, m^2/s. */
    final double[] kb;
    double kbMax;

    private void frontEddies() {
        double[] w = new double[2];
        for (int axis = 0; axis < 2; axis++) {
            for (int k = 0; k < nz; k++)
                for (int i = 0; i < nx; i++) {
                    // a column of the block row the wind meets: its height from the ground (the box's bottom row)
                    if (!solid[id(i, 0, k)]) continue;
                    int h = 0;
                    while (h < ny && solid[id(i, h, k)]) h++;
                    double hM = h * c;
                    wind.at((iy0 + 0.5) * c + hM, w);
                    double uH = axis == 0 ? w[0] : w[1];
                    if (Math.abs(uH) < 1e-6 || h >= ny) continue;
                    int dir = uH > 0 ? -1 : 1;
                    // the upwind neighbour column must be open at the ground (a face)
                    int ui = axis == 0 ? i + dir : i, uk = axis == 0 ? k : k + dir;
                    if (ui < 0 || uk < 0 || ui >= nx || uk >= nz || solid[id(ui, 0, uk)]) continue;
                    // crosswind width of the block row at the ground
                    int wl = 0, wr = 0;
                    while (crossSolid(axis, i, k, -(wl + 1))) wl++;
                    while (crossSolid(axis, i, k, wr + 1)) wr++;
                    double wM = (wl + wr + 1) * c;
                    double lf = 2 * wM / (1 + 0.8 * wM / hM), top = 0.6 * hM, kp = POCKET_K * Math.abs(uH) * Math.min(hM, wM);
                    for (int d = 1; d * c - 0.5 * c < lf; d++) {
                        int ci = axis == 0 ? i + dir * d : i, ck = axis == 0 ? k : k + dir * d;
                        if (ci < 0 || ck < 0 || ci >= nx || ck >= nz) break;
                        double dm = (d - 0.5) * c, e = 1 - (dm / lf) * (dm / lf);
                        if (e <= 0) break;
                        double hz = top * Math.sqrt(e);
                        for (int j = 0; j < ny && (j + 0.5) * c < hz; j++) {
                            if (solid[id(ci, j, ck)]) break;
                            double y = (j + 0.5) * c, back = y < 0.5 * hz ? -BACKFLOW * uH * (1 - dm / lf) : 0;
                            // the face of this cell nearer the block carries the back-flow
                            if (axis == 0) {
                                int f = dir < 0 ? ci + 1 : ci;
                                if (!blockedX(f, j, ck)) ux[fx(f, j, ck)] = back;
                            } else {
                                int f = dir < 0 ? ck + 1 : ck;
                                if (!blockedZ(ci, j, f)) uz[fz(ci, j, f)] = back;
                            }
                            kb[id(ci, j, ck)] = Math.max(kb[id(ci, j, ck)], kp);
                            kbMax = Math.max(kbMax, kp);
                        }
                    }
                }
        }
    }

    private boolean crossSolid(int axis, int i, int k, int off) {
        int ci = axis == 0 ? i : i + off, ck = axis == 0 ? k + off : k;
        return ci >= 0 && ck >= 0 && ci < nx && ck < nz && solid[id(ci, 0, ck)];
    }

    /** The block zones' extra eddy diffusivity at a point, m^2/s (0 outside the box). */
    public double zoneK(double x, double y, double z) {
        int i = (int) Math.floor(x / c) - ix0, j = (int) Math.floor(y / c) - iy0, k = (int) Math.floor(z / c) - iz0;
        return i < 0 || j < 0 || k < 0 || i >= nx || j >= ny || k >= nz ? 0 : kb[id(i, j, k)];
    }

    /**
     * Projects the whole flow {@code base} (wind, thermals, outflows) at time t instead of the wind alone: the strike's own
     * flow must not pass walls either. Call {@link #update} on a fixed schedule; between updates the last field holds.
     */
    public ProjectedWind of(Flow base, double t) {
        this.base = base;
        update(t);
        return this;
    }

    /** Re-solves the projection of {@link #base} at time t, starting from the last potential. */
    public void update(double t) {
        double[] v = new double[3];
        for (int k = 0; k < nz; k++)
            for (int j = 0; j < ny; j++)
                for (int i = 0; i <= nx; i++) {
                    base.velocity((ix0 + i) * c, (iy0 + j + 0.5) * c, (iz0 + k + 0.5) * c, t, v);
                    ux[fx(i, j, k)] = blockedX(i, j, k) ? 0 : v[0];
                }
        for (int k = 0; k < nz; k++)
            for (int j = 0; j <= ny; j++)
                for (int i = 0; i < nx; i++) {
                    base.velocity((ix0 + i + 0.5) * c, (iy0 + j) * c, (iz0 + k + 0.5) * c, t, v);
                    uy[fy(i, j, k)] = blockedY(i, j, k) ? 0 : v[1];
                }
        for (int k = 0; k <= nz; k++)
            for (int j = 0; j < ny; j++)
                for (int i = 0; i < nx; i++) {
                    base.velocity((ix0 + i + 0.5) * c, (iy0 + j + 0.5) * c, (iz0 + k) * c, t, v);
                    uz[fz(i, j, k)] = blockedZ(i, j, k) ? 0 : v[2];
                }
        divBefore = maxDiv();
        project();
        divAfter = maxDiv();
        speedMax = strainMax = Double.NaN;
    }

    int id(int i, int j, int k) {
        return i + nx * (j + ny * k);
    }

    int fx(int i, int j, int k) {
        return i + (nx + 1) * (j + ny * k);
    }

    int fy(int i, int j, int k) {
        return i + nx * (j + (ny + 1) * k);
    }

    int fz(int i, int j, int k) {
        return i + nx * (j + ny * k);
    }

    boolean solidAt(int i, int j, int k) {
        if (i < 0 || j < 0 || k < 0 || i >= nx || j >= ny || k >= nz) return j < 0 && j >= -1 && solidBelow(i, k);
        return solid[id(i, j, k)];
    }

    /** Below the box: the floor is solid where the bottom row is (the box starts at the ground). */
    private boolean solidBelow(int i, int k) {
        return i >= 0 && k >= 0 && i < nx && k < nz;
    }

    boolean blockedX(int i, int j, int k) {
        return solidAt(i - 1, j, k) || solidAt(i, j, k);
    }

    boolean blockedY(int i, int j, int k) {
        return solidAt(i, j - 1, k) || solidAt(i, j, k);
    }

    boolean blockedZ(int i, int j, int k) {
        return solidAt(i, j, k - 1) || solidAt(i, j, k);
    }

    private double div(int i, int j, int k) {
        return ux[fx(i + 1, j, k)] - ux[fx(i, j, k)] + uy[fy(i, j + 1, k)] - uy[fy(i, j, k)] + uz[fz(i, j, k + 1)] - uz[fz(i, j, k)];
    }

    private double maxDiv() {
        double m = 0;
        for (int k = 0; k < nz; k++) for (int j = 0; j < ny; j++) for (int i = 0; i < nx; i++) if (!solid[id(i, j, k)]) m = Math.max(m, Math.abs(div(i, j, k)));
        return m;
    }

    /** A x = b with A the negative Laplacian over open cells (open faces only; outer open sides Dirichlet 0). */
    private void apply(double[] x, double[] out) {
        for (int k = 0; k < nz; k++)
            for (int j = 0; j < ny; j++)
                for (int i = 0; i < nx; i++) {
                    int id = id(i, j, k);
                    if (solid[id]) {
                        out[id] = 0;
                        continue;
                    }
                    double s = 0, v = x[id];
                    s += link(i - 1, j, k, v, x, !blockedX(i, j, k));
                    s += link(i + 1, j, k, v, x, !blockedX(i + 1, j, k));
                    s += link(i, j - 1, k, v, x, !blockedY(i, j, k));
                    s += link(i, j + 1, k, v, x, !blockedY(i, j + 1, k));
                    s += link(i, j, k - 1, v, x, !blockedZ(i, j, k));
                    s += link(i, j, k + 1, v, x, !blockedZ(i, j, k + 1));
                    out[id] = s;
                }
    }

    private double link(int i, int j, int k, double v, double[] x, boolean open) {
        if (!open) return 0;
        boolean outside = i < 0 || j < 0 || k < 0 || i >= nx || j >= ny || k >= nz;
        return v - (outside ? 0 : x[id(i, j, k)]);
    }

    private void project() {
        int n = nx * ny * nz;
        double[] b = new double[n], x = phi, r = new double[n], p = new double[n], ap = new double[n];
        // u = u* - (phi_R - phi_L) on open faces, so div u = div u* + (A phi): A phi = -div u*
        for (int k = 0; k < nz; k++) for (int j = 0; j < ny; j++) for (int i = 0; i < nx; i++) if (!solid[id(i, j, k)]) b[id(i, j, k)] = -div(i, j, k);
        // warm start: r = b - A x0
        apply(x, ap);
        for (int q = 0; q < n; q++) r[q] = b[q] - ap[q];
        System.arraycopy(r, 0, p, 0, n);
        double rr = dot(r, r);
        for (int it = 0; it < ITERATIONS && rr > 0; it++) {
            apply(p, ap);
            double pap = dot(p, ap);
            if (pap <= 0) break;
            double a = rr / pap;
            for (int q = 0; q < n; q++) {
                x[q] += a * p[q];
                r[q] -= a * ap[q];
            }
            double rn = dot(r, r);
            for (int q = 0; q < n; q++) p[q] = r[q] + rn / rr * p[q];
            rr = rn;
        }
        // u = u* - grad phi on open faces (phi in units of velocity x cell)
        for (int k = 0; k < nz; k++)
            for (int j = 0; j < ny; j++)
                for (int i = 0; i <= nx; i++)
                    if (!blockedX(i, j, k)) ux[fx(i, j, k)] -= (phi(x, i, j, k) - phi(x, i - 1, j, k));
        for (int k = 0; k < nz; k++)
            for (int j = 0; j <= ny; j++)
                for (int i = 0; i < nx; i++)
                    if (!blockedY(i, j, k)) uy[fy(i, j, k)] -= (phi(x, i, j, k) - phi(x, i, j - 1, k));
        for (int k = 0; k <= nz; k++)
            for (int j = 0; j < ny; j++)
                for (int i = 0; i < nx; i++)
                    if (!blockedZ(i, j, k)) uz[fz(i, j, k)] -= (phi(x, i, j, k) - phi(x, i, j, k - 1));
    }

    private double phi(double[] x, int i, int j, int k) {
        if (i < 0 || j < 0 || k < 0 || i >= nx || j >= ny || k >= nz) return 0;
        return x[id(i, j, k)];
    }

    private static double dot(double[] a, double[] b) {
        double s = 0;
        for (int i = 0; i < a.length; i++) s += a[i] * b[i];
        return s;
    }

    @Override
    public void velocity(double x, double y, double z, double t, double[] out) {
        if (base != null) base.velocity(x, y, z, t, out);
        else {
            double[] w = new double[2];
            wind.at(y, w);
            out[0] = w[0];
            out[1] = 0;
            out[2] = w[1];
        }
        int ci = (int) Math.floor(x / c) - ix0, cj = (int) Math.floor(y / c) - iy0, ck = (int) Math.floor(z / c) - iz0;
        int fi = (int) Math.round(x / c) - ix0, fj = (int) Math.round(y / c) - iy0, fk = (int) Math.round(z / c) - iz0;
        if (fi >= 0 && fi <= nx && cj >= 0 && cj < ny && ck >= 0 && ck < nz) out[0] = ux[fx(fi, cj, ck)];
        if (ci >= 0 && ci < nx && fj >= 0 && fj <= ny && ck >= 0 && ck < nz) out[1] = uy[fy(ci, fj, ck)];
        if (ci >= 0 && ci < nx && cj >= 0 && cj < ny && fk >= 0 && fk <= nz) out[2] = uz[fz(ci, cj, fk)];
    }

    @Override
    public void diffusivity(double x, double y, double z, double t, double cell, double[] out) {
        if (base != null) base.diffusivity(x, y, z, t, cell, out);
        else out[0] = out[1] = 0;
        double kz = zoneK(x, y, z);
        out[0] += kz;
        out[1] += kz;
    }

    @Override
    public double maxSpeed(double t) {
        double m = base != null ? base.maxSpeed(t) : 0;
        if (Double.isNaN(speedMax)) {
            double v0 = 0;
            for (double v : ux) v0 = Math.max(v0, Math.abs(v));
            for (double v : uy) v0 = Math.max(v0, Math.abs(v));
            for (double v : uz) v0 = Math.max(v0, Math.abs(v));
            speedMax = v0;
        }
        return Math.max(m, speedMax);
    }

    /** The solved field's maxima (it never changes after the solve): every step asked for them. */
    private double speedMax = Double.NaN, strainMax = Double.NaN;

    @Override
    public double maxStrain(double t) {
        double m = base != null ? base.maxStrain(t) : 0;
        if (Double.isNaN(strainMax)) {
            double g = 0;
            for (int k = 0; k < nz; k++)
                for (int j = 0; j < ny; j++)
                    for (int i = 0; i < nx; i++) {
                        g = Math.max(g, Math.abs(ux[fx(i + 1, j, k)] - ux[fx(i, j, k)]));
                        g = Math.max(g, Math.abs(uy[fy(i, j + 1, k)] - uy[fy(i, j, k)]));
                        g = Math.max(g, Math.abs(uz[fz(i, j, k + 1)] - uz[fz(i, j, k)]));
                    }
            strainMax = g / c;
        }
        return m + strainMax;
    }

    @Override
    public double maxDiffusivity(double t, double cell) {
        return (base != null ? base.maxDiffusivity(t, cell) : 0) + kbMax;
    }
}
