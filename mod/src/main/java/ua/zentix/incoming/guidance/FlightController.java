package ua.zentix.incoming.guidance;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.strike.WeaponSpec;

/**
 * Orientation and turning of a guided airframe ({@code docs/design/flight-control.md}): guidance asks for a turn,
 * the airframe limits it. Degrees in Minecraft convention: yaw 0 = +Z (south), increasing toward -X (west); pitch
 * > 0 means nose down; the path follows the nose.
 * <ul>
 * <li>Pitch plane: the commanded pitch rate becomes a normal acceleration v·ω, limited to the envelope's
 * {@link WeaponSpec.Envelope#accel} pulling and {@link WeaponSpec.Envelope#push} pushing, reached with its response
 * lag and no faster than the load onset rate ({@link WeaponSpec.Envelope#respond}); pitch rate = a / v, so the pitch
 * acceleration stays within jerk / v.</li>
 * <li>Horizontal turn: the commanded turn rate becomes a lateral acceleration within what the pitch plane leaves of
 * the limit, reached with the response lag like the pitch plane's. A bank-to-turn airframe rolls its lift onto the
 * commanded acceleration, tan φ = a_lat / (g·cos γ − a_n) in the flight-path frame within ±90° (a level coordinated turn:
 * tan φ = a / g, Beard and McLain, Small Unmanned Aircraft, eq. 9.15), no faster than the roll rate, and the path
 * turns with what the roll gives, (g·cos γ − a_n)·tan φ: path and roll are one. A skid-to-turn airframe takes the
 * lateral acceleration without rolling ({@link WeaponSpec.Steering}). Near a vertical path the heading turns like a
 * roll about the path, no faster than the roll rate.</li>
 * <li>Guidance loops run a fixed multiple of the response time slower than the airframe ({@link #COURSE},
 * {@link #PATH}): successive loop closure, so every weapon's turns follow from its own response time.</li>
 * </ul>
 */
public final class FlightController {
    /** Heading loop time constant in response times: ω = error / (3τ) (outer loop, damping ≈ 0.87 with the bank lag). */
    public static final double COURSE = 3;
    /** Flight-path loop time constant in response times: pitch rate = error / (3τ). */
    public static final double PATH = 3;
    /** Altitude loop time constant in flight-path loop times: climb = height error / (v · 2·3τ) (damping ≈ 0.7). */
    public static final double HEIGHT = 2;
    /**
     * Proportional navigation constant of the dive (Zarchan, Tactical and Strategic Missile Guidance, ch. 2: 3–5):
     * a = N·v²·sin ε / D, ε the angle between nose and target line, D the range. The arc through the target asks
     * for 2·v²·sin ε / D; N = 3 front-loads the turn, so the demand falls as the dive goes on.
     */
    public static final double NAVIGATION = 3;

    /** Nose pitch limit, degrees either way: the path never turns past vertical. */
    public static final float MAX_PITCH = 89;

    private static final double G = Ballistics.GRAVITY;
    /** Ticks of a roll-out looked ahead at most ({@link #rollOut}). */
    private static final int ROLL_OUT = 100;

    private float yaw;
    private float pitch;
    /** The pitch {@link #cosPitch} was last asked for, and its cosine: a turn flown ahead asks three times a tick at one pitch. */
    private float cosOf = Float.NaN;
    private double cos;
    /** Bank, degrees, > 0 rolled toward increasing yaw ({@link #bank()}). */
    private float bank;
    /** Roll of the last tick, degrees: what an airframe with inertia in roll goes on from ({@link WeaponSpec.Envelope#rollToward}). */
    private double rolling;
    /** Normal acceleration in the pitch plane, blocks/tick², > 0 pitching nose down. */
    private double normal;
    /** Fin slew rate, °/tick ({@link #finPitch}); NaN until the fins steer (after a load: derived from {@link #normal}). */
    private double finRate = Double.NaN;
    /**
     * Envelope of the dive in progress ({@link #arcPitch}), flown in both planes until it is handed over ({@link #flown});
     * null outside a dive.
     */
    @Nullable
    private WeaponSpec.Envelope dive;
    /** Lateral acceleration the airframe has built up, blocks/tick², > 0 toward increasing yaw. */
    private double lateral;
    /** Heading change of the last tick, degrees (for the model and tests). */
    private float yawRate;

    public FlightController(float yaw, float pitch) {
        this.yaw = yaw;
        this.pitch = pitch;
    }

    /** Copy with identical angles, bank and acceleration: simulate turns ahead without touching the projectile. */
    public FlightController copy() {
        FlightController c = new FlightController(yaw, pitch);
        c.bank = bank;
        c.rolling = rolling;
        c.normal = normal;
        c.finRate = finRate;
        c.dive = dive;
        c.lateral = lateral;
        c.yawRate = yawRate;
        return c;
    }

    public float yaw() {
        return yaw;
    }

    public float pitch() {
        return pitch;
    }

    /** Bank, degrees (> 0 rolled toward increasing yaw, the way a level turn that way banks): the model's roll. */
    public float bank() {
        return bank;
    }

    /** Heading change of the last tick, °/tick. */
    public float yawRate() {
        return yawRate;
    }

    /**
     * The turn flown, as the bank of the level coordinated turn that turns the heading this fast at
     * {@code horizontalSpeed}, degrees (> 0 toward increasing yaw): atan(v_h·ψ̇ / g). The roll-in still to come
     * ({@link WeaponSpec.Envelope#onset(double, double)}) starts from it; the roll itself differs for the same turn
     * under a pull or a push, and a skid-to-turn airframe does not roll.
     */
    public double turnBank(double horizontalSpeed) {
        return Math.toDegrees(Math.atan(horizontalSpeed * Math.toRadians(yawRate) / G));
    }

    /** Normal acceleration in the pitch plane, blocks/tick² (> 0 nose down). */
    public double normal() {
        return normal;
    }

    /** Pitch rate the present acceleration flies at {@code speed}, °/tick (> 0 nose down). */
    public double pitchRate(double speed) {
        return Math.toDegrees(normal / Math.max(speed, WeaponSpec.MIN_SPEED));
    }

    public void set(float yaw, float pitch) {
        this.yaw = wrapDegrees(yaw);
        this.pitch = Mth.clamp(pitch, -MAX_PITCH, MAX_PITCH);
    }

    /** Nose direction (unit vector). */
    public Vec3 forward() {
        return Vec3.directionFromRotation(pitch, yaw);
    }

    /**
     * Pitch: commanded rate → normal acceleration v·ω within {@code e} (pulling up to the load, pushing up to
     * {@link WeaponSpec.Envelope#push}), reached with its lag and onset rate ({@link WeaponSpec.Envelope#respond});
     * pitch turns by a / v.
     *
     * @param commandRate desired pitch rate, °/tick (> 0 nose down)
     * @param speed       blocks/tick
     */
    public void steerPitch(double commandRate, double speed, WeaponSpec.Envelope e) {
        double v = Math.max(speed, WeaponSpec.MIN_SPEED);
        double push = e.push(pitch);
        double command = Mth.clamp(v * Math.toRadians(commandRate), -e.accel(), push);
        // Never outside the envelope: a dive hands over only once its acceleration fits the next one (flown), and a caller
        // passing another envelope directly gets the present acceleration cut to it.
        normal = Mth.clamp(e.respond(normal, command), -e.accel(), push);
        float next = (float) (pitch + Math.toDegrees(normal / v));
        pitch = Mth.clamp(next, -MAX_PITCH, MAX_PITCH);
        // At the stop nothing turns further: no acceleration winds up against it.
        if (pitch != next) normal = 0;
    }

    /**
     * Hold pitch {@code target}: rate = error / ({@link #PATH} response times), within the envelope flown ({@link #flown}).
     */
    public void holdPitch(double target, double speed, WeaponSpec.Envelope e) {
        WeaponSpec.Envelope use = flown(e);
        steerPitch((target - pitch) / (PATH * use.lag()), speed, use);
    }

    /** Whether a dive envelope is flown ({@link #flown}). */
    boolean diving() {
        return dive != null;
    }

    /**
     * The envelope the airframe flies when guidance asks for {@code next}: one envelope at a time, in both planes (load,
     * push, lag, steering). A dive in progress ({@link #arcPitch}) keeps its own, whatever ends it (a cancelled dive, a
     * retarget, a pop-up), until it can hand over to {@code next} without a jump: the nose is level, so the airframe
     * pulls out of the dive with the load it dived with (the cruise load from 18° down at 10 blocks/tick needs some 28
     * blocks of height: a missile retargeted 100 blocks before its aim met the ground), and the acceleration it flies
     * fits {@code next}: the pitch plane's within its load and push, the lateral one within the turn its steering gives
     * from the present roll, a bank-to-turn airframe's within one tick of its roll rate. A handover before the
     * acceleration fits cuts the pull-out to the next envelope's limit in one tick (a Shahed from −5.3 g to its 2 g)
     * while the turn and the roll already fly the other law ({@code ManeuverLawTest.cancelledDiveHandsOverWhole}).
     */
    public WeaponSpec.Envelope flown(WeaponSpec.Envelope next) {
        if (dive == null || dive.equals(next)) return next;
        if (handsOver(next)) {
            dive = null;
            return next;
        }
        return dive;
    }

    /** The envelope {@link #flown} would fly for {@code next}, without handing over: for tests of the turn ahead. */
    public WeaponSpec.Envelope flying(WeaponSpec.Envelope next) {
        if (dive == null || dive.equals(next) || handsOver(next)) return next;
        return dive;
    }

    /** The dive in progress can hand over to {@code next} without a jump ({@link #flown}). */
    private boolean handsOver(WeaponSpec.Envelope next) {
        return pitch <= 0 && fits(next);
    }

    /** The turn flown now lies within {@code e}, to a tick of its roll: a gentler envelope takes over without cutting the turn in one tick. */
    public boolean within(WeaponSpec.Envelope e) {
        return Math.abs(normal) <= e.accel() && Math.abs(bank) <= Math.abs(rollFor(left(e), lift())) + e.roll();
    }

    /** The present accelerations lie within {@code e}, as its steering flies them from the present roll. */
    private boolean fits(WeaponSpec.Envelope e) {
        if (Math.abs(normal) > e.accel() || normal > e.push(pitch)) return false;
        double left = left(e);
        if (Math.abs(lateral) > left) return false;
        if (e.steering() == WeaponSpec.Steering.SKID) return true;
        double lift = lift(), side = lift * Math.tan(Math.toRadians(bank));
        return Math.abs(lateral - side) <= Math.abs(lift) * Math.tan(Math.toRadians(e.roll()));
    }

    /**
     * Dive at a point: proportional navigation in the pitch plane, a = {@link #NAVIGATION}·v²·sin(λ − θ)/D (λ the
     * line's pitch, θ the nose's, D the range): gentle far out, firm near the target, within the dive envelope.
     * <p>
     * Since λ̇ = v·sin(λ − θ)/D, this is θ̇ = N·λ̇, and the path meets the point at (N·λ − θ)/(N − 1) (Zarchan ch. 2;
     * the N = 2 arc ends at 2λ − θ). A steep line whose path would end past the stop {@link #MAX_PITCH}: the dive flies
     * the arc that turns vertical right over the point instead, radius h / (1 − sin θ) at horizontal range h, so
     * a = v²·(1 − sin θ)/h. Proportional navigation there would aim beyond vertical: the nose stops at the limit with
     * the point drifting behind it, and its early pull drops the path onto a roof the dive was committed over
     * ({@code DroneDiveTest}). A dive committed over an obstacle ({@code overObstacle}) tests the N = 2 arc, the path
     * that stays highest and ends steepest, so it turns vertical over a roof edge just before the point; an open dive
     * tests its own path: testing the N = 2 arc there sent every dive under a line steeper than 45° into the vertical
     * arc, onto the stop at full rate (a Lancet from its orbit: 5.9°/tick into 89°).
     */
    public void arcPitch(double losPitch, double speed, double distance, WeaponSpec.Envelope e) {
        arcPitch(losPitch, speed, distance, e, false);
    }

    /** {@link #arcPitch(double, double, double, WeaponSpec.Envelope)} for a dive committed over an obstacle or not. */
    public void arcPitch(double losPitch, double speed, double distance, WeaponSpec.Envelope e, boolean overObstacle) {
        arcPitch(losPitch, speed, distance, e, overObstacle, 0);
    }

    /**
     * {@link #arcPitch(double, double, double, WeaponSpec.Envelope, boolean)} with the nose taken {@code turning}° further
     * down in the error, where the acceleration still lagging behind its command leaves it ({@link #lineDive}).
     */
    private void arcPitch(double losPitch, double speed, double distance, WeaponSpec.Envelope e, boolean overObstacle, double turning) {
        dive = e;
        double v = Math.max(speed, WeaponSpec.MIN_SPEED);
        double n = overObstacle ? 2 : NAVIGATION, a;
        if (distance <= v * e.lag()) {
            // Within one response time of the target the airframe can no longer follow a new command: the guidance
            // holds its acceleration (blind range, Zarchan ch. 2). The plain lag here and in the gain floor below: the
            // terminal corrections are small, within the onset rate's reach (Envelope.delay), where the response is the lag.
            a = normal;
        } else if ((n * losPitch - pitch) / (n - 1) > MAX_PITCH) {
            double h = distance * Math.cos(Math.toRadians(losPitch)), bend = v * v * (1 - Math.sin(Math.toRadians(pitch)));
            // Turn anticipation: a load still to build at the onset rate (Envelope.delay beyond the lag) reaches the
            // path that much later, so the arc is planned from where it then starts; planned from here, a Shahed
            // forced over a roof 12 blocks before its point turned vertical past the roof edge into it.
            double ramp = e.delay(Math.max(0, bend / Math.max(h, 1.0) - normal)) - e.lag();
            a = bend / Math.max(h - v * Math.cos(Math.toRadians(pitch)) * ramp, 1.0);
        } else {
            // The gain stops growing within N response times: proportional navigation's command changes on the time
            // scale t_go / N, faster there than the airframe follows, and a gain still growing as 1/D drives the nose
            // past the line and back up in the last ticks.
            a = NAVIGATION * v * v * Math.sin(Math.toRadians(losPitch - pitch - turning)) / Math.max(distance, NAVIGATION * v * e.lag());
        }
        steerPitch(Math.toDegrees(a / v), speed, e);
    }

    /**
     * Dive onto a line through the aim at {@code arrival}° below the horizon (impact-angle control): the arc tangent to
     * the path and to the line, flown at a = v²/r with r = (h·sin ι − y·cos ι) / (1 − cos(ι − θ)) (h, y the horizontal
     * range and the height above the aim, ι the arrival angle, θ the path angle), turns the path onto the line; once on
     * it, proportional navigation ({@link #arcPitch}) holds the line to the aim. The arc is the fillet of Beard and
     * McLain's straight-line path following (Small Unmanned Aircraft, ch. 10–11), the line the approach of
     * impact-angle-constrained guidance (Ryoo, Cho and Tahk, "Optimal Guidance Laws with Terminal Impact Angle
     * Constraint", J. Guidance, Control, and Dynamics 28(4), 2005). The arc is planned from the state the
     * acceleration still lagging behind its command leaves (turn anticipation, as for the fillets): planned from the
     * present state, the path crosses the line with the nose a lag's turn short of it, and proportional navigation
     * swings it past the line and back up; proportional navigation on the line takes its error from that state too. A path already at or below the line's angle, or above the line, dives by proportional navigation.
     */
    public void lineDive(double horizontal, double height, double arrival, double losPitch, double distance, double speed,
                         WeaponSpec.Envelope e) {
        double v = Math.max(speed, WeaponSpec.MIN_SPEED);
        // Turn anticipation: the acceleration lags its command, so the arc is planned from where the present
        // acceleration, easing off with the response, leaves the nose and the path (Envelope.coast ticks of it at the
        // present rate).
        double coast = e.coast(Math.max(0, normal));
        double turned = Math.toDegrees(Math.max(0, normal) / v) * coast;
        double mid = Math.toRadians(pitch + turned / 2), th = Math.toRadians(pitch + turned), io = Math.toRadians(arrival);
        double h = horizontal - v * coast * Math.cos(mid), y = height - v * coast * Math.sin(mid);
        double bend = 1 - Math.cos(io - th);
        double r = bend > 1e-9 ? (h * Math.sin(io) - y * Math.cos(io)) / bend : Double.POSITIVE_INFINITY;
        if (pitch + turned < arrival && r > 0) {
            dive = e;
            steerPitch(Math.toDegrees(v / r), speed, e);
        } else {
            arcPitch(losPitch, speed, distance, e, false, turned);
        }
    }

    /**
     * The arrival line an arc of radius {@code radius} turning the path down from pitch {@code pitch} reaches: the
     * line through the aim ({@code horizontal} ahead, {@code height} below) tangent to that circle. Returns {angle
     * below the horizon, degrees; length of the line from the tangent point to the aim, blocks}, or null when the aim
     * lies inside the circle.
     */
    @Nullable
    public static double[] arrivalLine(double horizontal, double height, double pitch, double radius) {
        double th = Math.toRadians(pitch);
        // Target at the origin, x toward it, y up; the circle's centre lies a radius below the path, nose-down side.
        double cx = -horizontal - radius * Math.sin(th), cy = height - radius * Math.cos(th);
        double rho = Math.hypot(cx, cy);
        if (rho <= radius) return null;
        double angle = Math.atan2(-cx, -cy) - Math.acos(radius / rho);
        return new double[]{Math.toDegrees(angle), Math.sqrt(rho * rho - radius * radius)};
    }

    /** Turn to heading {@code targetYaw}: rate = error / {@code ticks} (the heading loop's time constant). */
    public void steerYaw(double targetYaw, double ticks, double speed, WeaponSpec.Envelope e) {
        trackYaw(targetYaw, 0, ticks, speed, e);
    }

    /**
     * Curve heading: add error / {@code ticks} to {@code feedForward} (°/tick, how fast the curve itself turns, e.g.
     * v/R on an orbit). Without feed-forward, steady-turn heading lags and the craft drifts outward from the curve.
     */
    public void trackYaw(double targetYaw, double feedForward, double ticks, double speed, WeaponSpec.Envelope next) {
        WeaponSpec.Envelope e = flown(next);
        double vh = horizontalSpeed(speed);
        double err = wrapDegrees(targetYaw - yaw - rollOut(vh, e));
        double rate = feedForward + err / Math.max(ticks, 1);
        double left = left(e);
        build(Mth.clamp(vh * Math.toRadians(rate), -left, left), left, e);
        turn(vh, e);
    }

    /**
     * Heading an airframe slow in roll still turns while its wings come level from the present bank, degrees (turn anticipation, as in {@link
     * #lineDive}): the turn is ended by so much earlier. Without it the heading passes its mark and swings about it. 0 for one that takes up its roll at once.
     */
    private double rollOut(double horizontalSpeed, WeaponSpec.Envelope e) {
        if (Double.isInfinite(e.rollOnset()) || e.steering() == WeaponSpec.Steering.SKID) return 0;
        double left = left(e), lift = lift(), over = bank, rolls = rolling, turned = 0;
        for (int t = 0; t < ROLL_OUT && Math.abs(over) > 0.1; t++) {
            rolls = e.rollToward(rolls, -over);
            over += rolls;
            turned += Mth.clamp(lift * Math.tan(Math.toRadians(over)), -left, left);
        }
        return Math.toDegrees(turned / horizontalSpeed);
    }

    /** Heading the craft comes to with its wings brought level from now on, degrees ({@link #rollOut}). */
    public double headingLevelled(double speed, WeaponSpec.Envelope e) {
        return yaw + rollOut(horizontalSpeed(speed), e);
    }

    /** Level the wings: the turn eases off at the roll rate (leave heading alone directly above target). */
    public void settleYaw(double speed, WeaponSpec.Envelope next) {
        WeaponSpec.Envelope e = flown(next);
        build(0, left(e), e);
        turn(horizontalSpeed(speed), e);
    }

    /**
     * Lateral acceleration toward {@code command} with the response lag; a bank-to-turn airframe rolls toward the roll
     * that puts its lift on the commanded acceleration ({@link #rollFor}) at the roll rate, a skid-to-turn one stays
     * level.
     */
    private void build(double command, double left, WeaponSpec.Envelope e) {
        lateral = Mth.clamp(e.respond(lateral, command), -left, left);
        double target = e.steering() == WeaponSpec.Steering.SKID ? 0 : rollFor(lateral, lift());
        rolling = e.rollToward(rolling, target - bank);
        bank = (float) (bank + rolling);
    }

    /**
     * Lift the path needs in the vertical plane of the path, blocks/tick² (> 0 toward the top of a level airframe):
     * what holds the path against gravity, g·cos γ, plus the pull, minus the push ({@link #normal} > 0 is nose down).
     * Positive in cruise for a bank-to-turn airframe ({@link WeaponSpec.Envelope#push}).
     */
    private double lift() {
        return G * cosPitch() - normal;
    }

    /**
     * Roll that puts the lift on the commanded acceleration ({@link WeaponSpec.Steering#BANK}), degrees:
     * tan φ = a_lat / a_lift in the flight-path frame, within ±90° (Arrow's BTT-90: the lift line serves either way).
     * A level turn banks atan(a/g); a pull or a push alone rolls nothing. In cruise the push keeps the lift positive
     * ({@link WeaponSpec.Envelope#push}), so the roll never meets the lift's zero; the dive, whose pushover takes the
     * lift through it, steers skid-to-turn ({@link WeaponSpec.Handling#dive}).
     */
    static double rollFor(double lateral, double lift) {
        if (lateral == 0) return 0;
        if (lift == 0) return Math.copySign(90, lateral);
        return Math.toDegrees(Math.atan(lateral / lift));
    }

    /** Lateral acceleration the limit leaves: the pitch plane goes first (terrain), the turn gets the rest. */
    private double left(WeaponSpec.Envelope e) {
        return Math.sqrt(Math.max(0, e.accel() * e.accel() - normal * normal));
    }

    private double cosPitch() {
        if (pitch != cosOf) {
            cosOf = pitch;
            cos = Math.cos(Math.toRadians(pitch));
        }
        return cos;
    }

    private double horizontalSpeed(double speed) {
        return Math.max(speed * cosPitch(), WeaponSpec.MIN_SPEED);
    }

    /**
     * Turn: a bank-to-turn airframe turns with what its roll gives, the sideways share of the lift the pitch plane
     * takes, a_lift·tan φ (heading rate g·tan φ / v in a level coordinated turn); the lift stays positive, so a
     * reversing turn turns the old way until its roll passes level. A skid-to-turn airframe (and every dive) turns
     * with its lateral acceleration directly. Never faster than a roll about the path. A turn built up before the pitch plane took more of the limit turns only with
     * what is left ({@link #left}) while it eases off.
     */
    private void turn(double horizontalSpeed, WeaponSpec.Envelope e) {
        double left = left(e);
        double side = this.lateral;
        if (e.steering() == WeaponSpec.Steering.BANK) side = lift() * Math.tan(Math.toRadians(bank));
        double lateral = Mth.clamp(side, -left, left);
        double rate = Math.toDegrees(lateral / horizontalSpeed);
        yawRate = (float) Mth.clamp(rate, -e.roll(), e.roll());
        yaw = wrapDegrees(yaw + yawRate);
    }

    /**
     * Rocket-stage pitch program (booster pitch-over, ICBM ascent, bomb fins): not a winged airframe turning by
     * load, but a body slewed at a rate limit {@code maxRate} °/tick reached at {@code maxAccel} °/tick², toward
     * {@code commandRate}. The pitch-plane acceleration stays consistent ({@link #normal} = v·rate), so a guided
     * airframe taking over after the booster continues the same turn.
     */
    public void slewPitch(double commandRate, double speed, double maxRate, double maxAccel) {
        double v = Math.max(speed, WeaponSpec.MIN_SPEED);
        double rate = Math.toDegrees(normal / v);
        double w = Mth.clamp(commandRate, -maxRate, maxRate);
        rate += Mth.clamp(w - rate, -maxAccel, maxAccel);
        normal = v * Math.toRadians(rate);
        float next = (float) (pitch + rate);
        pitch = Mth.clamp(next, -MAX_PITCH, MAX_PITCH);
        if (pitch != next) normal = 0;
    }

    /**
     * Fin pitch slew of a falling bomb: as {@link #slewPitch}, but the fins hold their rate, °/tick, while the body
     * speeds up in the fall (fin authority grows with dynamic pressure); re-deriving it from {@link #normal} at the new
     * speed would bleed it away tick by tick and leave the bomb short of its steep terminal dive. Pitch stops at
     * {@link #MAX_PITCH} keeping the rate, so the nose stays at the stop.
     */
    public void finPitch(double commandRate, double speed, double maxRate, double maxAccel) {
        double v = Math.max(speed, WeaponSpec.MIN_SPEED);
        double rate = Double.isNaN(finRate) ? Math.toDegrees(normal / v) : finRate;
        double w = Mth.clamp(commandRate, -maxRate, maxRate);
        rate += Mth.clamp(w - rate, -maxAccel, maxAccel);
        finRate = rate;
        normal = v * Math.toRadians(rate);
        pitch = (float) Mth.clamp(pitch + rate, -MAX_PITCH, MAX_PITCH);
    }

    /** {@link #slewPitch} toward pitch {@code target}: rate = error × {@code gain}. */
    public void slewToPitch(double target, double gain, double speed, double maxRate, double maxAccel) {
        slewPitch((target - pitch) * gain, speed, maxRate, maxAccel);
    }

    /** Rocket-stage heading slew (bomb fins, no bank): rate = error × {@code gain} within {@code maxRate}, {@code maxAccel}. */
    public void slewYaw(double targetYaw, double gain, double maxRate, double maxAccel) {
        double w = Mth.clamp(wrapDegrees(targetYaw - yaw) * gain, -maxRate, maxRate);
        yawRate += (float) Mth.clamp(w - yawRate, -maxAccel, maxAccel);
        yaw = wrapDegrees(yaw + yawRate);
    }

    public void save(CompoundTag tag) {
        tag.putFloat("yaw", yaw);
        tag.putFloat("pitch", pitch);
        tag.putFloat("bank", bank);
        tag.putDouble("rolling", rolling);
        tag.putDouble("normal", normal);
        tag.putDouble("lateral", lateral);
        tag.putFloat("yaw_rate", yawRate);
        if (dive != null) {
            // An off-world flight goes on as a copy made from the save at every edge of ticking chunks: its dive keeps its envelope.
            CompoundTag d = new CompoundTag();
            d.putDouble("accel", dive.accel());
            d.putDouble("roll", dive.roll());
            d.putDouble("lag", dive.lag());
            d.putDouble("jerk", dive.jerk());
            d.putString("steering", dive.steering().name());
            d.putDouble("floor", dive.floor());
            d.putDouble("roll_onset", dive.rollOnset());
            tag.put("dive", d);
        }
    }

    /**
     * Saves from before the load-factor law have no bank or normal acceleration: they start level, easing in.
     */
    public void load(CompoundTag tag) {
        yaw = tag.getFloat("yaw");
        pitch = tag.getFloat("pitch");
        bank = tag.getFloat("bank");
        rolling = tag.getDouble("rolling");
        normal = tag.getDouble("normal");
        lateral = tag.getDouble("lateral");
        yawRate = tag.getFloat("yaw_rate");
        dive = null;
        if (tag.contains("dive")) {
            CompoundTag d = tag.getCompound("dive");
            // every dive steers skid-to-turn: a missing or unknown name reads as SKID
            WeaponSpec.Steering steering = WeaponSpec.Steering.BANK.name().equals(d.getString("steering")) ? WeaponSpec.Steering.BANK
                    : WeaponSpec.Steering.SKID;
            // a save from before the onset rate: the lag alone
            double jerk = d.contains("jerk") ? d.getDouble("jerk") : Double.POSITIVE_INFINITY;
            dive = new WeaponSpec.Envelope(d.getDouble("accel"), d.getDouble("roll"), d.getDouble("lag"), jerk, steering, d.getDouble("floor"),
                    d.contains("roll_onset") ? d.getDouble("roll_onset") : Double.POSITIVE_INFINITY);
        }
    }

    /** Angle to a point: [yaw, pitch] in degrees. */
    public static float[] anglesTo(Vec3 from, Vec3 to) {
        double dx = to.x - from.x, dz = to.z - from.z, dy = to.y - from.y;
        double h = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90f;
        float pitch = (float) -(Mth.atan2(dy, h) * Mth.RAD_TO_DEG);
        return new float[]{wrapDegrees(yaw), pitch};
    }

    /**
     * {@link Mth#wrapDegrees(float)} to the last bit without its remainder for an angle within one turn, as nearly every
     * one here is: the remainder is a call out of compiled code and took half the autopilot's time.
     */
    static float wrapDegrees(float degrees) {
        float d = Math.abs(degrees) < 360 ? degrees : degrees % 360;
        if (d >= 180) d -= 360;
        if (d < -180) d += 360;
        return d;
    }

    /** {@link #wrapDegrees(float)} of a double. */
    static double wrapDegrees(double degrees) {
        double d = Math.abs(degrees) < 360 ? degrees : degrees % 360;
        if (d >= 180) d -= 360;
        if (d < -180) d += 360;
        return d;
    }
}
