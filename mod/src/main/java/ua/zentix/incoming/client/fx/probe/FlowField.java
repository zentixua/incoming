package ua.zentix.incoming.client.fx.probe;

/**
 * The one flow that moves a strike's cloud matter while its thermal rises ({@code docs/design/smoke-probe-p2/one-flow.md}):
 * a buoyant thermal as Hill's spherical vortex (Lamb, Hydrodynamics §165) of radius a rising at U, growing self-similarly
 * inside (u = (da/dt / a) r), fed at its rear by entrainment (Morton, Taylor and Turner 1956: d(a^3)/dt = 3 alpha a^2 U, the
 * inflow placed on the rear hemisphere as in dry thermals, Lecoanet and Jeevanjee 2019), and the column of air the ring
 * draws up beneath it ({@code MushroomModel.STEM_INFLOW} of its rise) with the floor's inflow feeding that column. The cap
 * and the stem are where this flow puts the matter. Velocities in m/s at a point relative to the thermal's centre;
 * Minecraft-free, a pure function of its inputs.
 */
public final class FlowField {
    private FlowField() {}

    /** Floats per thermal state: centre (relative to the blast point), radius, rise speed, radius growth, drift x and z. */
    public static final int FIELDS = 8;
    public static final int CX = 0, CY = 1, CZ = 2, A = 3, U = 4, ADOT = 5, VX = 6, VZ = 7;
    /** The ring's updraft under it, share of its rise ({@code MushroomModel.STEM_INFLOW}). */
    public static final double STEM_INFLOW = 0.3;
    /**
     * The updraft column's sigma at the floor and under the ring, shares of the thermal's sigma (a / sqrt 5): the young cloud's
     * stem widths ({@code CloudModel.STEM_FOOT}, {@code STEM_WIDTH}: DIRT-I fixed cameras).
     */
    public static final double FOOT = 0.45, TOP = 0.9;
    /** The floor's inflow into the column: its depth in column sigmas and its reach in column sigmas (est.). */
    static final double FEED_DEPTH = 1, FEED_REACH = 6;
    /**
     * Share of the ideal flow's rise kept on the rear axis behind the sphere: a buoyant thermal is no solid ball, its
     * turbulent wake lags it (ideal flow dragged the whole rear stagnation region, so every dust under the ball rose into
     * the cap and no stem stayed). The share goes from 1 at the equator to this behind by cos^2 (est.).
     */
    public static final double WAKE = 0.3;
    /** Depth of the layer over the floor where rise fades to nothing, in sphere radii (est.). */
    public static final double FLOOR_LAYER = 0.25;

    /**
     * Velocity at (x, y, z) relative to the blast point, with the floor at {@code floorRel}, of thermal {@code th}
     * ({@link #FIELDS}), into {@code out} (x, y, z), excluding the drift.
     */
    public static void velocity(double x, double y, double z, double[] th, double floorRel, double[] out) {
        double a = Math.max(th[A], 0.5), u = th[U], adot = th[ADOT];
        double rx = x - th[CX], ry = y - th[CY], rz = z - th[CZ];
        double rho2 = rx * rx + rz * rz, r2 = rho2 + ry * ry, r = Math.sqrt(r2), a2 = a * a;
        double vx, vy, vz;
        if (r < a) {
            // Hill's vortex in the lab frame: (3U/2)(1 - (2 rho^2 + z^2)/a^2) + U along the axis, (3U/2a^2) rho z across; plus
            // self-similar growth
            double k = 1.5 * u / a2;
            vy = 1.5 * u * (1 - (2 * rho2 + ry * ry) / a2) + u + adot / a * ry;
            vx = k * rx * ry + adot / a * rx;
            vz = k * rz * ry + adot / a * rz;
            // the rear entrainment carries on inward, fading to the centre: the ideal vortex's rear pole moves with its
            // boundary, so matter the column brought up sat on it as one lump under the cap and never entered (est.)
            if (ry < 0 && r > 1e-6) {
                double in = 2 * adot * (-ry / r) * (r / a);
                vx -= in * rx / r;
                vy -= in * ry / r;
                vz -= in * rz / r;
            }
        } else {
            // potential flow around the rising sphere (its far field vanishes), plus the rear entrainment: inflow 2 da/dt (a/r)^2
            // |cos| over the rear hemisphere (its integral is the sphere's growth 4 pi a^2 da/dt)
            double a3 = a2 * a, r5 = r2 * r2 * r;
            // (lab frame: the vortex frame's -U(1 - a^3/r^3) - (3U/2) a^3 rho^2/r^5 plus U)
            vy = u * a3 / (r2 * r) - 1.5 * u * a3 * rho2 / r5;
            double k = 1.5 * u * a3 * ry / r5;
            vx = k * rx;
            vz = k * rz;
            double cos = ry / r;
            if (cos < 0) {
                double keep = 1 - (1 - WAKE) * cos * cos;
                vx *= keep;
                vy *= keep;
                vz *= keep;
                double in = -2 * adot * a2 / r2 * cos;
                vx -= in * rx / r;
                vy -= in * ry / r;
                vz -= in * rz / r;
            }
        }
        // the ground: no flow through it, so the ideal flow's rise fades to nothing at the floor over a layer a share of the
        // radius deep (without it the ideal flow beside the ball lifted the whole low dust cloud into the cap; est.)
        double bottom = th[CY] - a, h = y - floorRel, span = bottom - floorRel, above = Math.max(h, 0);
        vy *= above / (above + FLOOR_LAYER * a);
        // the column the ring draws up from the floor to its bottom, and the floor's inflow feeding it. The column's rise and
        // the ring's own flow do not add: the faster carries the air, so the rise never slows toward the ring along the
        // axis (a fade of the column under the ring slowed it there and piled the stem's matter into one lump below it)
        if (span > 0 && y < bottom && u > 0) {
            double f = Math.clamp(h / span, 0, 1), sig = Math.max((FOOT + (TOP - FOOT) * f) * a / Math.sqrt(5), 0.5);
            double w = STEM_INFLOW * u, g = Math.exp(-rho2 / (2 * sig * sig));
            vy = Math.max(vy, u * (STEM_INFLOW + (1 - STEM_INFLOW) * f * f) * g);
            double foot = FOOT * a / Math.sqrt(5), rho = Math.sqrt(rho2);
            if (h < 3 * FEED_DEPTH * foot && rho > 1e-6 && rho < FEED_REACH * foot) {
                double in = 0.5 * w * Math.min(1, foot / rho) * Math.exp(-Math.max(h, 0) / (FEED_DEPTH * foot));
                vx -= in * rx / rho;
                vz -= in * rz / rho;
            }
        }
        out[0] = vx;
        out[1] = vy;
        out[2] = vz;
    }
}
