package ua.zentix.blast.law;

import ua.zentix.base.api.SiteAir;
import ua.zentix.base.api.Stability;

import java.util.Arrays;

/**
 * Warm cloud as one Morton–Taylor–Turner thermal (Proc. R. Soc. A 234, 1956; equations in Bhamidipati &amp; Woods,
 * JFM 2023 form, eq. 2.1–2.3), without Minecraft: sphere radius R rises at speed W, entraining air through
 * surface at αW (α = {@value Fireball#ALPHA}), accelerates by buoyancy g', and loses buoyancy in stable air
 * (Brunt–Väisälä frequency N): d(R³)/dt = 3α·R²W, d(R³W)/dt = R³g', d(R³g')/dt = −N²·R³W. After apex, cloud stays
 * there, drifting with wind at its altitude; air turbulence (Pasquill–Gifford, Briggs open-country formulas,
 * wind path x = u·t) spreads it from first second ({@link #sigmaH}). One law for blast cloud ({@link Fireball})
 * and smoke puffs. Metres, seconds; heights from starting point (centre starts at half
 * initial radius: ground cloud is a hemisphere).
 */
public final class Thermal {
    /** Rise is independent of wind, humidity and terrain. Reuse the exact RK4 table. */
    private record Key(double buoyancy, double g0, double rMin, double n) {}
    private static final java.util.Map<Key, Rise> RISES = new java.util.LinkedHashMap<>(32, 0.75f, true) {
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<Key, Rise> entry) {
            return size() > 32;
        }
    };
    /** Rise integration step, s. */
    static final double DT = 0.05;
    /** Steps of drift a cloud begins with: six seconds. */
    static final int FIRST = 128;

    public final SiteAir air;
    /** Wind at 10 m, m/s ({@link #after}: asked for each puff twice a frame). */
    private final double wind;
    private final Rise rise;
    /**
     * Drift at {@link #DT} steps, x and z. As long as somebody has asked, like the rise itself: to its top it is thousands of steps, a burning drop is gone in a hundred or two, and the whole tables of all the
     * drops of a town's bursts were 10 MB that every collection found alive and copied.
     */
    private double[] dx, dz;
    /** The air's wind at the centre's height at each of these steps, share of that at 10 m: the power law and the site's logarithms are the dear part of a cloud's place. */
    private double[] blow;
    /** Written after the tables: who reads it finds them so long. */
    private volatile int driftThrough;

    /** Buoyancy of heat heat, J: B = g·Q/(ρ·c_p·T), m⁴/s². */
    public static double buoyancy(double heat) {
        return Fireball.G * heat / (Fireball.RHO * Fireball.CP * Fireball.T_AIR);
    }

    /**
     * Thermal with buoyancy buoyancy (m⁴/s²), starting at g' = g0 (volume B/g0), with radius at least rMin, m:
     * sub-block sphere unresolved, and R = 0 would divide by zero.
     */
    public Thermal(double buoyancy, double g0, double rMin, SiteAir air) {
        this.air = air;
        this.wind = Math.hypot(air.windX(), air.windZ());
        Key key = new Key(buoyancy, g0, rMin, air.n());
        Rise rise;
        synchronized (RISES) { rise = RISES.get(key); }
        if (rise == null) {
            rise = new Rise(buoyancy, g0, rMin, air.n());
            // Very weak stratification can produce much larger tables in numerical checks. Do not
            // retain those: 32 normal tables at most, each no more than 512 KiB of rise samples.
            if (rise.n <= 16_384) synchronized (RISES) { RISES.put(key, rise); }
        }
        this.rise = rise;
        int first = Math.min(rise.n, FIRST);
        dx = new double[first];
        dz = new double[first];
        blow = new double[first];
    }

    /** Steps of drift there is room for, for tests. */
    int room() { return dx.length; }

    /** Maximum rise speed, m/s. */
    public double maxRise() {
        return rise.whole().maxRise;
    }

    /** Maximum centre height, m. */
    public double topZ() {
        return rise.whole().topZ;
    }

    /** When it is reached, s. */
    public double topSeconds() {
        return rise.whole().topSeconds;
    }

    /** Radius there, m. */
    public double topR() {
        return rise.whole().topR;
    }

    /** Integrate only the wind history already needed, with exactly the original node order. */
    private void drift(double t) {
        int through = (int) Math.min(rise.n - 1, Math.floor(step(t)) + 1);
        if (through > driftThrough) follow(through);
    }

    private synchronized void follow(int through) {
        if (through <= driftThrough) return;
        if (through >= dx.length) {
            int room = Math.min(rise.n, Math.max(through + 1, 2 * dx.length));
            dx = Arrays.copyOf(dx, room);
            dz = Arrays.copyOf(dz, room);
            blow = Arrays.copyOf(blow, room);
        }
        rise.to(through);
        double[] z = rise.z;
        int stopped = rise.stopped;
        if (driftThrough == 0) blow[0] = air.wind(z[0]);
        for (int i = driftThrough + 1; i <= through; i++) {
            blow[i] = i <= stopped ? air.wind(z[i]) : blow[i - 1];
            if (i <= stopped) {
                double along = blow[i] * DT;
                dx[i] = dx[i - 1] + air.windX() * along;
                dz[i] = dz[i - 1] + air.windZ() * along;
            } else {
                dx[i] = dx[i - 1] + air.windX() * blow[i] * DT;
                dz[i] = dz[i - 1] + air.windZ() * blow[i] * DT;
            }
        }
        driftThrough = through;
    }

    /**
     * Rise at {@link #DT} steps: centre height, radius, speed, g'. Followed only as far as somebody asks: a burning drop's smoke is gone in seconds, the
     * way to the top is thousands of steps, and an explosion throws drops of a dozen sizes in one frame.
     */
    private static final class Rise {
        final int n;
        final double[] z, r, w, gp;
        private final double frequency;
        private double u, m, f, h;
        /** Steps known. */
        private volatile int known;
        /** The step of the apex, the last one until it is found. */
        volatile int stopped;
        private boolean whole;
        double maxRise, topZ, topR, topSeconds;

        Rise(double buoyancy, double g0, double rMin, double frequency) {
            // no heat (dust raised without heating) — sphere does not rise: g' = 0
            double volume = buoyancy > 0 && g0 > 0 ? buoyancy / g0 : 0;
            if (buoyancy <= 0) g0 = 0;
            this.frequency = frequency;
            double r0 = Math.max(rMin, Math.cbrt(3 * volume / (4 * Math.PI)));
            n = (int) Math.ceil(Math.PI / frequency / DT) + 1;
            z = new double[n];
            r = new double[n];
            w = new double[n];
            gp = new double[n];
            // MTT in variables u = R³, m = R³W, f = R³g'; centre starts half radius above ground (ground ball is hemisphere)
            u = r0 * r0 * r0;
            f = u * g0;
            h = 0.5 * r0;
            stopped = n - 1;
        }

        /** Knows at least through this step. */
        void to(int step) {
            if (known <= step && known < n) follow(step);
        }

        private synchronized void follow(int step) {
            if (known > step || known >= n) return;
            int end = Math.min(n, Math.max(step + 1, known + 64));
            double[] k1 = new double[4], k2 = new double[4], k3 = new double[4], k4 = new double[4];
            for (int i = known; i < end; i++) {
                z[i] = h;
                r[i] = Math.cbrt(u);
                w[i] = m / u;
                gp[i] = f / u;
                // RK4 over (u, m, f, h)
                rate(u, m, f, frequency, k1);
                rate(u + 0.5 * DT * k1[0], m + 0.5 * DT * k1[1], f + 0.5 * DT * k1[2], frequency, k2);
                rate(u + 0.5 * DT * k2[0], m + 0.5 * DT * k2[1], f + 0.5 * DT * k2[2], frequency, k3);
                rate(u + DT * k3[0], m + DT * k3[1], f + DT * k3[2], frequency, k4);
                u += DT / 6 * (k1[0] + 2 * k2[0] + 2 * k3[0] + k4[0]);
                m += DT / 6 * (k1[1] + 2 * k2[1] + 2 * k3[1] + k4[1]);
                f += DT / 6 * (k1[2] + 2 * k2[2] + 2 * k3[2] + k4[2]);
                h += DT / 6 * (k1[3] + 2 * k2[3] + 2 * k3[3] + k4[3]);
                if (m <= 0 && i > 0) {
                    // apex: cloud rises no farther
                    for (int j = i + 1; j < n; j++) {
                        z[j] = z[i];
                        r[j] = r[i];
                        w[j] = 0;
                        gp[j] = gp[i];
                    }
                    stopped = i;
                    end = n;
                    break;
                }
            }
            known = end;
        }

        synchronized Rise whole() {
            if (whole) return this;
            follow(n - 1);
            int top = 0;
            for (int i = 1; i < n; i++) if (z[i] > z[top]) top = i;
            for (double v : w) maxRise = Math.max(maxRise, v);
            topZ = z[top];
            topR = r[top];
            topSeconds = top * DT;
            whole = true;
            return this;
        }

        double at(double[] of, double s) {
            if (n == 1) return of[0];
            int i = (int) Math.min(n - 2, Math.max(0, Math.floor(s)));
            to(i + 1);
            double f = Math.min(1, s - i);
            return of[i] + (of[i + 1] - of[i]) * f;
        }
    }

    /** MTT thermal derivatives d/dt (u, m, f, h), m = R³W, f = R³g', into {@code out}. */
    private static void rate(double u, double m, double f, double frequency, double[] out) {
        double rr = Math.cbrt(u);
        double wv = m / u;
        out[0] = 3 * Fireball.ALPHA * rr * rr * wv;
        out[1] = f;
        out[2] = -frequency * frequency * m;
        out[3] = wv;
    }

    /** Rise-step index at age t, s (beyond table, last). */
    private double step(double t) {
        return Math.max(0, Math.min(rise.n - 1.0, t / DT));
    }

    /** Centre height at age t, m. */
    public double height(double t) {
        return rise.at(rise.z, step(t));
    }

    /** Thermal radius (MTT top-hat) at age t, m; unchanged after apex. */
    public double radius(double t) {
        return rise.at(rise.r, step(t));
    }

    /** Rise speed, m/s. */
    public double rise(double t) {
        return Math.max(0, rise.at(rise.w, step(t)));
    }

    /** Centre wind drift over t, m (x and z). */
    public double driftX(double t) {
        drift(t);
        return rise.at(dx, step(t)) + (beyond(t) > 0 ? air.windX() * air.wind(topZ()) * beyond(t) : 0);
    }

    public double driftZ(double t) {
        drift(t);
        return rise.at(dz, step(t)) + (beyond(t) > 0 ? air.windZ() * air.wind(topZ()) * beyond(t) : 0);
    }

    /**
     * The cloud at age t, s, by one look into the tables, for what asks this of thousands of puffs in every frame: {@link #driftX}, {@link #height}, {@link #driftZ} and the geometric mean of
     * {@link #sigmaH} and {@link #sigmaV} into {@code out} from {@code o} on. The wind between two steps of the rise is a line here: the width is the same within a thousandth.
     */
    public void at(double t, double[] out, int o) {
        drift(t);
        double s = step(t), beyond = beyond(t);
        int i = (int) Math.min(rise.n - 2, Math.floor(s)), j = i + 1;
        double f = Math.min(1, s - i);
        out[o] = between(dx, i, j, f);
        out[o + 1] = between(rise.z, i, j, f);
        out[o + 2] = between(dz, i, j, f);
        if (beyond > 0) {
            double w = air.wind(topZ()) * beyond;
            out[o] += air.windX() * w;
            out[o + 2] += air.windZ() * w;
        }
        double s0 = between(rise.r, i, j, f) / Math.sqrt(5), after = Math.max(1, wind * between(blow, i, j, f)) * Math.max(0, t);
        double h = Stability.sigmaY(air.spread(), after), v = Stability.sigmaZ(air.spread(), after);
        out[o + 3] = Math.sqrt(Math.sqrt((s0 * s0 + h * h) * (s0 * s0 + v * v)));
    }

    private static double between(double[] of, int i, int j, double f) {
        return of[i] + (of[j] - of[i]) * f;
    }

    /** Seconds by which age t exceeds rise table. */
    private double beyond(double t) {
        return Math.max(0, t - (rise.n - 1) * DT);
    }

    /** Thermal gas temperature at age t, K: T = T_a / (1 − g'/g). */
    public double kelvin(double t) {
        return Fireball.T_AIR / (1 - Math.min(0.9, Math.max(0, rise.at(rise.gp, step(t))) / Fireball.G));
    }

    /**
     * Horizontal cloud σ at age t, m: thermal (sphere R — σ = R/√5) and air turbulence from first second, in
     * quadrature (air vortices and thermal entrainment mix independently).
     * ⚠ Briggs is for a plume (with meanders; a single-puff cloud grows slower initially) — approximation.
     */
    public double sigmaH(double t) {
        double s0 = radius(t) / Math.sqrt(5);
        double s = Stability.sigmaY(air.spread(), after(t));
        return Math.sqrt(s0 * s0 + s * s);
    }

    public double sigmaV(double t) {
        double s0 = radius(t) / Math.sqrt(5);
        double s = Stability.sigmaZ(air.spread(), after(t));
        return Math.sqrt(s0 * s0 + s * s);
    }

    /**
     * Cloud wind path over age t, m: wind at current altitude (at least 1 m/s: air mixes even in calm) for all
     * time since release.
     */
    private double after(double t) {
        double u = Math.max(1, wind * air.wind(height(t)));
        return u * Math.max(0, t);
    }
}
