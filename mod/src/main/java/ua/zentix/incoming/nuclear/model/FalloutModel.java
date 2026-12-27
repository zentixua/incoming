package ua.zentix.incoming.nuclear.model;

/**
 * Fallout trace of one burst: a function of (x, z, time), with no per-block storage.
 * x, z are meters from the epicenter along world axes; wind blows toward angle {@code windDirRad}
 * (vector (cos, sin) in the x–z plane).
 *
 * <p>Dose rate at H+1 (R/h) is the sum of two Gaussian patches:
 * <ul>
 *   <li>epicenter: {@code 0.5·B·exp(−r²/(2·(0.6·R_ball)²))};</li>
 *   <li>downwind trace: axial {@code B·(1 + x/(x0·S))^−n}, crosswind Gaussian with σ = 0.1·x + R_ball,
 *       upwind Gaussian with σ = R_ball.</li>
 * </ul>
 * R_ball is the maximum surface-burst fireball radius; S = (Y/15)^0.45·(wind/wind₀) stretches the trace,
 * the wind₀/wind factor dilutes it. Fitting B = 10⁵ R/h, x0 = 500 m, n = 2.1 gives axial contours of 1000 / 100 / 10 R/h
 * at 4 / 13 / 40 km for a 15 kt surface burst in 24 km/h wind — the order of NUKEMAP (Miller model) contours for this case.
 * Everything is multiplied by the surface-burst share {@link #surfaceFraction()}.
 *
 * <p>That law is even; a real trace bends and lies in patches. Both are laid over it so that nothing else about it changes:
 * <ul>
 *   <li><b>Path</b> ({@link Path}): the axis goes where the wind carries grains from place to place ({@code Wind.at} of place
 *       and height), and the field is turned about the epicenter by the axis' angle at each distance. A turn by distance
 *       keeps every distance and every area, so the amount of fallout and the bound {@link #boundH1} stay those of the
 *       straight trace.</li>
 *   <li><b>Patches</b> ({@link #patch}): a factor of mean about 1, from smooth noise over the trace's own coordinates (logarithm of the
 *       way, crosswind distance in σ), so a patch grows with the cloud. None at the epicenter, full a few
 *       {@link #TRAIL_SCALE_M} downwind; limited so that the axial law times the factor still only falls with distance.</li>
 * </ul>
 *
 * <p>Time ({@code docs/design/time.md} §8.3 rule 4): fallout arrives at a point on the strike's motion age (real time, the
 * air's clock) after downwind distance / wind speed, but no earlier than the largest particles fall from the cloud
 * ({@link #firstArrivalHours}), also after the cloud is too thin to see. On the ground it decays by Way–Wigner t^−1.2
 * (7–10 rule), t its ground age: the age it landed at plus the ground clock since ({@link #groundRate}). It lands until
 * {@link #lastLandingHours} above the radiation model's floor {@link #FLOOR}.
 *
 * @param path    where the wind carries the fallout; {@link Path#STRAIGHT} — along {@code windDirRad}
 * @param patches number that draws the patches (the cloud is lumpy); {@link #EVEN} — none
 */
public record FalloutModel(double yieldKt, double hobM, double windDirRad, double windSpeedMps, Path path, long patches) {
    /** {@link #patches} of an even trace. */
    public static final long EVEN = 0;

    /** The even, straight trace: the law the contours are fitted to. */
    public FalloutModel(double yieldKt, double hobM, double windDirRad, double windSpeedMps) {
        this(yieldKt, hobM, windDirRad, windSpeedMps, Path.STRAIGHT, EVEN);
    }

    /**
     * Where a deposit (plume fallout, black-rain dust) lies on the ground at a point, by time (time.md §8.3 rule 4): it
     * landed at motion age {@code arrival}, seconds, when the ground clock (the strike clock plus jumps someone was awake
     * for) led the motion age by {@code shift} seconds. Its ground age at ground clock G is G − shift, which is
     * {@code arrival} at the landing: the dose rate it lands with is the law's for its age in the air, on any day.
     */
    public record Landing(double arrival, double shift) {
        /** Ground age at ground clock {@code ground}, hours; below {@link #arrival} — not landed yet then. */
        public double groundHours(double ground) {
            return (ground - shift) / 3600;
        }

        /** Dose rate, R/h, at ground clock {@code ground} of a deposit with H+1 rate {@code h1}; 0 before it landed. */
        public double rate(double h1, double ground) {
            return landed(ground) ? groundRate(h1, groundHours(ground)) : 0;
        }

        /** Whether it has landed by ground clock {@code ground} (to a microsecond: the landing moment itself counts). */
        public boolean landed(double ground) {
            return ground - shift >= arrival - 1e-6;
        }

        /** Dose, R, over ground clock {@code g0} to {@code g1} of a deposit with H+1 rate {@code h1}: none before it landed. */
        public double dose(double h1, double g0, double g1) {
            return groundDose(h1, Math.max(g0 - shift, arrival) / 3600, (g1 - shift) / 3600);
        }
    }

    /** Axial fallout dose rate near the epicenter at H+1, R/h. */
    public static final double PEAK_H1 = 1e5;
    /** Axial decay length, m (at 15 kt and reference wind). */
    public static final double TRAIL_SCALE_M = 500;
    /** Axial decay exponent. */
    public static final double TRAIL_EXP = 2.1;
    /** Reference wind for the fit: 24 km/h. */
    public static final double REFERENCE_WIND = 24 / 3.6;
    /** Epicenter patch: fraction of PEAK_H1 and radius in fractions of R_ball. */
    private static final double GZ_PEAK = 0.5;
    private static final double GZ_RADIUS = 0.6;
    /** No decay before this time (hours): Way–Wigner is valid from half an hour, while t^−1.2 is infinite at zero. */
    public static final double MIN_DECAY_HOURS = 0.5;
    /** Way–Wigner decay law. */
    public static final double DECAY_EXP = 1.2;
    private static final double MIN_WIND = 0.5;
    /**
     * The radiation model's floor, R/h: a dose rate below it is background (about 100 µSv/h, ten times the highest natural
     * background on inhabited land, est.); it adds no dose, and fallout ends where and when it falls below.
     */
    public static final double FLOOR = 0.01;
    /** Earliest fallout: {@code FIRST_ARRIVAL_MIN · Y^FIRST_ARRIVAL_EXP} minutes (Miller model). */
    private static final double FIRST_ARRIVAL_MIN = 4;
    private static final double FIRST_ARRIVAL_EXP = 0.2;

    /**
     * Patches: logarithm of the factor's swing (under 1.4 — see {@link #along}), a patch's length in logarithm of the way
     * and its width in σ (est.: hot and thin spots a few times apart, longer than wide).
     */
    private static final double PATCH = 1.35, PATCH_LENGTH = 0.45, PATCH_WIDTH = 1.3;
    /** Mean square of {@link #patchNoise}: with it the factor's mean is 1 ({@code FalloutModelTest}). */
    private static final double PATCH_SQUARE = 0.21;

    /**
     * Surface-burst share 0..1: 0 if the ball does not touch ground (HOB ≥ maximum airburst ball radius),
     * growing toward contact as (1 − HOB/R)².
     */
    public double surfaceFraction() {
        double u = Solve.clamp(1 - hobM / FireballModel.maxRadius(yieldKt, false), 0, 1);
        return u * u;
    }

    /** Dose rate at H+1 at (x, z), R/h — without arrival time. */
    public double doseRateAtH1(double x, double z) {
        double frac = surfaceFraction();
        if (frac <= 0) return 0;
        double heading = windDirRad + bend(Math.hypot(x, z)), c = Math.cos(heading), s = Math.sin(heading);
        double down = x * c + z * s, cross = -x * s + z * c;
        double rf = FireballModel.maxRadius(yieldKt, true);
        double wind = wind();
        double amp = PEAK_H1 * frac * REFERENCE_WIND / wind;

        double sigma = 0.1 * Math.max(down, 0) + rf;
        double along = down >= 0
                ? Math.pow(1 + down / scale(), -TRAIL_EXP) * patch(down, cross / sigma)
                : Math.exp(-down * down / (2 * rf * rf));
        double trail = along * Math.exp(-cross * cross / (2 * sigma * sigma));

        double gzSigma = GZ_RADIUS * rf;
        double gz = GZ_PEAK * Math.exp(-(x * x + z * z) / (2 * gzSigma * gzSigma));
        return amp * (trail + gz);
    }

    /** Axial decay length of this burst, m. */
    private double scale() {
        return scale(yieldKt, wind());
    }

    private static double scale(double yieldKt, double wind) {
        return TRAIL_SCALE_M * Math.pow(yieldKt / 15, 0.45) * wind / REFERENCE_WIND;
    }

    /** How far the trace's axis is turned from {@link #windDirRad} at {@code r} metres from the epicenter, rad. */
    public double bend(double r) {
        return path.angle(r);
    }

    /** Direction the wind blows toward at (x, z), metres from the epicenter, and at a height above ground, m; rad. */
    @FunctionalInterface
    public interface Heading {
        double at(double x, double z, double height);
    }

    /**
     * The axis of the trace: its angle about the epicenter, from the wind's direction there, by distance. Built once a burst by
     * following the wind of the burst's moment. A grain landing far fell from high in the cloud, one landing near from low (share of
     * the cloud's height 1 − e^(−way/{@link #HIGH_SCALES} axial scales), est.); falling through a wind that turns evenly with
     * height, it drifts on the whole as the wind at half its height.
     */
    public static final class Path {
        /** Along the wind's direction, unbent. */
        public static final Path STRAIGHT = new Path(new double[]{0});
        /** Way, axial scales, on which the landing grains' height reaches 1 − 1/e of the cloud's: 5 km at 15 kt and the reference wind (est.). */
        private static final double HIGH_SCALES = 10;
        /** Distances of the table: from FIRST, m, each GROW times farther, COUNT of them (to 1000 km). */
        private static final double FIRST = 100, GROW = 1.1;
        private static final int COUNT = 98;
        /** Longest step along the wind, m: a quarter of the wind's swerve from place to place. */
        private static final double STEP = 3000;
        private final double[] angles;

        private Path(double[] angles) {
            this.angles = angles;
        }

        /** The axis of a burst of {@code yieldKt} in a wind of {@code windDirRad}, {@code windSpeedMps} at the burst and {@code wind} around it. */
        public static Path of(double yieldKt, double windDirRad, double windSpeedMps, Heading wind) {
            double high = HIGH_SCALES * scale(yieldKt, Math.max(windSpeedMps, MIN_WIND)), top = CloudModel.stabilizedTop(yieldKt);
            double x = 0, z = 0, way = 0, r = 0, angle = 0;
            double[] out = new double[COUNT];
            double next = FIRST;
            for (int i = 0; i < COUNT; ) {
                double step = Math.min(STEP, Math.max(FIRST / 4, r / 20));
                double a = wind.at(x, z, top * -Math.expm1(-way / high) / 2) - windDirRad;
                x += step * Math.cos(windDirRad + a);
                z += step * Math.sin(windDirRad + a);
                way += step;
                double c = Math.cos(windDirRad), s = Math.sin(windDirRad);
                double r1 = Math.hypot(x, z), angle1 = Math.atan2(z * c - x * s, x * c + z * s);
                // the wind keeps within 130° of the burst's (half the turn aloft and two swerves), so the angle never passes 180°;
            // a wind that carries back toward the epicenter ends the bend there: the axis goes on outward
                if (r1 <= r || way > 4e6) {
                    java.util.Arrays.fill(out, i, COUNT, angle);
                    break;
                }
                for (; i < COUNT && r1 >= next; i++, next *= GROW) {
                    double k = r == 0 ? 1 : (next - r) / (r1 - r);
                    out[i] = angle + (angle1 - angle) * k;
                }
                r = r1;
                angle = angle1;
            }
            return new Path(out);
        }

        double angle(double r) {
            if (angles.length == 1 || r <= FIRST) return angles[0];
            double f = Math.log(r / FIRST) / Math.log(GROW);
            int i = (int) f;
            return i >= angles.length - 1 ? angles[angles.length - 1] : angles[i] + (angles[i + 1] - angles[i]) * (f - i);
        }
    }

    /** The point of the trace's axis {@code r} metres from the epicenter: x and z, m. */
    public double[] axis(double r) {
        double a = windDirRad + bend(r);
        return new double[]{r * Math.cos(a), r * Math.sin(a)};
    }

    /** The patches' factor {@code down} metres downwind and {@code v} σ across. */
    private double patch(double down, double v) {
        if (patches == EVEN) return 1;
        double t = Math.log1p(down / scale()), a = PATCH * ease(t);
        return Math.exp(a * patchNoise(t, v) - a * a / 2 * PATCH_SQUARE);
    }

    /**
     * Patches as noise, −1..1: two sizes, contrast raised so that spots have a body and an edge. Each burst lays both lattices
     * at a shift of its own: value noise swings most on lattice lines, and without the shift the axis would always lie on one.
     */
    private double patchNoise(double t, double v) {
        double n = (shifted(patches, t / PATCH_LENGTH, v / PATCH_WIDTH)
                + 0.5 * shifted(patches ^ FINE, 2 * t / PATCH_LENGTH, 2 * v / PATCH_WIDTH)) / 1.5;
        return n * (3 - n * n) / 2;
    }

    private static double shifted(long seed, double x, double y) {
        long s = mix(seed);
        return noise(seed, x + unit(s), y + unit(mix(s)));
    }

    /** Largest factor {@link #patch} can take {@code down} metres downwind. */
    private double patchMost(double down) {
        return patches == EVEN ? 1 : Math.exp(PATCH * ease(Math.log1p(down / scale())));
    }

    /**
     * Upper bound of the axial law, 1 at the epicenter, {@code down} metres downwind with the thickest patch there. It never grows with
     * distance: in t = ln(1 + down/scale) its logarithm is −{@link #TRAIL_EXP}·t + {@link #PATCH}·ease(t), and ease's
     * slope is at most 1.5.
     */
    private double along(double down) {
        return Math.pow(1 + down / scale(), -TRAIL_EXP) * patchMost(down);
    }

    /** 0 at the epicenter, 1 from t = 1 on, smooth. */
    private static double ease(double t) {
        double k = Solve.clamp(t, 0, 1);
        return k * k * (3 - 2 * k);
    }

    private static final long FINE = 0xBB67AE8584CAA73BL;

    /** Smooth value noise −1..1 over the unit lattice. */
    private static double noise(long seed, double x, double y) {
        double fx = Math.floor(x), fy = Math.floor(y), u = fade(x - fx), v = fade(y - fy);
        long i = (long) fx, j = (long) fy;
        double a = lattice(seed, i, j), b = lattice(seed, i + 1, j), c = lattice(seed, i, j + 1), d = lattice(seed, i + 1, j + 1);
        return (a + (b - a) * u) * (1 - v) + (c + (d - c) * u) * v;
    }

    private static double fade(double f) {
        return f * f * f * (f * (f * 6 - 15) + 10);
    }

    private static double lattice(long seed, long i, long j) {
        return 2 * unit(mix(mix(seed + i) + j)) - 1;
    }

    private static double unit(long hash) {
        return (hash >>> 11) * 0x1.0p-53;
    }

    /** SplitMix64 (Steele, Lea, Flood 2014). */
    private static long mix(long z) {
        z += 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    /**
     * {@link #patches} of a burst at world ({@code x}, {@code z}), blocks, in the wind of period {@code day}: drawn from place and wind, not from
     * the burst's own seed, so the trace is known before launch. One draw to a {@value #PLACE}-block cell and a wind's day: a miss of
     * a few blocks usually stays in it; across its border the patches are others, the trace's path is the same.
     */
    public static long patchesAt(double x, double z, long day) {
        long n = mix(mix(mix(day) + (long) Math.floor(x / PLACE)) + (long) Math.floor(z / PLACE));
        return n == EVEN ? 1 : n;
    }

    private static final int PLACE = 64;

    /**
     * Earliest fallout, hours: 4·Y^0.2 min (15 kt — 7 min, 1 Mt — 16 min), the largest particles' fall time from cloud and stem
     * (Miller model, 1963; Glasstone 9.50, 9.64). No earlier fallout beneath the cloud or upwind.
     */
    public double firstArrivalHours() {
        return FIRST_ARRIVAL_MIN / 60 * Math.pow(yieldKt, FIRST_ARRIVAL_EXP);
    }

    /**
     * Hours after burst for fallout to deposit at (x, z): downwind distance / speed, but no earlier than
     * {@link #firstArrivalHours}.
     */
    public double arrivalHours(double x, double z) {
        double heading = windDirRad + bend(Math.hypot(x, z)), down = x * Math.cos(heading) + z * Math.sin(heading);
        return arrivalHours(down);
    }

    private double arrivalHours(double down) {
        return Math.max(firstArrivalHours(), Math.max(down, 0) / wind() / 3600);
    }

    /**
     * Dose rate after {@code hoursSinceDetonation} hours, R/h: Ḋ = Ḋ₁·t^−1.2, t at least {@link #MIN_DECAY_HOURS}
     * (law valid from half an hour); 0 before fallout arrival. The ground age is the time since the burst only where the
     * ground's clock has run with the air's (a 24-hour day, no jumps); otherwise {@link Landing}.
     */
    public double doseRate(double x, double z, double hoursSinceDetonation) {
        if (hoursSinceDetonation < arrivalHours(x, z)) return 0;
        double t = Math.max(hoursSinceDetonation, MIN_DECAY_HOURS);
        return doseRateAtH1(x, z) * Math.pow(t, -DECAY_EXP);
    }

    /**
     * Hours of dose at the rate measured at {@code h1} that a decaying source gives from {@code h0} to {@code h1} hours after the
     * burst: ∫ (t/h1)^−1.2 dt with the {@link #MIN_DECAY_HOURS} floor. Equal to {@code h1 − h0} for a short step; a long one
     * (a night's sleep) counts the higher rate at its start.
     */
    public static double decayHours(double h0, double h1) {
        if (h1 <= h0) return 0;
        double a = Math.max(h1, MIN_DECAY_HOURS);
        double flat = Math.max(0, Math.min(h1, MIN_DECAY_HOURS) - h0) * Math.pow(MIN_DECAY_HOURS / a, -DECAY_EXP);
        double lo = Math.max(h0, MIN_DECAY_HOURS);
        double tail = h1 <= lo ? 0 : Math.pow(a, DECAY_EXP) * (Math.pow(lo, 1 - DECAY_EXP) - Math.pow(h1, 1 - DECAY_EXP)) / (DECAY_EXP - 1);
        return flat + tail;
    }

    /** Strongest H+1 dose rate of the field, R/h: at ground zero, the trace's start and the epicenter patch. */
    public double peakH1() {
        return PEAK_H1 * surfaceFraction() * REFERENCE_WIND / wind() * (1 + GZ_PEAK);
    }

    /**
     * Motion age, hours, of the trace's last landing above {@link #FLOOR}: along the axis the landing dose rate (H+1 rate
     * decayed to its arrival age) falls with distance; the farthest point still above the floor. 15 kt surface burst in the
     * reference wind: 270 km, 11.24 h; with patches, an upper bound (the thickest patch everywhere): 406 km, 16.9 h. No fallout: 0.
     */
    public double lastLandingHours() {
        if (surfaceFraction() <= 0) return 0;
        double lo = 0, hi = 1000;
        while (landingRate(hi) >= FLOOR) hi *= 2;
        if (landingRate(lo) < FLOOR) return 0;
        for (int i = 0; i < 60; i++) {
            double mid = (lo + hi) / 2;
            if (landingRate(mid) >= FLOOR) lo = mid;
            else hi = mid;
        }
        return arrivalHours(lo);
    }

    /** Dose rate on the axis {@code down} metres downwind as it lands, R/h, at most. */
    private double landingRate(double down) {
        double gz = GZ_RADIUS * FireballModel.maxRadius(yieldKt, true);
        double h1 = along(down) + GZ_PEAK * Math.exp(-down * down / (2 * gz * gz));
        return groundRate(PEAK_H1 * surfaceFraction() * REFERENCE_WIND / wind() * h1, arrivalHours(down));
    }

    /**
     * Upper bound of the H+1 dose rate anywhere at least {@code r} metres from the epicenter, R/h; non-increasing in r.
     * A point at distance r is either at least r/2 downwind (the axial law at r/2 bounds it), less than r/2 downwind and so
     * at least r·√3/2 across with σ under 0.05·r + R_ball (where the axial law with its patches is at most 1), or upwind (a
     * Gaussian of r with σ = R_ball); plus the epicenter patch at r. Downwind and across are measured from the bent axis:
     * the bend keeps r.
     */
    public double boundH1(double r) {
        double frac = surfaceFraction();
        if (frac <= 0) return 0;
        double rf = FireballModel.maxRadius(yieldKt, true), wind = wind();
        double along = along(r / 2);
        double s = 0.05 * r + rf;
        double across = Math.exp(-0.375 * r * r / (s * s));
        double upwind = Math.exp(-r * r / (8 * rf * rf));
        double gz = GZ_PEAK * Math.exp(-r * r / (2 * (GZ_RADIUS * rf) * (GZ_RADIUS * rf)));
        return PEAK_H1 * frac * REFERENCE_WIND / wind * (Math.max(along, Math.max(across, upwind)) + gz);
    }

    /**
     * Distance, metres, beyond which the dose rate stays under {@code rate} R/h for ground ages of at least
     * {@code groundHours} ({@link #boundH1}); 0 — nowhere above it.
     */
    public double reachMetres(double groundHours, double rate) {
        double decay = Math.pow(Math.max(groundHours, MIN_DECAY_HOURS), -DECAY_EXP);
        if (boundH1(0) * decay < rate) return 0;
        double lo = 0, hi = 1000;
        while (boundH1(hi) * decay >= rate) hi *= 2;
        for (int i = 0; i < 50; i++) {
            double mid = (lo + hi) / 2;
            if (boundH1(mid) * decay >= rate) lo = mid;
            else hi = mid;
        }
        return hi;
    }

    /** Dose rate of fallout on the ground, R/h: H+1 rate {@code h1} at ground age {@code groundHours} (Way–Wigner, half-hour floor). */
    public static double groundRate(double h1, double groundHours) {
        return h1 * Math.pow(Math.max(groundHours, MIN_DECAY_HOURS), -DECAY_EXP);
    }

    /** Dose, R, of fallout with H+1 rate {@code h1} over ground ages {@code g0} to {@code g1} hours: ∫ {@link #groundRate}. */
    public static double groundDose(double h1, double g0, double g1) {
        if (g1 <= g0 || h1 <= 0) return 0;
        double flat = Math.max(0, Math.min(g1, MIN_DECAY_HOURS) - g0) * Math.pow(MIN_DECAY_HOURS, -DECAY_EXP);
        double lo = Math.max(g0, MIN_DECAY_HOURS);
        double tail = g1 <= lo ? 0 : (Math.pow(lo, 1 - DECAY_EXP) - Math.pow(g1, 1 - DECAY_EXP)) / (DECAY_EXP - 1);
        return h1 * (flat + tail);
    }

    private double wind() {
        return Math.max(windSpeedMps, MIN_WIND);
    }
}
