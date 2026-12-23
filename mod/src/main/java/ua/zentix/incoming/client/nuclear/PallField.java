package ua.zentix.incoming.client.nuclear;

import java.util.function.DoubleUnaryOperator;

import ua.zentix.incoming.client.far.Sight;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.BlastModel;
import ua.zentix.incoming.nuclear.model.DustModel;
import ua.zentix.incoming.nuclear.model.FireballModel;
import ua.zentix.incoming.nuclear.model.SmokeParcels;
import ua.zentix.incoming.nuclear.model.ThermalModel;
import ua.zentix.incoming.nuclear.model.WaterModel;

/**
 * Pall after the shock wave ("cinema-level nuke" plan, step 2): dust, spray and smoke density field of one detonation by radius
 * from ground zero and time. The matter engine draws it ({@code matter/source/GroundWave}, {@code NuclearHaze}: the same laws);
 * this field answers what the camera and the mushroom ask of it: visibility, sound, ash and paper ({@link NukePall}), the ground
 * layer at the stem ({@link #footLayer}, {@link #dustTau}). Pure math from the detonation
 * model, without world access or a new packet: the client knows what the wave lofts from ground pressure
 * ({@link Detonation#groundOverpressureKpa}) and front arrival ({@link Detonation#arrivalTicks}), like the server.
 * <p>
 * <b>Dust</b> is the same layer as the wall head at the front ({@link BlastWall}), using the same laws ({@link DustModel}): what
 * the wave lofted (soil in wind behind the front and debris dust where houses collapse), layer top (tens of meters near the front,
 * then raised by flash-heated ground), settling of five size bins and loss of fines. Dust age is model seconds
 * since game-front arrival: head dust is younger than the positive phase, pall dust older; each location transitions from head
 * to pall over half a phase ({@link BlastWall#handoff}). Ground extinction is layer optical depth divided by its profile integral
 * ({@link #profile}: column = 0.548 of top). Detonation wind drifts dust ({@link #DRIFT}) from the moment it was lofted:
 * dust at the front is still in place ({@link #source}). Height starts at local ground where above ground zero
 * (hill: wind lofts dust from its slope); dust flows into valleys, where the layer starts at ground-zero elevation.
 * <p>
 * <b>Haze.</b> The city burns over the ignition zone (light pulse from {@link ThermalModel#ignite}): smoky haze
 * (visibility {@link SmokeParcels#HAZE_VISIBILITY_M} m) is the fires' smoke parcels ({@link SmokeParcels}): each real second the
 * fires emit at their strength on the strike clock ({@link #clock}: hours of the world's day after the show), and the parcels drift
 * and widen downwind on the motion age ({@link #parcels}); the fires light only the smoke above them.
 * <p>
 * <b>Water</b> (plan, step 6). No dust over water: wind behind the front tears spray from crests ({@link WaterModel#spray}) —
 * a separate layer with its own height (crest stripping height, {@link WaterModel#sprayHeight}; large drops fall out, lowering
 * the top, {@link #sprayTop}) and density (drops: white, almost nonabsorbing, forward-scattering, settling and evaporating over a couple of
 * minutes, {@link #SPRAY_S}). A burst on water also produces a base surge — fog from the fallen water column
 * ({@link #surge}, {@link WaterModel} laws and clock, the same as the column in the mushroom volume). The {@link PallGround} map knows whether land or
 * water is beneath the pall (cell water fraction from client knowledge); material follows the place where
 * it was lofted: dust drifted onto water stays dust (point minus drift); haze at its source (no fires over water).
 * <p>
 * Time: what is in the air lives on the motion age M ({@link #motion}: real time plus the jumps counted since the detonation):
 * dust, spray and the base surge on its model clock (M / (20·scale)), like front and head, their drift on it, paper and ash
 * falling in its seconds; fires use the strike clock ({@link #clock}), their smoke parcels the motion age ({@link #parcels}). Lengths in model meters and blocks through detonation scale.
 */
public final class PallField {
    /** Radius table nodes. */
    public static final int BINS = 128;
    /**
     * Visibility in dense dust, m (Koschmieder extinction 3.912 / V): "dense dust" measure for billow shape
     * and ash ({@link #SIGMA_DENSE}); the front layer is tens of times denser.
     */
    static final double DENSE_VISIBILITY_M = 40;
    /**
     * No dust thinner than this vertical optical depth in the table (95 % sun transmission): sets table radius and when the dust
     * has settled ({@link #dustEnd}).
     */
    static final double GONE_DEPTH = 0.05;
    /** Spray and base surge below this density fraction are not rendered. */
    static final double GONE = 0.0015;
    /** Dust drifts at a fraction of detonation wind: wind is weaker near ground, heavy material settles. */
    static final double DRIFT = 0.5;
    /**
     * The terrain map beneath the pall ({@link PallGround}) covers the smoke parcels this many fire-zone radii downwind of the
     * epicentre; farther parcels lie on the map's edge terrain, as dust carried past it does: a map stretched over the whole band
     * (tens of kilometres) would coarsen the cells under the camera.
     */
    static final double MAP_DOWNWIND = 2;
    /**
     * Full ash rate when dust settles at this rate, kg/(m²·s) (half a gram per m² per second: coarse material in the first
     * minutes, {@link DustModel.Column#fallout}).
     */
    static final double ASH_FULL = 5e-4;

    /**
     * Visibility in the densest spray behind the front over water, m ({@link WaterModel#spray} = 1, wind above 45 m/s): like a
     * hurricane with air full of foam and spray (Beaufort scale, force 12: "visibility very poor").
     */
    static final double SPRAY_VISIBILITY_M = 60;
    /**
     * Spray behind the front thins e-fold over this many seconds: large foam drops (hundreds of microns, falling at fractions of
     * a meter to a meter per second from a layer tens of meters high) settle in tens of seconds, fine drops evaporate — clear above
     * water after two to three minutes ({@link #GONE}).
     */
    static final double SPRAY_S = 30;
    /**
     * Spray top falls to this fraction of stripping height while large drops settle (over {@link #SPRAY_S}): fine mist
     * remains lower down (est.) (drops hundreds of microns across fall a meter per second; fine drops, centimeters).
     */
    static final double SPRAY_SINK = 0.6;
    /**
     * Visibility in the densest base surge, m ({@link WaterModel#surgeDensity} = 1): fog of fallen water-column drops,
     * a solid white wall at Baker (Glasstone &amp; Dolan, §2.47–2.65; (est.), like the fractions in {@link WaterModel}).
     */
    static final double SURGE_VISIBILITY_M = 50;

    /** Light extinction in the former dense pall dust (density measure) and in haze, 1/m. */
    static final double SIGMA_DENSE = Sight.KOSCHMIEDER / DENSE_VISIBILITY_M, SIGMA_HAZE = Sight.KOSCHMIEDER / SmokeParcels.HAZE_VISIBILITY_M;
    /** Extinction in the densest spray and base surge, 1/m. */
    static final double SIGMA_SPRAY = Sight.KOSCHMIEDER / SPRAY_VISIBILITY_M, SIGMA_SURGE = Sight.KOSCHMIEDER / SURGE_VISIBILITY_M;

    /** Water fraction below a point 0..1 (dx, dz — ground blocks from ground zero): {@link PallGround} map. */
    @FunctionalInterface
    public interface Water {
        /** Land everywhere beneath pall. */
        Water DRY = (dx, dz) -> 0;

        double at(double dx, double dz);

        /** Hard-ground fraction beneath pall at (dx, dz) from ground zero ({@link PallGround#hard}); soil by default. */
        default double hard(double dx, double dz) {
            return 0;
        }
    }

    private final Detonation d;
    /** Ground table reach (dust thinner than {@link #GONE_DEPTH} and fire zone ends), blocks. */
    private final double reach;
    /** Ground fire-zone radius, blocks (0 — no fires). */
    private final double fireReach;
    /** Dust layer per node ({@link DustModel}). */
    private final DustModel.Column[] columns = new DustModel.Column[BINS];
    /**
     * Per node: front arrival (ticks), destruction 0..1 (paper), eventual dust top (blocks; haze beneath it),
     * fire-zone share 0..1, water-spray stripping 0..1 and stripping height (blocks).
     */
    private final double[] arrival = new double[BINS], destroyed = new double[BINS], ceiling = new double[BINS],
            fire = new double[BINS], spray = new double[BINS], sprayFrom = new double[BINS];
    /**
     * Per node: dust over hard ground relative to soil ({@link DustModel.Surface#PAVED} against the reference; same bins, so the ratio
     * holds at every age): the pall over rock, roofs and snow holds only debris dust.
     */
    private final double[] paved = new double[BINS];
    /**
     * Water beneath ground zero 0..1 ({@code NukeWater.under}: chunk, map tile or sea-level guess), and how much of a
     * "water burst" it is ({@link WaterModel#wetBurst} × that fraction), written by client tick ({@link #water}); land until resolved.
     */
    private double under, wet;
    /** When dust has settled everywhere (optical depth below {@link #GONE_DEPTH}), ticks since detonation. */
    private final double dustEnd;
    /** Detonation clock from real ticks ({@link #clock}); real time until set. */
    private DoubleUnaryOperator clock = t -> t;
    /**
     * The smoke parcels' clock at real ticks ({@link #parcels}); until set, M is real time and S at M is {@link #clock} (no
     * jumps).
     */
    private java.util.function.DoubleFunction<SmokeParcels.Clock> parcelClock =
            t -> SmokeParcels.Clock.of(t / 20.0, m -> clock.applyAsDouble(m * 20) / 20.0);
    /** The fires' smoke parcels (metres, seconds). */
    private final SmokeParcels smoke;
    /** Motion age M from real ticks ({@link #motion}); real time until set. */
    private DoubleUnaryOperator motion = t -> t;

    public PallField(Detonation d) {
        this.d = d;
        double hob = Math.max(0, d.hobMetres()), y = d.yieldKt();
        DustModel.Surface surface = DustModel.Surface.REFERENCE;
        double dustM = DustModel.reach(hob, y, d.surface(), d.visibility(), surface, GONE_DEPTH);
        // server does not ignite (Detonation.fires) — no fire zone: no haze above it, fire glow or storm
        this.smoke = parcels(d);
        double ignite = smoke.fireRadiusM();
        this.fireReach = d.blocks(ignite);
        this.reach = Math.max(1, d.blocks(Math.max(dustM, ignite)) * 1.02);
        double last = 0;
        for (int i = 0; i < BINS; i++) {
            double rm = d.metres(radius(i)), slant = Math.hypot(rm, hob);
            arrival[i] = d.arrivalTicks(d.blocks(slant));
            double wind = d.groundWind(radius(i));
            destroyed[i] = DustModel.destroyed(BlastModel.psi(d.groundOverpressureKpa(radius(i))));
            spray[i] = WaterModel.spray(wind);
            sprayFrom[i] = Math.max(1, d.blocks(WaterModel.sprayHeight(wind)));
            columns[i] = DustModel.column(rm, hob, y, d.surface(), d.visibility(), surface);
            double soil = columns[i].mass();
            paved[i] = soil > 0 ? Math.min(1, DustModel.column(rm, hob, y, d.surface(), d.visibility(), DustModel.Surface.PAVED).mass() / soil) : 1;
            ceiling[i] = Math.max(MIN_TOP_BLOCKS, d.blocks(columns[i].ceiling()));
            fire[i] = ignite <= 0 ? 0 : 1 - smooth(ignite * 0.85, ignite * 1.05, rm);
            last = Math.max(last, arrival[i] + 20 * d.scale() * settledBy(columns[i]));
        }
        this.dustEnd = last;
    }

    /** Minimum pall height in blocks (small strike scale): otherwise invisible. */
    static final double MIN_TOP_BLOCKS = 6;

    /** The fire zone's smoke of a detonation, metres and seconds. */
    public static SmokeParcels parcels(Detonation d) {
        double y = d.yieldKt(), hob = Math.max(0, d.hobMetres());
        double ignite = !d.fires() ? 0 : groundRange(ThermalModel.rangeForFluence(ThermalModel.ignite(y), y, d.surface(), d.visibility()), hob);
        return new SmokeParcels(y, ignite, d.windDir(), d.windSpeed());
    }

    private static double groundRange(double slant, double hob) {
        return Math.sqrt(Math.max(0, slant * slant - hob * hob));
    }

    /**
     * Model seconds after the front until the layer is thinner than {@link #GONE_DEPTH} (optical depth only decreases after wave phase), to the
     * nearest second: the frame thread builds pall at detonation.
     */
    private static double settledBy(DustModel.Column c) {
        double positive = c.positive();
        if (c.depth(positive) < GONE_DEPTH) return positive;
        double lo = positive, hi = 6 * 3600;
        if (c.depth(hi) >= GONE_DEPTH) return hi;
        while (hi - lo > 1) {
            double m = 0.5 * (lo + hi);
            if (c.depth(m) >= GONE_DEPTH) lo = m;
            else hi = m;
        }
        return hi;
    }

    /** Field detonation. */
    public Detonation detonation() {
        return d;
    }

    /** Ground reach from ground zero (before wind drift) of dust or haze, blocks. */
    public double reach() {
        return reach;
    }

    /** Ground ignition-zone radius, blocks (0 — no fires): haze above it, firestorm inside ({@link FireStorm}). */
    double fireReach() {
        return fireReach;
    }

    /** Haze top over fires, blocks (260 m at 15 kt): storm smoke columns rise to it. */
    double hazeTop() {
        return d.blocks(hazeTopM(d.yieldKt()));
    }

    /** Haze top over fires, m ({@link SmokeParcels#HAZE_TOP_M} at 15 kt, ∛yield). */
    static double hazeTopM(double yieldKt) {
        return SmokeParcels.HAZE_TOP_M * Math.cbrt(yieldKt / 15);
    }

    /**
     * Water beneath ground zero resolved ({@code NukeWater}): {@code under} — water fraction 0..1 (also used by {@link PallGround}
     * where its map knows nothing); {@code wet} — how much of a "water burst" it is ({@link WaterModel#wetBurst} × that fraction), which drives
     * the base surge.
     */
    void water(double under, double wet) {
        this.under = under;
        this.wet = wet;
    }

    /** Water beneath ground zero 0..1 ({@link #water}). */
    double under() {
        return under;
    }

    /** Node i radius, blocks (node centers from 0 to {@link #reach}). */
    double radius(int i) {
        return (i + 0.5) / BINS * reach;
    }

    /** Node i dust layer ({@link DustModel}). */
    DustModel.Column layer(int i) {
        return columns[i];
    }

    /** Node i's dust over hard ground relative to soil. */
    double paved(int i) {
        return paved[i];
    }

    /**
     * The detonation's clock ({@code NukeClock}) for real client ticks since detonation, in ticks: real through the show,
     * the world clock after ({@code ClientNuclear.Active}). Fire, its smoke and its light follow it; dust and spray do not.
     */
    void clock(DoubleUnaryOperator clock) {
        this.clock = clock;
        band = null;
    }

    /**
     * The smoke parcels' clock ({@link SmokeParcels.Clock}) at real client ticks since detonation: the motion age and the strike
     * clock at an earlier motion age, from the server's anchors ({@code ClientNuclear.Active.parcelClock}).
     */
    void parcels(java.util.function.DoubleFunction<SmokeParcels.Clock> clock) {
        this.parcelClock = clock;
        band = null;
    }

    /**
     * The motion age M ({@code util/StrikeClock}) for real client ticks since detonation, in ticks ({@code ClientNuclear.Active}):
     * real time plus the jumps counted in its dimension since. Dust, spray, the base surge, their drift and what falls from
     * them follow it; fire, its smoke and its light do not.
     */
    void motion(DoubleUnaryOperator motion) {
        this.motion = motion;
    }

    /** The motion age M at {@code ticks} real client ticks since detonation, ticks ({@link #motion}). */
    double air(double ticks) {
        return ticks <= 0 ? ticks : motion.applyAsDouble(ticks);
    }

    /** Detonation-clock seconds at {@code ticks} real client ticks since detonation. */
    double clockSeconds(double ticks) {
        return clock.applyAsDouble(ticks) / 20.0;
    }

    // ---------------------------------------------------------------- laws (profile and column shared with the pall shaders)

    /**
     * Vertical profile: fraction of ground density at pall height {@code x} above ground zero (0 — ground; 1 — top):
     * denser near ground, softly fading toward the top. Below (valley), same as ground; below 0.4 pall heights it fades to zero (absent one full
     * height below ground): dust flows into valleys but not caves below ground zero. Where there is no world behind a pixel
     * (empty space beyond render distance and Distant Horizons LOD edge), the pall ray ends at underlying terrain
     * ({@link PallGround}, {@code pallFloor} in {@code pall.glsl}). Also the wall-head profile ({@link BlastWall#mean}).
     */
    static double profile(double x) {
        if (x <= 0) return smooth(-1, -0.4, x);
        return (1 - smooth(0.45, 1.0, x)) * (0.55 + 0.45 * Math.exp(-2.5 * x));
    }

    /**
     * Column above a point at pall height {@code x} — integral of {@link #profile} from x to top, in height fractions. Approximation (test checks against its integral: error below 0.01).
     */
    static double column(double x) {
        double xa = Math.min(1, Math.max(0, x));
        double above = 0.548 * Math.pow(1 - xa, 2.45) * (1 + 0.83 * xa);
        if (x >= 0) return above;
        // below ground: profile 1 down to −0.4, then fades toward −1 (exact smoothstep integral)
        double f = Math.max(0, Math.min(1, (-x - 0.4) / 0.6));
        return above + Math.min(-x, 0.4) + 0.6 * (f - f * f * f + 0.5 * f * f * f * f);
    }

    /**
     * Spray density by age (model seconds after the front): rises behind the spray wall lagging the front by
     * {@link WaterModel#SPRAY_LAG}, then thins e-fold over {@link #SPRAY_S}; 0 before that and after {@link #GONE}.
     */
    static double sprayEnvelope(double ageS) {
        if (ageS <= WaterModel.SPRAY_LAG) return 0;
        double e = smooth(WaterModel.SPRAY_LAG, WaterModel.SPRAY_LAG + 2.5, ageS) * Math.exp(-ageS / SPRAY_S);
        return e < GONE ? 0 : e;
    }

    /**
     * Spray top by age (model seconds), in units of stripping height {@code from}: torn crests rise to stripping
     * height ({@link WaterModel#sprayHeight}); large drops settle, lowering the top to {@link #SPRAY_SINK} of it. Its own
     * height, not the dust layer's: spray is lower than dust and does not rise over heated ground.
     */
    static double sprayTop(double from, double ageS) {
        return from * (SPRAY_SINK + (1 - SPRAY_SINK) * Math.exp(-Math.max(ageS, 0) / SPRAY_S));
    }

    /**
     * Base surge by radius ({@code u} — fraction of its radius): denser roller at the edge, thinner toward the center, fading beyond the edge
     * (like its billows: a ring from half-radius to edge, denser at the edge).
     */
    static double surgeProfile(double u) {
        return (0.35 + 0.65 * smooth(0.2, 0.85, u)) * (1 - smooth(0.9, 1.05, u));
    }

    /** Base-surge top by radius, fraction of its height: roller higher at edge, lower toward center. */
    static double surgeTop(double u) {
        return 0.55 + 0.45 * smooth(0.3, 0.95, u);
    }

    /** Extinction 1/m → 1/block (one block = 1/scale meter). */
    private double perBlock(double sigmaM) {
        return sigmaM / d.scale();
    }

    /** Node i real seconds at {@code ticks} since detonation (client ticks): from front arrival, for haze and fires. */
    private double age(int i, double ticks) {
        return (ticks - arrival[i]) / 20.0;
    }

    /** Node i model seconds at {@code ticks}: from game-front arrival, dust and spray age like wall head, on the motion age. */
    private double seconds(int i, double ticks) {
        return (air(ticks) - arrival[i]) / (20.0 * d.scale());
    }

    /** Node i seconds of the motion age at {@code ticks} since front arrival: what falls from the air (ash, paper). */
    private double fallAge(int i, double ticks) {
        return (air(ticks) - arrival[i]) / 20.0;
    }

    /**
     * Share of node i dust in the table (pall) versus wall head at {@code ticks}: dust younger than the local positive
     * phase is head; hand over to pall over half a phase ({@link BlastWall#handoff}). No dust where the fireball touches ground
     * ({@link FireballModel#groundRadius}, as for head — {@link BlastWall#underBall}): the ball is there; pall appears
     * from beneath as it rises.
     */
    private double pallShare(int i, double ticks) {
        double t = air(ticks) / (20.0 * d.scale());
        if (d.metres(radius(i)) < FireballModel.groundRadius(t, Math.max(0, d.hobMetres()), d.yieldKt(), d.surface())) return 0;
        return 1 - BlastWall.handoff(seconds(i, ticks) / columns[i].positive());
    }

    /**
     * Node i dust: ground extinction (1/block) is layer optical depth ({@link DustModel.Column#depth}) divided by its column (0.548 of top),
     * excluding dust still in the wall head; layer top (blocks).
     */
    void dust(int i, double ticks, double[] out) {
        double age = seconds(i, ticks), depth = columns[i].depth(age);
        out[1] = Math.max(d.blocks(columns[i].height(age)), MIN_TOP_BLOCKS);
        // profile column is column(0) of top: vertical optical depth exactly matches the layer, even at minimum top
        out[0] = depth < GONE_DEPTH ? 0 : depth / (column(0) * out[1]) * pallShare(i, ticks);
    }

    /**
     * Node i spray over water: water-level extinction (1/block; where water lies beneath pall, excluding spray still in wall head),
     * spray top (blocks, {@link #sprayTop}). Separate layer: spray
     * does not mix with dust and is lower.
     */
    void spray(int i, double ticks, double[] out) {
        double age = seconds(i, ticks);
        out[0] = spray[i] <= 0 ? 0 : perBlock(SIGMA_SPRAY) * spray[i] * sprayEnvelope(age) * pallShare(i, ticks);
        out[1] = Math.max(sprayTop(sprayFrom[i], age), 1);
    }

    /** Dust over ground with hard share {@code hard} relative to soil at node i. */
    double soil(int i, double hard) {
        return 1 + hard * (paved[i] - 1);
    }

    /**
     * Base surge at {@code ticks} since detonation: into {@code out}, radius and top (blocks), extinction in its
     * densest part (1/block; radial profile — {@link #surgeProfile}, top — {@link #surgeTop}). Same laws and clock as the
     * column it falls from (model seconds, {@link WaterModel}); density × degree of "water burst"; absent below
     * {@link #GONE}. Underlying surface does not matter: water lofted at ground zero. False — no surge ({@code out}
     * zeroed).
     */
    public boolean surge(double ticks, double[] out) {
        out[0] = out[1] = out[2] = 0;
        if (wet <= 0 || ticks <= 0) return false;
        double t = air(ticks) / (20 * d.scale()), y = d.yieldKt();
        double a = WaterModel.surgeDensity(t, y) * wet, r = WaterModel.surgeRadius(t, y);
        if (a < GONE || r <= 0) return false;
        out[0] = d.blocks(r);
        out[1] = Math.max(MIN_TOP_BLOCKS, d.blocks(WaterModel.surgeHeight(t, y)));
        out[2] = perBlock(SIGMA_SURGE) * a;
        return true;
    }

    /**
     * Fraction of {@link #drift} for node i dust at {@code ticks}: dust age divided by time since detonation — wind carries it
     * from front arrival. At the front, 0: newly lofted dust stays where it was lofted — pall edge and dust-wall head
     * follow the server front (sound, shake, knockback, debris) in every direction from ground zero, including downwind.
     */
    double share(int i, double ticks) {
        double m = air(ticks);
        return m <= 0 ? 0 : Math.max(0, Math.min(1, (m - arrival[i]) / m));
    }

    /**
     * Source of dust and spray at point (dx, dz) from ground zero (blocks) at {@code ticks}: point minus their
     * drift ({@link #share} uses the point's own node: fraction varies over the front travel distance; drift is orders of magnitude shorter).
     * {@code out} receives x, z.
     */
    public void source(double dx, double dz, double ticks, double[] out) {
        drift(ticks, out);
        double k = share(bin(Math.hypot(dx, dz)), ticks);
        out[0] = dx - out[0] * k;
        out[1] = dz - out[1] * k;
    }

    /**
     * Node i of the fire zone's smoke: its extinction at full strength (1/block: the fire share once the
     * front has passed, the parcel read widened at its shift), and height (blocks; no lower than eventual dust top). The haze
     * at a point is this extinction × its parcel's strength ({@link Band}, {@link #layers}).
     */
    void haze(int i, double ticks, double[] out) {
        out[0] = age(i, ticks) > 0 ? perBlock(SIGMA_HAZE) * fire[i] : 0;
        // the haze top climbs with the smoke columns that feed it (FireStorm.risen from the flash)
        out[1] = Math.max(ceiling[i], hazeTop() * FireStorm.risen(clockSeconds(ticks), hazeTopM(d.yieldKt())));
    }

    /**
     * The smoke parcels along the wind at one moment ({@link SmokeParcels}): strength per node (travel j/(BINS − 1) of
     * {@code length}, blocks), the axis length, and the first and last drawn node (−1: none).
     */
    record Band(double ticks, float[] carried, double length, int first, int last) {
        boolean drawn() {
            return last >= 0;
        }

        /** Travel of node j's parcel past the fire zone's downwind edge, blocks. */
        double at(int j) {
            return length * j / (BINS - 1);
        }

        /** Strength of the parcel that has travelled {@code along} blocks, linear between nodes. */
        double strength(double along) {
            if (length <= 0) return carried[0];
            double x = Math.max(0, Math.min(1, along / length)) * (BINS - 1);
            int j = Math.min((int) x, BINS - 2);
            return carried[j] + (x - j) * (carried[j + 1] - carried[j]);
        }
    }

    /** The last {@link Band} built (frames and tick readers ask at a few moments; each build is 128 law readings). */
    private volatile Band band;

    /** The smoke parcels at {@code ticks} real client ticks since detonation. */
    Band band(double ticks) {
        Band b = band;
        if (b != null && b.ticks == ticks) return b;
        float[] v = new float[BINS];
        int first = -1, last = -1;
        double length = 0;
        if (fireReach > 0) {
            SmokeParcels.Clock c = parcelClock.apply(ticks);
            length = d.blocks(smoke.length(c));
            for (int j = 0; j < BINS; j++) {
                v[j] = (float) smoke.carried(SmokeParcels.node(j, smoke.length(c)), c);
                if (v[j] > 0) {
                    if (first < 0) first = j;
                    last = j;
                }
            }
        }
        b = new Band(ticks, v, length, first, last);
        band = b;
        return b;
    }

    /** Widening of the parcel at shift {@code along} blocks ({@link SmokeParcels#widen}). */
    double widen(double along) {
        return smoke.widen(d.metres(along));
    }

    /** Fire light from below 0..1: the fires' flame from the flash to burning out ({@link FireStorm#flame} at the nominal peak). */
    double fireLight(double ticks) {
        return FireStorm.flame(clockSeconds(ticks), FireStorm.PEAK_S);
    }

    /** Fire light beneath mushroom 0..1 (at ground zero; {@link #fireLight}): 0 if no fire zone. */
    double fireBelow(double ticks) {
        return fireReach > 0 ? fireLight(ticks) : 0;
    }

    /**
     * Whether anything remains of pall at {@code ticks}: haze (smoke parcels), dust while the front crosses the
     * table and until settled everywhere (spray settles before dust), base surge.
     */
    public boolean visible(double ticks) {
        double m = air(ticks);
        return ticks > 0 && (fireReach > 0 && band(ticks).drawn() || m <= arrival[BINS - 1] || m < dustEnd || surge(ticks, new double[3]));
    }

    /**
     * Wind drift at {@code ticks} of material lofted at detonation, blocks (x, z), into {@code out}: full for base
     * surge, age fraction for dust and spray ({@link #share}).
     */
    public void drift(double ticks, double[] out) {
        double s = d.blocks(d.windSpeed()) * DRIFT * air(ticks) / 20.0;
        out[0] = Math.cos(d.windDir()) * s;
        out[1] = Math.sin(d.windDir()) * s;
    }

    /**
     * Maximum ground reach from ground zero of pall at {@code ticks}, blocks: table (or base surge if
     * wider), dust drift (until dust settles or while surge rolls — nothing to drift afterward), and the haze near the fires
     * ({@link #MAP_DOWNWIND}) in any direction.
     * Terrain map beneath pall ({@link PallGround}).
     */
    public double extent(double ticks) {
        double[] s = new double[3];
        boolean surge = surge(ticks, s);
        double m = air(ticks);
        return atSource(ticks, surge, s) + d.blocks(d.windSpeed()) * DRIFT * (surge ? m : Math.min(m, dustEnd)) / 20.0;
    }

    /**
     * {@link #extent} without drift: table (or base surge if wider) and the haze near the fires — pall at its own source, where
     * it was lofted. Terrain map beneath pall ({@link PallGround}) covers this and the camera, not the full drift.
     */
    public double sourceExtent(double ticks) {
        double[] s = new double[3];
        return atSource(ticks, surge(ticks, s), s);
    }

    private double atSource(double ticks, boolean surge, double[] s) {
        return (surge ? Math.max(reach, 1.05 * s[0]) : reach) + Math.min(MAP_DOWNWIND * fireReach, parcelLength(ticks));
    }

    /** Axis length of the smoke parcels at {@code ticks}, blocks ({@link SmokeParcels#length}). */
    public double parcelLength(double ticks) {
        return band(ticks).length;
    }

    /** Table edge (u — fraction of {@link #reach}): field fades toward it, zero beyond. */
    static double edge(double u) {
        return 1 - smooth(0.96, 1, u);
    }

    /**
     * Extinction at a point without noise (noise mean = 1), 1/block: dust and spray (wind-drifted since
     * lofting, {@link #source}; material from water where lofted), haze (smoke parcels; no fires over water at their source) and base surge — same as
     * the laws the matter engine draws. Point is ground distance from ground zero (dx, dz, blocks), height above ground
     * zero (blocks); {@code floorUp} — underlying terrain above ground zero (blocks, {@link PallGround} map):
     * above hills, layer starts at their slope; in valleys, at ground zero ({@link #profile}); {@code water} — water fraction beneath
     * pall ({@link PallGround}). Excludes wall head ({@link BlastWall#sigma}). For camera effects: sound, ash.
     */
    public double sigma(double dx, double dz, double above, double floorUp, double ticks, Water water) {
        double[] l = new double[LAYERS];
        layers(dx, dz, ticks, water, l);
        double h = above - Math.max(floorUp, 0);
        return l[0] * profile(h / l[2]) + l[1] * profile(h / l[7]) + l[3] * profile(h / l[4]) + l[5] * profile(h / l[6]);
    }

    /** Mist component of {@link #sigma}: spray and base surge, 1/block. */
    public double mist(double dx, double dz, double above, double floorUp, double ticks, Water water) {
        double[] l = new double[LAYERS];
        layers(dx, dz, ticks, water, l);
        double h = above - Math.max(floorUp, 0);
        return l[1] * profile(h / l[7]) + l[5] * profile(h / l[6]);
    }

    /**
     * Vertical pall optical depth above point (dx, dz), from {@code from} to {@code to} (blocks above ground zero,
     * {@code to} may be infinite): height integral of {@link #sigma}.
     */
    public double tau(double dx, double dz, double from, double to, double floorUp, double ticks, Water water) {
        if (!(to > from)) return 0;
        double[] l = new double[LAYERS];
        layers(dx, dz, ticks, water, l);
        double lift = Math.max(floorUp, 0), a = from - lift, b = to - lift;
        return l[0] * between(a, b, l[2]) + l[1] * between(a, b, l[7]) + l[3] * between(a, b, l[4]) + l[5] * between(a, b, l[6]);
    }

    /**
     * Vertical optical depth of the ground dust and spray over (dx, dz), ground to top, wall head and pall alike
     * ({@link #carpet}); without fire haze or base surge: what blankets the ground ({@code MushroomField.groundUnder}).
     */
    public double dustTau(double dx, double dz, double ticks, Water water) {
        double[] c = carpetScratch;
        carpet(dx, dz, ticks, water, c);
        return c[0] + c[2];
    }

    /** {@link #carpet} parameters (its readers run on the client thread): no new array per mushroom per frame. */
    private final double[] carpetScratch = new double[4], carpetAt = new double[2];

    /**
     * The ground layer over (dx, dz) from the law, into {@code out}: vertical optical depth of the dust (soil's share of the
     * ground, over hard ground only its debris dust) and its top (blocks), optical depth of the spray and its top. One layer
     * from the front inward: no split into wall head and pall.
     */
    private void carpet(double dx, double dz, double ticks, Water water, double[] out) {
        out[0] = out[2] = 0;
        out[1] = out[3] = 1;
        double[] w = carpetAt;
        source(dx, dz, ticks, w);
        double u = Math.hypot(w[0], w[1]) / reach;
        if (u >= 1) return;
        int i = bin(u * reach);
        double age = seconds(i, ticks);
        if (age <= 0) return;
        double wet = water.at(w[0], w[1]), e = edge(u);
        out[0] = columns[i].depth(age) * (1 - wet) * soil(i, water.hard(w[0], w[1])) * e;
        out[1] = Math.max(d.blocks(columns[i].height(age)), MIN_TOP_BLOCKS);
        out[3] = Math.max(sprayTop(sprayFrom[i], age), 1);
        out[2] = perBlock(SIGMA_SPRAY) * spray[i] * sprayEnvelope(age) * wet * e * column(0) * out[3];
    }

    /** Optical depth of the ground dust at the stem foot from above: 3 % of the light passes ({@link #footLayer}). */
    static final double FOOT_DEPTH = 3.5;

    /**
     * The dust layer the stem foot rises from, {@code r} blocks from ground zero, averaged over four sides (wind drift
     * shifts the layer): the law's ground layer ({@link #carpet}), extinction 1/block ({@code out[0]}; at height ×
     * {@link #profile}), and its top, blocks ({@code out[1]}; weighted by extinction fractions). No layer — 0 and 1. Inflow turns
     * it into the stem ({@code MushroomField.foot}).
     * <p>
     * presentation: the dust's depth is held softly under {@link #FOOT_DEPTH}. The bare law at the wall (30–1500) is tens of times
     * denser than the stem, and its inflow would raise a bell hundreds of metres high around it; past the hold the layer is
     * opaque either way.
     */
    public void footLayer(double r, double ticks, Water water, double[] out) {
        double[] c = carpetScratch;
        double sigma = 0, top = 0;
        for (int k = 0; k < 4; k++) {
            double dx = k == 0 ? r : k == 1 ? -r : 0, dz = k == 2 ? r : k == 3 ? -r : 0;
            carpet(dx, dz, ticks, water, c);
            double dust = held(c[0]) / (column(0) * c[1]), mist = c[2] / (column(0) * c[3]);
            sigma += dust + mist;
            top += dust * c[1] + mist * c[3];
        }
        out[0] = sigma / 4;
        out[1] = sigma > 0 ? top / sigma : 1;
    }

    /** Depth tau held softly under {@link #FOOT_DEPTH} (thin layers unchanged). */
    static double held(double tau) {
        double x = Math.pow(tau / FOOT_DEPTH, 8);
        return Double.isInfinite(x) ? FOOT_DEPTH : tau / Math.pow(1 + x, 0.125);
    }

    /**
     * Height integral of {@link #profile} from a to b (blocks) for a layer of height top (blocks): Simpson separately below and above
     * ground (a kink there), more accurate than {@link #column} approximation (error of tens of percent for a thin layer below eye).
     */
    private static double between(double a, double b, double top) {
        double lo = Math.max(a / top, -1), hi = Math.min(b / top, 1);
        return top * (simpson(lo, Math.min(hi, 0)) + simpson(Math.max(lo, 0), hi));
    }

    private static double simpson(double lo, double hi) {
        if (!(hi > lo)) return 0;
        int n = 32;
        double h = (hi - lo) / n, sum = profile(lo) + profile(hi);
        for (int k = 1; k < n; k++) sum += (k % 2 == 1 ? 4 : 2) * profile(lo + k * h);
        return sum * h / 3;
    }

    /** Number of values in {@link #layers}. */
    private static final int LAYERS = 8;

    /**
     * Pall layers over point (dx, dz) — ground extinction (1/block; at height × {@link #profile} of top fraction) and top
     * (blocks), into {@code out}: dust, spray, dust top, haze, haze top, base surge, surge top, spray top. Absent layer:
     * extinction 0, top 1.
     */
    private void layers(double dx, double dz, double ticks, Water water, double[] out) {
        out[0] = out[1] = out[3] = out[5] = 0;
        out[2] = out[4] = out[6] = out[7] = 1;
        double[] w = new double[2], v = new double[4];
        source(dx, dz, ticks, w);
        double lx = w[0], lz = w[1], ud = Math.hypot(lx, lz) / reach;
        if (ud < 1) {
            int i = bin(ud * reach);
            dust(i, ticks, v);
            double sd = v[0], topD = v[1];
            spray(i, ticks, v);
            double e = edge(ud), wet = sd + v[0] > 0 ? water.at(lx, lz) : 0;
            out[0] = sd * (1 - wet) * e * (sd > 0 ? soil(i, water.hard(lx, lz)) : 1);
            out[1] = v[0] * wet * e;
            out[2] = Math.max(topD, 1);
            out[7] = Math.max(v[1], 1);
        }
        if (fireReach > 0) {
            // the smoke parcel over the point: the fire zone's haze shifted downwind and widened, at its strength
            Band b = band(ticks);
            double ux = Math.cos(d.windDir()), uz = Math.sin(d.windDir());
            // the band's axis abreast of the point; the newest parcel over it, by its travel past the zone's downwind edge
            double down = dx * ux + dz * uz, along = Math.max(0, Math.min(b.length, down));
            double travel = Math.max(0, Math.min(b.length, down - fireReach)), widen = widen(travel);
            double sx = (dx - ux * along) / widen, sz = (dz - uz * along) / widen, uh = Math.hypot(sx, sz) / reach;
            if (uh < 1) {
                haze(bin(uh * reach), ticks, v);
                double carried = b.strength(travel);
                if (v[0] > 0 && carried > 0) {
                    out[3] = v[0] * carried * (1 - water.at(sx, sz)) * edge(uh);
                    out[4] = Math.max(v[1], 1);
                }
            }
        }
        double[] s = new double[3];
        if (surge(ticks, s)) {
            drift(ticks, w);
            double u = Math.hypot(dx - w[0], dz - w[1]) / s[0];
            out[5] = s[2] * surgeProfile(u);
            out[6] = Math.max(s[1] * surgeTop(u), 1);
        }
    }

    /**
     * Ash falling to ground at a point, 0..1 ({@code NukeAsh}): from settling dust, proportional to what settles out
     * ({@link DustModel.Column#fallout}, full strength at {@link #ASH_FULL}), from 15–60 s after the wave; from fire haze
     * from the smoke parcels (sparser as they thin). No ash from spray or fog over water: material follows water where it was
     * lofted ({@code water}, as in {@link #sigma}).
     */
    public double ashRate(double dx, double dz, double ticks, Water water) {
        double[] w = new double[2];
        source(dx, dz, ticks, w);
        double ash = 0;
        double lx = w[0], lz = w[1], ud = Math.hypot(lx, lz) / reach;
        if (ud < 1) {
            int i = bin(ud * reach);
            double age = seconds(i, ticks);
            if (columns[i].depth(age) >= GONE_DEPTH) {
                ash = Math.min(1, columns[i].fallout(age) / ASH_FULL) * smooth(15, 60, fallAge(i, ticks)) * edge(ud);
                if (ash > 0) ash *= 1 - water.at(lx, lz);
            }
        }
        if (fireReach > 0) {
            Band b = band(ticks);
            double ux = Math.cos(d.windDir()), uz = Math.sin(d.windDir());
            // the band's axis abreast of the point; the newest parcel over it, by its travel past the zone's downwind edge
            double down = dx * ux + dz * uz, along = Math.max(0, Math.min(b.length, down));
            double travel = Math.max(0, Math.min(b.length, down - fireReach)), widen = widen(travel);
            double sx = (dx - ux * along) / widen, sz = (dz - uz * along) / widen, uh = Math.hypot(sx, sz) / reach;
            if (uh < 1) {
                int i = bin(uh * reach);
                double haze = age(i, ticks) > 0 ? 0.8 * fire[i] * b.strength(travel) * edge(uh) : 0;
                if (haze > ash) ash = Math.max(ash, haze * (1 - water.at(sx, sz)));
            }
        }
        return Math.min(1, ash);
    }

    /**
     * Paper-scrap fraction in ash 0..1: where the wave collapsed houses (destruction from 0.3), in its first minutes (paper falls
     * near houses, without drift); no houses on water — water at the same point ({@code water}).
     */
    public double paperRate(double dx, double dz, double ticks, Water water) {
        double r = Math.hypot(dx, dz);
        if (r >= reach) return 0;
        int i = bin(r);
        double age = fallAge(i, ticks);
        double paper = smooth(0.3, 0.7, destroyed[i]) * smooth(5, 20, age) * (1 - smooth(120, 300, age));
        return paper <= 0 ? 0 : paper * (1 - water.at(dx, dz));
    }

    private int bin(double r) {
        return Math.min(BINS - 1, Math.max(0, (int) (r / reach * BINS)));
    }

    static double smooth(double e0, double e1, double x) {
        double f = Math.max(0, Math.min(1, (x - e0) / (e1 - e0)));
        return f * f * (3 - 2 * f);
    }
}
