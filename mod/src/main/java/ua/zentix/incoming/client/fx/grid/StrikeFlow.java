package ua.zentix.incoming.client.fx.grid;

import ua.zentix.incoming.client.fx.probe.Guide;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.ProbeSeeds;

/**
 * One strike's prescribed flow ({@code docs/design/smoke-options.md} section 3, "Flow" and "Entrainment"): the world wind
 * at height, plus the young thermal as a Hill's spherical vortex of the cloud model's radius R(t), rising at its w(t) and
 * drifting with its centre, plus the blast's ground outflow that carries the wave dust as the model's wave dust clumps
 * spread (self-similar: u_r = r/r_g dr_g/dt, r_g their extinction-weighted radius). Mixing: K_t = beta R w inside
 * the thermal, and the air's eddy diffusivity elsewhere. Every input is the cloud model (a function of the strike's
 * shared key points) and the world wind: the same on every client. Minecraft-free.
 */
public final class StrikeFlow implements Flow {
    /** World wind at height: (u_x, u_z), m/s. */
    public interface Wind {
        void at(double y, double[] out);

        Wind CALM = (y, out) -> {
            out[0] = 0;
            out[1] = 0;
        };

        static Wind uniform(double ux, double uz) {
            return (y, out) -> {
                out[0] = ux;
                out[1] = uz;
            };
        }
    }

    /**
     * Entrainment constant of K_t = beta R w (calibrated so the cap's second moment follows the model's growth; see
     * {@code MatterGridGatesTest}). Morton-Taylor-Turner's thermal entrainment alpha ~0.25 with sigma ~ R/2 gives
     * K = alpha R w / 4 (d sigma^2/dt = 2K).
     */
    public static final double BETA = 0.0625;
    /** Growth rates of an old plume's spread, m/s (the #959 ledger's {@code GROW_H}, {@code GROW_V}): K = rate x scale. */
    public static final double GROW_H = 0.5, GROW_V = 0.15;
    /** Matter scale of a level's cells: the level rule puts a deviation of about four cells in a cell (section 2). */
    public static final double SCALE_CELLS = 4;
    /** Least depth of the outflow layer over the floor, m (est.: the wave dust's lifted layer). */
    public static final double OUTFLOW_DEPTH = 3;

    final CloudModel m;
    final double x0, y0, z0, floor;
    final Wind wind;
    /** The wind among blocks where it is known ({@link ProjectedWind}), else null: the wind law at height. */
    Flow ambient;
    /** The thermal stops at the end of the model's rise; after it only the wind moves the matter. */
    final double riseEnd;
    final boolean thermal;

    /** Spacing of the wave dust radius table, s; the table spans the guided phase. */
    static final double TABLE = 0.1;
    /** Wave dust clumps' extinction-weighted horizontal radius and their mean vertical deviation, every {@link #TABLE} s. */
    final double[] groundR, groundSv;
    /** The cap's extinction-weighted deviation (the matter scale that sets the strike's level), every {@link #TABLE} s. */
    final double[] capSigma;

    public StrikeFlow(CloudModel m, ProbeSeeds.Look look, double x0, double y0, double z0, double floorRel, Wind wind) {
        this.m = m;
        this.x0 = x0;
        this.y0 = y0;
        this.z0 = z0;
        this.floor = y0 + floorRel;
        this.wind = wind;
        this.thermal = m.buoyancy > 0;
        // the last time the thermal still rises (its rise starts from 0 at the blast)
        double end = 0;
        for (double t = 0.5; t <= 600; t += 0.5) if (m.rise(t) > 0.05) end = t + 0.5;
        this.riseEnd = end;
        int n = (int) Math.round(ProbeSeeds.end(m) / TABLE) + 1;
        groundR = new double[n];
        groundSv = new double[n];
        capSigma = new double[n];
        this.look = look;
        this.floorRel = floorRel;
        prepare(0);
    }

    final ProbeSeeds.Look look;
    final double floorRel;
    private final Object[] paths = new Object[2];
    /** Table entries filled so far ({@link #prepare}). */
    private int filled;

    /**
     * Fills the model tables through age t + 1 s (on the caller's thread, before a step reads them in parallel): the
     * wave dust's radius and depth and the cap's deviation from the model's clumps.
     */
    public void prepare(double t) {
        int upTo = (int) Math.min(groundR.length, Math.ceil((t + 1) / TABLE) + 2);
        float lo = CloudModel.SLOT_GROUND * 1024f, hi = CloudModel.SLOT_CRUSHED * 1024f, stem = CloudModel.SLOT_STEM * 1024f;
        for (int i = filled; i < upTo; i++) {
            float[] r = ProbeSeeds.sample(m, i * TABLE, look, floorRel, paths);
            double w = 0, rr = 0, sv = 0, cw = 0, cs = 0;
            for (int o = 0; o < r.length; o += Guide.FIELDS) {
                double e = r[o + Guide.GSOOT] + r[o + Guide.GFINE] + r[o + Guide.GCOARSE];
                if (r[o] < stem) {
                    cw += e;
                    cs += e * Math.sqrt((2 * r[o + Guide.GSH] * r[o + Guide.GSH] + r[o + Guide.GSV] * r[o + Guide.GSV]) / 3);
                }
                if (r[o] < lo || r[o] >= hi) continue;
                w += e;
                rr += e * Math.hypot(r[o + Guide.GX], r[o + Guide.GZ]);
                sv += e * r[o + Guide.GSV];
            }
            groundR[i] = w > 0 ? rr / w : 0;
            groundSv[i] = w > 0 ? sv / w : 0;
            capSigma[i] = cw > 0 ? cs / cw : 0;
        }
        filled = Math.max(filled, upTo);
    }

    /**
     * Whether this strike's own flow (thermal, outflow; not the wind) can reach the box at t: the vortex's potential flow
     * to 4 radii (a^3/r^3 below 1.6 %), the outflow to 4 wave dust radii within 6 layer depths of the floor.
     */
    public boolean reaches(double x0, double y0, double z0, double x1, double y1, double z1, double t) {
        if (thermal && t < riseEnd) {
            double[] v = vortex(t);
            double r = 4 * v[6];
            if (dist(v[0], v[1], v[2], x0, y0, z0, x1, y1, z1) < r) return true;
        }
        double[] g = ground(t);
        if (g[1] > 0) {
            double r = 4 * g[0], depth = Math.max(OUTFLOW_DEPTH, 2 * g[2]);
            if (y0 < floor + 6 * depth && dist(this.x0, y0, this.z0, x0, y0, z0, x1, y1, z1) < r) return true;
        }
        return false;
    }

    private static double dist(double x, double y, double z, double x0, double y0, double z0, double x1, double y1, double z1) {
        double dx = Math.max(Math.max(x0 - x, 0), x - x1), dy = Math.max(Math.max(y0 - y, 0), y - y1), dz = Math.max(Math.max(z0 - z, 0), z - z1);
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /**
     * The matter scale of the strike at t, m: the cap's deviation while guided, then growing at {@link #GROW_H} (the old
     * plume's law); the largest of the ground dust's and the cap's. A function of the model only.
     */
    public double scale(double t) {
        prepare(t);
        int last = capSigma.length - 1;
        double s = 0;
        int upTo = (int) Math.min(last, Math.floor(t / TABLE));
        for (int i = 0; i <= upTo; i++) s = Math.max(s, capSigma[i]);
        if (t > last * TABLE) s += GROW_H * (t - last * TABLE);
        return s;
    }

    /** Wave dust radius at t and its rate, m and m/s (0 past the table or before the dust). */
    double[] ground(double t) {
        double u = t / TABLE;
        int i = (int) Math.floor(u);
        if (i < 0 || i + 1 >= Math.min(filled, groundR.length) || groundR[i] <= 0 || groundR[i + 1] <= 0) return new double[] {0, 0, 0};
        double f = u - i;
        return new double[] {groundR[i] + (groundR[i + 1] - groundR[i]) * f, (groundR[i + 1] - groundR[i]) / TABLE,
                groundSv[i] + (groundSv[i + 1] - groundSv[i]) * f};
    }

    /** Thermal centre and translation at t: x, y, z, vx, w, vz, radius. */
    double[] vortex(double t) {
        double e = 0.05;
        double dx = (m.driftX(t + e) - m.driftX(Math.max(0, t - e))) / (t + e - Math.max(0, t - e));
        double dz = (m.driftZ(t + e) - m.driftZ(Math.max(0, t - e))) / (t + e - Math.max(0, t - e));
        return new double[] {x0 + m.driftX(t), y0 + m.height(t), z0 + m.driftZ(t), dx, m.rise(t), dz, Math.max(m.radius(t), 0.5)};
    }

    private final ThreadLocal<double[]> cache = ThreadLocal.withInitial(() -> new double[8]);

    private double[] vortexCached(double t) {
        double[] c = cache.get();
        if (c[7] != t || c[6] == 0) {
            double[] v = vortex(t);
            System.arraycopy(v, 0, c, 0, 7);
            c[7] = t;
        }
        return c;
    }

    /** Blocks the outflow turns up at ({@link #deflectAt}), else null. */
    MatterGrid.Blocks deflect;

    /**
     * The strike's ground outflow turns up a block face it meets instead of pushing into it: within a block of a solid
     * face the outflow's component into the face becomes upward air of the same speed (a wall jet; the outflow is the
     * blast's own divergent gust, which a mass-consistent projection would reroute through the whole box).
     */
    public StrikeFlow deflectAt(MatterGrid.Blocks blocks) {
        this.deflect = blocks;
        return this;
    }

    /** Sets the wind among blocks ({@link ProjectedWind}) over the wind law. */
    public StrikeFlow among(Flow ambient) {
        this.ambient = ambient;
        return this;
    }

    @Override
    public void velocity(double x, double y, double z, double t, double[] out) {
        double[] w = new double[2];
        if (ambient != null) {
            ambient.velocity(x, y, z, t, out);
            w[0] = out[0];
            w[1] = out[2];
        } else {
            wind.at(y, w);
            out[0] = w[0];
            out[1] = 0;
            out[2] = w[1];
        }
        if (thermal && t < riseEnd) {
            double[] v = vortexCached(t);
            double a = v[6], u = v[4];
            double rx = x - v[0], ry = y - v[1], rz = z - v[2];
            double r2 = rx * rx + ry * ry + rz * rz, a2 = a * a;
            double vr, vz, rho = Math.sqrt(rx * rx + rz * rz);
            if (r2 < a2) {
                // inside, lab frame: the vortex frame's Hill flow plus the translation
                vz = 1.5 * u * (1 - r2 / a2 - rho * rho / a2) + u;
                vr = 1.5 * u * rho * ry / a2;
                out[0] = v[3];
                out[2] = v[5];
            } else {
                double r = Math.sqrt(r2), a3r3 = a2 * a / (r2 * r);
                vz = u * (a3r3 - 1.5 * a3r3 * rho * rho / r2);
                vr = 1.5 * u * a3r3 * rho * ry / r2;
                // the translation's drift fades outward into the wind as the sphere's potential flow does
                out[0] += (v[3] - w[0]) * a3r3;
                out[2] += (v[5] - w[1]) * a3r3;
            }
            out[1] += vz;
            if (rho > 1e-9) {
                out[0] += vr * rx / rho;
                out[2] += vr * rz / rho;
            }
        }
        outflow(x, y, z, t, out);
    }

    /**
     * The ground outflow: radial and self-similar to the wave dust clumps' spread (u_r = r/r_g dr_g/dt out to 2 r_g, then
     * falling as 1/r^2), in a layer over the floor as deep as the clumps (2 sigma_v, at least {@link #OUTFLOW_DEPTH}).
     */
    private void outflow(double x, double y, double z, double t, double[] out) {
        double[] g = ground(t);
        if (!(g[1] > 0)) return;
        double rx = x - x0, rz = z - z0, r = Math.sqrt(rx * rx + rz * rz);
        if (r < 1e-9) return;
        double q = r / g[0], depth = Math.max(OUTFLOW_DEPTH, 2 * g[2]);
        double ur = g[1] * (q < 2 ? q : 8 / (q * q)) * Math.exp(-Math.max(0, y - floor) / depth);
        double ox = ur * rx / r, oz = ur * rz / r;
        if (deflect != null) {
            int bx = (int) Math.floor(x), by = (int) Math.floor(y), bz = (int) Math.floor(z);
            if (ox != 0 && deflect.solid((int) Math.floor(x + Math.signum(ox)), by, bz)) {
                out[1] += Math.abs(ox);
                ox = 0;
            }
            if (oz != 0 && deflect.solid(bx, by, (int) Math.floor(z + Math.signum(oz)))) {
                out[1] += Math.abs(oz);
                oz = 0;
            }
        }
        out[0] += ox;
        out[2] += oz;
    }

    @Override
    public void diffusivity(double x, double y, double z, double t, double cell, double[] out) {
        double scale = SCALE_CELLS * cell;
        out[0] = GROW_H * scale;
        out[1] = GROW_V * scale;
        if (thermal && t < riseEnd) {
            double[] v = vortexCached(t);
            double rx = x - v[0], ry = y - v[1], rz = z - v[2], r = Math.sqrt(rx * rx + ry * ry + rz * rz) / v[6];
            double k = BETA * v[6] * v[4] * (r < 1 ? 1 : r < 1.5 ? 1 - smooth((r - 1) / 0.5) : 0);
            out[0] += k;
            out[1] += k;
        }
        if (ambient instanceof ProjectedWind pw) {
            double kz = pw.zoneK(x, y, z);
            out[0] += kz;
            out[1] += kz;
        }
    }

    private static double smooth(double u) {
        return u * u * (3 - 2 * u);
    }

    @Override
    public double maxSpeed(double t) {
        double[] w = new double[2];
        double s = 0;
        for (double y = floor; y < floor + 2000; y += 50) {
            wind.at(y, w);
            s = Math.max(s, Math.max(Math.abs(w[0]), Math.abs(w[1])));
        }
        if (ambient != null) s = Math.max(s, ambient.maxSpeed(t));
        if (thermal && t < riseEnd) {
            double[] v = vortex(t);
            s += 2.5 * Math.abs(v[4]) + Math.max(Math.abs(v[3]), Math.abs(v[5]));
        }
        double[] g = ground(t), g2 = ground(t + 0.5 * TABLE);
        s += 2 * Math.max(Math.max(g[1], g2[1]), 0);
        return s;
    }

    @Override
    public double maxStrain(double t) {
        double s = ambient != null ? ambient.maxStrain(t) : 0;
        // the Hill vortex: |d u_z / dz| and |d u_r / d r| reach 3 w / a; its outer potential flow less
        if (thermal && t < riseEnd) {
            double[] v = vortex(t);
            s += 3 * Math.abs(v[4]) / v[6];
        }
        // the outflow: u_r = r / r_g dr_g/dt inside 2 r_g (strain dr_g/dt / r_g), falling outside
        double[] g = ground(t), g2 = ground(t + 0.5 * TABLE);
        double a = g[0] > 0 ? Math.max(g[1], 0) / g[0] : 0, b = g2[0] > 0 ? Math.max(g2[1], 0) / g2[0] : 0;
        return s + Math.max(a, b);
    }

    @Override
    public double maxDiffusivity(double t, double cell) {
        double k = GROW_H * SCALE_CELLS * cell;
        if (thermal && t < riseEnd) {
            double[] v = vortex(t);
            k += BETA * v[6] * Math.abs(v[4]);
        }
        if (ambient instanceof ProjectedWind pw) k += pw.kbMax;
        return k;
    }
}
