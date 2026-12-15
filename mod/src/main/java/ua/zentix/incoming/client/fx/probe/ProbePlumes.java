package ua.zentix.incoming.client.fx.probe;

/**
 * Fire plumes as probe matter: the Briggs plume of a burning crater or substation ({@code FireSmoke}, {@code FirePlume}:
 * rise, sigma_y, sigma_z and extinction per metre of path lambda at {@code PlumeShape.KNOTS} knots) laid along its path as
 * puffs of kind {@link PuffLedger#FIRE}, so its smoke is the same matter, bricks, light and billows as the clouds' (one
 * method in a frame: the young cloud's plume row is not drawn while these are, {@link SmokeProbe#keepPlume}).
 * <p>
 * The puffs are derived from the law at each build, never stepped (the plume law already holds the smoke's history: each
 * knot is the source as it was x/u ago): puff j sits on the axis at path x_j, its sigmas the law's there, its extinction
 * lambda(x_j) over the path it stands for. Spacing along the path is {@link #SPACING} of the local sigma_y, so the sum of
 * Gaussians is the plume's smooth line (ripple under a thousandth at a spacing of one sigma). The smoke's edges (a source
 * that began or went out) are the path window {@code from}..{@code to}, soft over the local sigma_y as the row's. Without
 * Minecraft.
 */
public final class ProbePlumes {
    /** Puff spacing along the path over the local sigma_y. */
    static final double SPACING = 0.8;
    /** Most puffs a plume (a 770 m plume of sigma 1-40 m takes about 120). */
    public static final int MOST = 256;

    private ProbePlumes() {}

    /**
     * One plume as the law holds it now: its smoke's origin (the flame tip, world), the wind's unit direction, the knots' path
     * length far, the smoke's path window from..to, and the knots (rise above the origin, sigma_y, sigma_z, lambda per metre).
     */
    public record Plume(long id, double ox, double oy, double oz, double wx, double wz, double far, double from, double to, double[] rise,
                        double[] sy, double[] sz, double[] lambda) {}

    /** Knot value of {@code v} at path x (interpolated in sqrt(x / far), as {@code PlumeShape}'s knots are placed). */
    static double at(double[] v, double x, double far) {
        int n = v.length;
        double f = Math.sqrt(Math.clamp(x / far, 0, 1)) * (n - 1);
        int k = Math.min((int) Math.floor(f), n - 2);
        double t = f - k;
        return v[k] + (v[k + 1] - v[k]) * t;
    }

    /** The path window's weight at x: soft over sigma at both edges. */
    static double window(double x, double from, double to, double sigma) {
        return Math.clamp((x - from) / sigma + 0.5, 0, 1) * Math.clamp((to - x) / sigma + 0.5, 0, 1);
    }

    /**
     * Writes plume {@code p}'s puffs into {@code out} from row {@code n} ({@link PuffLedger#STRIDE} floats each, world
     * coordinates, {@code heavy} in {@link PuffLedger#HEAVY}, the wind at each puff left to the caller): the new row count.
     */
    public static int write(Plume p, float[] out, int n, int heavy) {
        if (!(p.far() > 0) || !(p.to() > p.from())) return n;
        double x = Math.max(0, p.from() - 2 * at(p.sy(), p.from(), p.far()));
        double end = Math.min(p.far(), p.to() + 2 * at(p.sy(), p.to(), p.far()));
        int made = 0;
        while (x <= end && made < MOST && (n + 1) * PuffLedger.STRIDE <= out.length) {
            double sy = at(p.sy(), x, p.far()), dx = SPACING * sy;
            double e = at(p.lambda(), x, p.far()) * dx * window(x, p.from(), p.to(), sy);
            if (e > 0) {
                int o = n * PuffLedger.STRIDE;
                java.util.Arrays.fill(out, o, o + PuffLedger.STRIDE, 0f);
                out[o + PuffLedger.X] = (float) (p.ox() + p.wx() * x);
                out[o + PuffLedger.Y] = (float) (p.oy() + at(p.rise(), x, p.far()));
                out[o + PuffLedger.Z] = (float) (p.oz() + p.wz() * x);
                out[o + PuffLedger.SH] = (float) sy;
                out[o + PuffLedger.SV] = (float) at(p.sz(), x, p.far());
                out[o + PuffLedger.SOOT] = (float) e;
                out[o + PuffLedger.HEAVY] = heavy;
                // a phase of its own, fixed by its plume and place on the path
                out[o + PuffLedger.NOISE] = (float) ((p.id() * 0x9E3779B97F4A7C15L + Math.round(x)) >>> 40 & 0xFFFF) / 65536f;
                out[o + PuffLedger.KIND] = PuffLedger.FIRE;
                n++;
                made++;
            }
            x += dx;
        }
        return n;
    }

    /** Extinction cross-section the plume's puffs carry (m^2), for tests: lambda over the window. */
    static double total(float[] rows, int from, int to) {
        double s = 0;
        for (int i = from; i < to; i++) s += rows[i * PuffLedger.STRIDE + PuffLedger.SOOT];
        return s;
    }
}
