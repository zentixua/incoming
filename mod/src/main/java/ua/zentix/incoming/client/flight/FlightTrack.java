package ua.zentix.incoming.client.flight;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.client.ClientWeaponSpec;
import ua.zentix.incoming.client.sound.Acoustics;
import ua.zentix.incoming.defense.InterceptorSpec;
import ua.zentix.incoming.entity.BunkerBusterEntity;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.entity.InterceptorEntity;
import ua.zentix.incoming.entity.StrikeProjectile;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.strike.Hearing;
import ua.zentix.incoming.strike.WeaponType;

import java.util.UUID;

/**
 * Client projectile flight history (by tick), shared by sound and distant visuals. Sound takes “retarded”
 * position and velocity; far view ({@code client.far.FarFlightView}) takes current position, model rotation and
 * trail path. Velocity is server-reported ({@link StrikeProjectile#velocity()}), not position difference by
 * client ticks: one server tick's packets arrive in the same or neighbouring client ticks, making that
 * difference alternate between zero and double. Recorded from entity while client has it, otherwise server
 * packets ({@link S2C.FarFlights}; intermediate ticks linearly between). Outlives entity: after explosion distant
 * listeners still hear engine for a while, and trail persists.
 */
public final class FlightTrack implements Acoustics.Path {
    /**
     * History ticks: sound travels to ear for at most {@link Hearing#MAX_DELAY} (server sends no path beyond
     * {@link Hearing#RANGE}), plus margin for uneven packet arrival.
     */
    private static final int CAPACITY = Hearing.MAX_DELAY + 64;
    /**
     * Longer data gap: the path between is unknown (left hearing range and came back) unless the samples on both sides agree
     * with a flight between them ({@link #flewThrough}); otherwise history restarts.
     */
    private static final int MAX_GAP = 8;
    /**
     * A gap's far sample lies within this share of the distance flown (plus {@link #BRIDGE_BLOCKS}) of where the near sample's and
     * its own velocities carry the near one over the flight time between them (trapezoid: exact at constant acceleration): the
     * projectile flew through the gap, which a stalled connection or server leaves (0.5–1 s with no packet, then the backlog in
     * one tick), not elsewhere. Game tolerances (est.): a straight fill of a 41-tick gap under gravity sags ≤ 5 blocks, a turn
     * away from hearing misses by far more.
     */
    private static final double BRIDGE_ERROR = 0.1, BRIDGE_BLOCKS = 2;

    public final UUID id;
    /** Weapon; null — SAM missile ({@link #interceptor}): separate path registry ({@link FlightTracks#interceptors}). */
    @Nullable
    public final WeaponType weapon;
    /** B-2 (its bomb has same weapon, different sound and appearance). */
    public final boolean bomber;
    private final double[] xs = new double[CAPACITY], ys = new double[CAPACITY], zs = new double[CAPACITY];
    private final double[] vxs = new double[CAPACITY], vys = new double[CAPACITY], vzs = new double[CAPACITY];
    private final int[] phases = new int[CAPACITY], phaseAges = new int[CAPACITY];
    private final double[] axs = new double[CAPACITY], ays = new double[CAPACITY], azs = new double[CAPACITY];
    private final float[] yaws = new float[CAPACITY], pitches = new float[CAPACITY], rolls = new float[CAPACITY];
    /** Point from server packets (client had no entity): distant trail drawn only from these. */
    private final boolean[] servers = new boolean[CAPACITY];
    private long first = -1, last = -1;
    /** Path point before last (line to last built from it). */
    private long previous = -1;
    private long death = Long.MAX_VALUE;
    /** Server confirmed end: a delayed entity view cannot revive this UUID. */
    private boolean confirmedEnd;
    /** Maximum speed in entire history, blocks/tick: from velocity and between-tick displacement. */
    private double maxSpeed;
    /**
     * Ticks after last sample for which sound may extrapolate: entity sampled every tick, so 1; packets until
     * next packet (plus a tick for uneven delivery). Beyond, no data (exploded or left hearing range): layer silent.
     */
    private int slack = 1;
    /** Last sample from entity. */
    private boolean fromEntity;
    /**
     * Its packets go by the clock of the entity it was till now ({@link #inStep}): from the first packet after the entity until what is drawn has come up to them.
     */
    private boolean inStep;
    /** Ticks of flight a tick past the last sample: 1, but for a flight that comes up to its packets ({@link #inStep}). */
    private double pace = 1;
    /** The entity's last tick, at which it passed to packets; −1: not since. */
    private long passed = -1;
    /** Entity the last sample was taken from; null: none, or a path without one (tests, SAM missiles). */
    @Nullable
    private StrikeProjectile entity;
    /** The far view had a tile for the whole body in the last frame of the player's own view: an entity whose body is the far view's leaves it out. */
    private boolean tiled;
    /** Bomb is drilling. */
    private boolean drilling;
    /** Bank the last packet told, °, and the ticks over which the drawn bank comes to it ({@link #bank}). */
    private float bankTo;
    private int bankOver = 1;
    /** Launch ground under projectile from server chunk (last packet containing it, {@link S2C.FarFlight#ground}); NaN — none. */
    private double launchGround = Double.NaN;

    public FlightTrack(UUID id, @Nullable WeaponType weapon, boolean bomber) {
        this.id = id;
        this.weapon = weapon;
        this.bomber = bomber;
    }

    /** SAM missile path: no weapon assigned, look and sound from SAM spec. */
    public static FlightTrack interceptor(UUID id) {
        return new FlightTrack(id, null, false);
    }

    /**
     * Sample from client's SAM missile view: displacement per tick from previous position, boost phase while
     * boost engine burns ({@link InterceptorSpec#boostTicks}), sustain afterward. No target point: path is not
     * cut short ahead.
     */
    public void record(long tick, InterceptorEntity e) {
        Vec3 v = e.position().subtract(e.xo, e.yo, e.zo);
        // ticks since the motor lit: negative while it rises unpowered after the cold ejection (READY: no flame, sound or trail)
        int age = InterceptorSpec.SAM.litAge(e.age());
        boolean boost = age >= 0 && age <= InterceptorSpec.SAM.boostTicks();
        entity(tick, new Sample(e.position(), v, e.getYRot(), e.getXRot(), 0, (age < 0 ? FlightPhase.READY : boost ? FlightPhase.BOOST : FlightPhase.CRUISE).ordinal(),
                age < 0 ? e.age() : boost ? age : age - InterceptorSpec.SAM.boostTicks(), e.position().add(v.scale(Hearing.MAX_DELAY)), false));
    }

    /** Sample from an entity drawn at {@code pos}. */
    public void drawn(long tick, Vec3 pos, Vec3 velocity, float yaw, float pitch, float roll, int phase, int phaseAge, Vec3 aim) {
        entity(tick, new Sample(pos, velocity, yaw, pitch, roll, phase, phaseAge, aim, false));
    }

    private void entity(long tick, Sample s) {
        append(tick, s);
        fromEntity = true;
        inStep = false;
        pace = 1;
        passed = -1;
        slack = 1;
    }

    /** Sample from client entity. */
    public void record(long tick, StrikeProjectile p) {
        drawn(tick, p.position(), p.velocity(), p.getYRot(), p.getXRot(), p.roll(1), p.flightPhase().ordinal(), p.phaseAge(), p.aimPoint());
        drilling = p instanceof BunkerBusterEntity b && b.isDrilling();
        entity = p;
    }

    /**
     * Sample from server packet. Two packets in one tick (network batch): latest wins. The server sends one only to who has no entity
     * (any more): in the tick recorded from the entity it says that the flight goes on, and where the entity was drawn then stays.
     */
    public void record(long tick, S2C.FarFlight f) {
        if (tick < last) return;
        if (fromEntity) {
            inStep = true;
            passed = last;
        }
        // the last one says where it ended: the path ends there
        Vec3 at = inStep && !f.ended() ? inStep(tick, f) : f.pos();
        if (tick > passed) {
            // where it is drawn now; a path that begins here has the packet's own
            float bank = last < 0 ? f.roll() : bank(tick);
            append(tick, new Sample(at, f.velocity(), f.yaw(), f.pitch(), bank, f.phase(), f.phaseAge(), f.aim(), true));
            if (first == tick) rolls[(int) (tick % CAPACITY)] = f.roll();
        }
        entity = null;
        bankTo = f.roll();
        bankOver = f.period();
        fromEntity = false;
        slack = f.period() + 2;
        drilling = f.drilling();
        if (Float.isFinite(f.ground())) launchGround = f.ground();
    }

    /** Share of the flight's speed by which it is drawn faster (or slower) while it comes up to its packets, as the entity's own clock at most ({@code ArrivalQueue}). */
    static final double PULL = 0.05;
    /** Ticks it may be drawn ahead of its packets: they come unevenly by one, and the entity runs ahead by as much on a last dive. */
    private static final double MOST_AHEAD = 2;

    /**
     * Where a packet's flight is drawn after the entity's: an entity is shown some ticks behind the server (three as a rule), a packet says where the server has it now, and
     * drawn there the body, its smoke and its sound jumped by those ticks at every launch one watches. So it goes on from where it was drawn, and comes up to the packets
     * by {@link #PULL}, within some three seconds. The unevenness of the packets themselves goes the same way meanwhile.
     */
    private Vec3 inStep(long tick, S2C.FarFlight f) {
        long from = tick > last || tick == passed ? last : previous;
        Vec3 v = f.velocity();
        double dt = tick - from, v2 = v.lengthSqr();
        inStep = false;
        double went = pace * dt;
        pace = 1;
        if (from < first || dt > MAX_GAP || v2 < 1e-6) return f.pos();
        int i = (int) (from % CAPACITY);
        // where it is drawn now; at constant acceleration exactly
        double x = xs[i] + (vxs[i] + v.x) / 2 * went, y = ys[i] + (vys[i] + v.y) / 2 * went, z = zs[i] + (vzs[i] + v.z) / 2 * went;
        double behind = f.pos().subtract(x, y, z).dot(v) / v2;
        // no lag of a clock: the connection or the server stood
        if (behind < -MOST_AHEAD || behind > MAX_GAP) return f.pos();
        if (Math.abs(behind) < PULL) return f.pos();
        inStep = true;
        // little by little, never at the packet itself
        pace = 1 + PULL * Math.clamp(4 * behind, -1, 1);
        return f.pos().subtract(v.scale(behind));
    }

    /**
     * Launch ground under projectile from server chunk (first air), from packets; NaN — server did not send it
     * (projectile was client entity or server launch-site chunk not ready).
     */
    public double launchGround() {
        return launchGround;
    }

    /**
     * New path point; missing ticks before it interpolate linearly (angles by shortest turn), a long gap the flight does not
     * explain ({@link #flewThrough}) restarts history. Same-tick point corrects last: rebuild line from previous point.
     */
    private void append(long tick, Sample s) {
        if (tick < last) return;
        if (tick > last) previous = last;
        long from = previous;
        if (from >= 0 && tick - from > MAX_GAP && !flewThrough(from, tick, s)) first = tick;
        else if (from >= 0 && tick - from > 1) {
            int i0 = (int) (from % CAPACITY);
            Vec3 p0 = new Vec3(xs[i0], ys[i0], zs[i0]), v0 = new Vec3(vxs[i0], vys[i0], vzs[i0]);
            float yaw0 = yaws[i0], pitch0 = pitches[i0], roll0 = rolls[i0];
            for (long t = from + 1; t < tick; t++) {
                double k = (double) (t - from) / (tick - from);
                float f = (float) k;
                put(t, new Sample(p0.lerp(s.pos, k), v0.lerp(s.vel, k), Mth.rotLerp(f, yaw0, s.yaw), Mth.lerp(f, pitch0, s.pitch),
                        Mth.rotLerp(f, roll0, s.roll), s.phase, s.phaseAge - (int) (tick - t), s.aim, s.server));
            }
        }
        put(tick, s);
    }

    /**
     * Sample s at tick agrees with a flight from the point at tick from ({@link #BRIDGE_ERROR}): a data gap there is a stall,
     * bridged by the same straight line as any interval between packets. A restart there would cut a trail into separate
     * ribbons whose ends lie with no taper and whose path length misses the gap, shifting the bends past it.
     */
    private boolean flewThrough(long from, long tick, Sample s) {
        int i = (int) (from % CAPACITY);
        // flight time between them: the server's ticks of one phase (a backlog lands in one client tick, its first packet only a
        // tick or two after the last one before the stall), else client ticks
        double dt = s.phase == phases[i] && s.phaseAge > phaseAges[i] ? s.phaseAge - phaseAges[i] : tick - from;
        double ex = xs[i] + (vxs[i] + s.vel.x) / 2 * dt - s.pos.x, ey = ys[i] + (vys[i] + s.vel.y) / 2 * dt - s.pos.y,
                ez = zs[i] + (vzs[i] + s.vel.z) / 2 * dt - s.pos.z;
        double flown = Math.sqrt(sq(s.pos.x - xs[i]) + sq(s.pos.y - ys[i]) + sq(s.pos.z - zs[i]));
        return Math.sqrt(ex * ex + ey * ey + ez * ez) <= BRIDGE_ERROR * flown + BRIDGE_BLOCKS;
    }

    private void put(long tick, Sample s) {
        if (first < 0) first = tick;
        // displacement from previous point (same-tick correction: from point before it), blocks per tick
        long from = tick > last ? last : previous;
        if (from >= 0 && from >= first && tick > from) {
            int j = (int) (from % CAPACITY);
            maxSpeed = Math.max(maxSpeed, Math.sqrt(sq(s.pos.x - xs[j]) + sq(s.pos.y - ys[j]) + sq(s.pos.z - zs[j])) / (tick - from));
        }
        maxSpeed = Math.max(maxSpeed, s.vel.length());
        last = tick;
        int i = (int) (tick % CAPACITY);
        xs[i] = s.pos.x;
        ys[i] = s.pos.y;
        zs[i] = s.pos.z;
        vxs[i] = s.vel.x;
        vys[i] = s.vel.y;
        vzs[i] = s.vel.z;
        axs[i] = s.aim.x;
        ays[i] = s.aim.y;
        azs[i] = s.aim.z;
        yaws[i] = s.yaw;
        pitches[i] = s.pitch;
        rolls[i] = s.roll;
        phases[i] = s.phase;
        phaseAges[i] = Math.max(0, s.phaseAge);
        servers[i] = s.server;
    }

    /**
     * Sound at time t still has data to drive it: data arrived at most {@link #slack} ticks earlier; ended
     * flight up to its end ({@link #impact}).
     */
    public boolean covers(double t) {
        return t <= (isDead() ? Math.min(death, last + MAX_GAP) : last + slack);
    }

    /**
     * Projectile exploded: blast packet arrived at {@code tick}, flight ended then too. Distant projectile
     * packets arrive every 2–4 ticks, unevenly, so last sample can precede explosion by several ticks: until
     * explosion, extrapolate path from it ({@link #at}); engine fades when blast front itself reaches ear,
     * not earlier with a silent gap before it.
     */
    public void impact(long tick) {
        impact(tick, null);
    }

    /**
     * {@link #impact(long)} at the blast's point: the path ends there on the impact tick, so the trail and the body (drawn from
     * the path once the entity is gone) reach the block the strike landed on. The client may show its entity some ticks behind the server ({@code ArrivalQueue}: none left
     * at the end of a dive of a few seconds, two in other flight; packets come every 2–4 ticks) and the server sends no position for the tick it detonated: the
     * path's last point lies up to 2–3 ticks of flight short (20–30 blocks for a missile at 10 blocks/tick). A point the
     * flight does not explain (farther than the fastest speed seen covers in those ticks and the lag) is not joined.
     */
    public void impact(long tick, @Nullable Vec3 at) {
        confirmedEnd = true;
        if (last < 0 || isDead()) return;
        long when = Math.max(last, tick);
        if (at != null) {
            int i = (int) (last % CAPACITY);
            double gap = Math.sqrt(sq(at.x - xs[i]) + sq(at.y - ys[i]) + sq(at.z - zs[i]));
            // the blast comes after the last point (the same tick: the next), so the point shown stays where it was
            long reach = Math.max(last + 1, tick);
            // within a data gap the path keeps (no restart past MAX_GAP), and the catch-up is no flight speed (sound, reach)
            if (gap > 1e-6 && reach - last <= MAX_GAP && gap <= maxSpeed * (reach - last + REACH_TICKS) + REACH_BLOCKS) {
                when = reach;
                double fastest = maxSpeed;
                append(when, new Sample(at, new Vec3(vxs[i], vys[i], vzs[i]), yaws[i], pitches[i], rolls[i], phases[i],
                        phaseAges[i] + (int) (when - last), at, servers[i]));
                maxSpeed = fastest;
                // the server removes the entity with the blast: the far view draws the body's last stretch from the path
                fromEntity = false;
            }
        }
        death = Math.max(last, when);
    }

    /**
     * Ticks of flight the path's last point may lie behind the blast ({@link #impact(long, Vec3)}): the playout lag, the tick the
     * server sends no position for, and a packet period; and blocks besides (the fuze's stand-off, a craft's step).
     */
    static final int REACH_TICKS = 6;
    static final double REACH_BLOCKS = 4;

    /** Path currently follows server packets (client has no entity). */
    public boolean fromServer() {
        return !fromEntity;
    }

    /**
     * The body is its entity's to draw: the last point came from it and the client still has it. Else the far view's, so that every frame has one of the
     * two: an entity just come has no point yet, and one just gone leaves its last point behind.
     */
    public boolean byEntity() {
        return fromEntity && (entity == null || !entity.isRemoved());
    }

    public boolean tiled() {
        return tiled;
    }

    public void tiled(boolean yes) {
        tiled = yes;
    }

    /** Bomb is drilling. */
    public boolean drilling() {
        return drilling;
    }

    public void die(long tick) {
        if (death == Long.MAX_VALUE) death = Math.max(last, Math.min(tick, last + 1));
    }

    public boolean confirmedEnd() {
        return confirmedEnd;
    }

    public boolean isDead() {
        return death != Long.MAX_VALUE;
    }

    public long deathTick() {
        return death;
    }

    public long lastTick() {
        return last;
    }

    @Override
    public double maxSpeed() {
        return maxSpeed;
    }

    private static double sq(double x) {
        return x * x;
    }

    @Override
    public double start() {
        return Math.max(first, last - CAPACITY + 1);
    }

    /** Projectile at t: linear between samples, last velocity beyond last sample, never past target. */
    @Override
    public void at(double t, double[] out) {
        if (last >= 0 && t > last) {
            ahead(t - last, out);
            return;
        }
        double s = Math.max(start(), t);
        long a = (long) Math.floor(s);
        long b = Math.min(last, a + 1);
        double f = s - a;
        int ia = (int) (a % CAPACITY), ib = (int) (b % CAPACITY);
        out[0] = xs[ia] + (xs[ib] - xs[ia]) * f;
        out[1] = ys[ia] + (ys[ib] - ys[ia]) * f;
        out[2] = zs[ia] + (zs[ib] - zs[ia]) * f;
    }

    /**
     * Projectile at t, possibly after last sample (next packet still in transit): last point plus its velocity
     * ({@link #at}) while data covers time ({@link #covers}), never past target — projectile hitting this tick
     * does not fly through it. Within the tick before the first packet: back from it by its velocity. False — no data for this time.
     */
    public boolean predict(double t, double[] out) {
        if (last < 0 || !covers(t)) return false;
        at(t, out);
        double early = Math.min(1, first - t);
        if (early > 0 && servers[(int) (first % CAPACITY)]) {
            // a path that begins with a packet in mid-flight: it was flying in the tick before it, drawn now, too
            int i = (int) (first % CAPACITY);
            out[0] -= vxs[i] * early;
            out[1] -= vys[i] * early;
            out[2] -= vzs[i] * early;
        }
        return true;
    }

    /** Last sample extrapolated by its velocity and {@link #pace} for dt ticks (at most {@link #MAX_GAP}), never past target. */
    private void ahead(double dt, double[] out) {
        int i = (int) (last % CAPACITY);
        double vx = vxs[i], vy = vys[i], vz = vzs[i], ahead = Math.min(dt, MAX_GAP) * pace;
        double v2 = vx * vx + vy * vy + vz * vz;
        if (v2 > 1e-9) {
            // closest target approach on this line occurs after dot(aim − p, v)/|v|² ticks: do not extrapolate farther
            double toAim = ((axs[i] - xs[i]) * vx + (ays[i] - ys[i]) * vy + (azs[i] - zs[i]) * vz) / v2;
            if (toAim >= 0) ahead = Math.min(ahead, toAim);
        }
        out[0] = xs[i] + vx * ahead;
        out[1] = ys[i] + vy * ahead;
        out[2] = zs[i] + vz * ahead;
    }

    /** Point at t (whole tick within history) was recorded from server packets, not entity. */
    public boolean fromServer(long t) {
        return t >= start() && t <= last && servers[(int) (t % CAPACITY)];
    }

    /** Velocity at t, blocks/tick (linear between ticks). */
    public Vec3 velocity(double t) {
        double s = Math.max(start(), Math.min(last, t));
        long a = (long) Math.floor(s);
        long b = Math.min(last, a + 1);
        double f = s - a;
        int ia = (int) (a % CAPACITY), ib = (int) (b % CAPACITY);
        return new Vec3(vxs[ia] + (vxs[ib] - vxs[ia]) * f, vys[ia] + (vys[ib] - vys[ia]) * f, vzs[ia] + (vzs[ib] - vzs[ia]) * f);
    }

    public int phase(double t) {
        long a = (long) Math.max(start(), Math.min(last, Math.floor(t)));
        return phases[(int) (a % CAPACITY)];
    }

    /** Where projectile was headed at t (target point; retargeting from tick when learned). */
    public Vec3 aim(double t) {
        int i = (int) ((long) Math.max(start(), Math.min(last, Math.floor(t))) % CAPACITY);
        return new Vec3(axs[i], ays[i], azs[i]);
    }

    /** Same into out (x, y, z), allocation-free for frame. */
    public void aim(double t, double[] out) {
        int i = (int) ((long) Math.max(start(), Math.min(last, Math.floor(t))) % CAPACITY);
        out[0] = axs[i];
        out[1] = ays[i];
        out[2] = azs[i];
    }

    /**
     * Yaw, pitch and roll at t (degrees, into out): shortest turn between ticks, last values beyond last sample; the roll goes on to what the last
     * packet told ({@link #bank}).
     */
    public void angles(double t, float[] out) {
        double s = Math.max(start(), Math.min(last, t));
        long a = (long) Math.floor(s);
        long b = Math.min(last, a + 1);
        float f = (float) (s - a);
        int ia = (int) (a % CAPACITY), ib = (int) (b % CAPACITY);
        out[0] = Mth.rotLerp(f, yaws[ia], yaws[ib]);
        out[1] = Mth.lerp(f, pitches[ia], pitches[ib]);
        out[2] = t > last ? bank(t) : Mth.rotLerp(f, rolls[ia], rolls[ib]);
    }

    /**
     * Bank drawn at t past the last sample: from where it was drawn as that packet came to the packet's own, over the time to the next one. A
     * packet comes every 2–4 ticks: held at its value till then, the wings of a large aircraft near the camera went over in jerks of several degrees.
     */
    private float bank(double t) {
        float held = rolls[(int) (last % CAPACITY)];
        return fromEntity ? held : Mth.rotLerp((float) Math.clamp((t - last) / bankOver, 0, 1), held, bankTo);
    }

    /** Emission time and value of the last lagged engine RPM ({@code EngineSound.spooled}): every layer reads it once a tick. */
    private double spoolTime = Double.NaN, spoolValue;

    /** Lagged engine RPM already computed for emission time {@code t}. */
    public boolean spoolMemo(double t) {
        return t == spoolTime;
    }

    public double spoolValue() {
        return spoolValue;
    }

    public void spoolMemo(double t, double value) {
        spoolTime = t;
        spoolValue = value;
    }

    /** Projectile ticks in this history by t (for propeller and rocket spin on distant model). */
    public double age(double t) {
        return Math.max(0, t - first);
    }

    /** Flight phase ticks by t (fractional for smooth motor spin-up). */
    public double phaseAge(double t) {
        double s = Math.max(start(), Math.min(last, t));
        long a = (long) Math.floor(s);
        return phaseAges[(int) (a % CAPACITY)] + (s - a);
    }

    /**
     * Add projectile-axis point (right/left, up, along; nose +Z) to out with nose rotation at t, like
     * {@code Local.offset}, allocation-free: nozzle offset from body centre.
     */
    public void offset(double t, ClientWeaponSpec.At p, double[] out) {
        int i = (int) ((long) Math.max(start(), Math.min(last, Math.floor(t))) % CAPACITY);
        float yaw = yaws[i], pitch = pitches[i];
        double f = Mth.cos((yaw + 90) * Mth.DEG_TO_RAD), f1 = Mth.sin((yaw + 90) * Mth.DEG_TO_RAD);
        double f2 = Mth.cos(-pitch * Mth.DEG_TO_RAD), f3 = Mth.sin(-pitch * Mth.DEG_TO_RAD);
        double f4 = Mth.cos((-pitch + 90) * Mth.DEG_TO_RAD), f5 = Mth.sin((-pitch + 90) * Mth.DEG_TO_RAD);
        double fx = f * f2, fy = f3, fz = f1 * f2, ux = f * f4, uy = f5, uz = f1 * f4;
        // left is minus (forward × up)
        double lx = fz * uy - fy * uz, ly = fx * uz - fz * ux, lz = fy * ux - fx * uy;
        out[0] += fx * p.z() + ux * p.y() + lx * p.x();
        out[1] += fy * p.z() + uy * p.y() + ly * p.x();
        out[2] += fz * p.z() + uz * p.y() + lz * p.x();
    }

    /** Nose direction at t (for “whistle in front, roar behind”). */
    public Vec3 forward(double t) {
        long a = (long) Math.max(start(), Math.min(last, Math.floor(t)));
        int i = (int) (a % CAPACITY);
        return Vec3.directionFromRotation(pitches[i], yaws[i]);
    }

    /**
     * One path sample: projectile position, displacement per tick, nose and roll, phase and elapsed phase time,
     * target, whether from server packet.
     */
    private record Sample(Vec3 pos, Vec3 vel, float yaw, float pitch, float roll, int phase, int phaseAge, Vec3 aim, boolean server) {}
}
