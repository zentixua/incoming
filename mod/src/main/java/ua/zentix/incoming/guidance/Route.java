package ua.zentix.incoming.guidance;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.phys.Vec3;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.strike.WeaponSpec;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Flight route: horizontal turn points (projectile holds its own altitude), then target after the last one. Like
 * real Shaheds and cruise missiles: a detour loop and chosen approach direction rather than a straight line from
 * launcher, giving tens of seconds of flight and a strike “from behind”.
 */
public final class Route {
    private final List<Vec3> points;
    /** Route origin: first leg start (for “passed” checks even on that leg). */
    @Nullable
    private final Vec3 origin;
    /**
     * Operator placed the points on the map ({@code strike/Waypoints}), rather than launch logic: final target
     * leg can be anything.
     */
    private final boolean operator;
    private int next;

    public Route(List<Vec3> points) {
        this(points, null);
    }

    public Route(List<Vec3> points, @Nullable Vec3 origin) {
        this(points, origin, false);
    }

    private Route(List<Vec3> points, @Nullable Vec3 origin, boolean operator) {
        this.points = new ArrayList<>(points);
        this.origin = origin;
        this.operator = operator;
    }

    /** Route through operator waypoints. */
    public static Route operator(List<Vec3> points, Vec3 origin) {
        return new Route(points, new Vec3(origin.x, 0, origin.z), true);
    }

    public boolean byOperator() {
        return operator;
    }

    public static Route direct() {
        return new Route(List.of());
    }

    /** Next turn point, or null if only the target remains. */
    @Nullable
    public Vec3 current() {
        return next < points.size() ? points.get(next) : null;
    }

    public boolean finished() {
        return next >= points.size();
    }

    /**
     * This route's remaining points preceded by {@code first}; first leg starts at {@code origin} (launcher
     * start: initially exactly along launcher heading, {@code StrikeService}).
     */
    public Route after(Vec3 first, Vec3 origin) {
        List<Vec3> pts = new ArrayList<>();
        pts.add(new Vec3(first.x, 0, first.z));
        pts.addAll(points.subList(next, points.size()));
        return new Route(pts, new Vec3(origin.x, 0, origin.z), operator);
    }

    /**
     * The same route with its first point moved to {@code first} and its origin to {@code origin}, while that first point
     * is still ahead: a launch gate re-anchored where its round actually left a moving rail ({@code StrikeProjectile}).
     */
    public Route reanchored(Vec3 first, Vec3 origin) {
        if (next > 0 || points.isEmpty()) return this;
        List<Vec3> pts = new ArrayList<>(points);
        pts.set(0, new Vec3(first.x, 0, first.z));
        return new Route(pts, new Vec3(origin.x, 0, origin.z), operator);
    }

    /** Skip remaining points: straight to target (camera retargeting). */
    public void skip() {
        next = points.size();
    }

    /**
     * Point passed once within its lead ({@link #lead}) horizontally or already behind along the leg (a large turning
     * radius does not make the projectile circle it forever). First leg starts at launch: otherwise an entry point
     * behind launch (short flight) would trap Shahed in an endless orbit.
     *
     * @param speed  craft speed, blocks/tick
     * @param h      the craft's airframe ({@link WeaponSpec.Handling}); null passes points only when overflown
     * @param target where the route leads after its last point
     */
    public void update(Vec3 pos, double speed, @Nullable WeaponSpec.Handling h, Vec3 target) {
        while (next < points.size()) {
            Vec3 wp = points.get(next);
            Vec3 from = next == 0 ? origin : points.get(next - 1);
            Vec3 after = next + 1 < points.size() ? points.get(next + 1) : target;
            double lead = h == null ? 1 : lead(from, pos, wp, after, speed, h.cruise());
            double dx = wp.x - pos.x, dz = wp.z - pos.z;
            boolean reached = dx * dx + dz * dz <= lead * lead;
            if (!reached && from != null) {
                // Crossed the perpendicular to the leg at the turn point.
                double lx = wp.x - from.x, lz = wp.z - from.z;
                double near = h == null ? lead : Math.max(lead, h.radius(speed));
                reached = lx * dx + lz * dz < 0 && dx * dx + dz * dz < 4 * near * near;
            }
            if (!reached) return;
            next++;
        }
    }

    /**
     * Fly-by lead before point {@code wp} between legs {@code from} → {@code wp} → {@code after}, blocks: the turn of Δψ
     * on its radius v²/a starts R·tan(Δψ/2) before the point (turn anticipation, Beard and McLain, Small Unmanned
     * Aircraft, ch. 11 "fillets"), plus the roll-in ({@link WeaponSpec.Envelope#onset}). A turn sharper than 90° starts
     * as a right-angle one, one radius before the point, and finishes beyond it: its fillet would start ever farther out
     * (tan(Δψ/2) grows without bound) and pass the point at R·(1/cos(Δψ/2) − 1), never near it. The turn starts no
     * earlier than the leg in allows. Without {@code from} the turn counts as 90°.
     */
    static double lead(@Nullable Vec3 from, Vec3 wp, Vec3 after, double speed, WeaponSpec.Envelope e) {
        return lead(from, from, wp, after, speed, e);
    }

    /**
     * {@link #lead} with the turn measured from where the craft comes in, {@code in} → {@code wp}: it flies at the
     * point, not along the planned leg, and out of a wide turn at the previous point (a detour hairpin on a 580-block
     * radius) it meets the next one tens of degrees off that leg, where the leg's corner would leave it no lead and
     * the target inside its turn circle.
     */
    static double lead(@Nullable Vec3 from, @Nullable Vec3 in, Vec3 wp, Vec3 after, double speed, WeaponSpec.Envelope e) {
        double bx = after.x - wp.x, bz = after.z - wp.z;
        double legs = Math.sqrt(bx * bx + bz * bz);
        if (from != null) legs = Math.min(legs, horizontal(from, wp));
        double turn = Math.PI / 2;
        if (from != null && in != null) {
            double ax = wp.x - in.x, az = wp.z - in.z;
            if (ax * ax + az * az > 1e-6 && bx * bx + bz * bz > 1e-6) turn = Math.abs(Math.atan2(ax * bz - az * bx, ax * bx + az * bz));
        }
        double fillet = e.radius(speed) * Math.tan(Math.min(turn, Math.PI / 2) / 2);
        return Math.min(fillet, legs) + e.onset(speed);
    }

    /** Remaining horizontal path length along the legs: to next point, through points, then last point to target. */
    public double remaining(Vec3 pos, Vec3 target) {
        double len = 0;
        Vec3 at = pos;
        for (int i = next; i < points.size(); i++) {
            len += horizontal(at, points.get(i));
            at = points.get(i);
        }
        return len + horizontal(at, target);
    }

    /**
     * How a craft turns, for {@link #flown}: turn radius, roll-in distance before the turn ({@link
     * WeaponSpec.Envelope#onset}), and its target reapproach, by the autopilot's own test ({@code Autopilot.next}): a
     * target inside the turn circle by more than {@code margin}, beyond the attack's swing ({@link
     * WeaponSpec.Attack#swing}), or one its dive, not yet {@code committed}, cannot reach from the {@code height} it
     * arrives at ({@link Autopilot#diveReaches}), is flown past and come back to; {@code extending}: the autopilot
     * already flies past it.
     */
    public record Turning(double radius, double onset, WeaponSpec.Attack attack, double margin, boolean extending, boolean committed, Height height) {
        /** An attack nothing cancels, whatever the turn circle. */
        private static final WeaponSpec.Attack ANY = new WeaponSpec.Attack(Double.POSITIVE_INFINITY, 0, 0, 0);

        /** Turns of {@code radius}, no reapproach (a bomber's release, a loitering orbit). */
        public static Turning of(double radius) {
            return new Turning(radius, 0, ANY, 0, false, true, Height.level(0, 0));
        }

        /**
         * The airframe's cruise turns at {@code speed} with its reapproach, {@code extending} now or not, in flight phase
         * {@code phase}, at path angle {@code pitch} (degrees, positive down) {@code below} blocks above the target.
         */
        public static Turning of(WeaponSpec.Airframe air, double speed, boolean extending, FlightPhase phase, double pitch, double below) {
            WeaponSpec.Envelope e = air.handling().cruise();
            WeaponSpec.Attack a = air.attack();
            boolean committed = Autopilot.committed(phase);
            Height height = a.popsUp() && !committed ? Height.settling(air, speed, pitch, below) : Height.level(pitch, below);
            return new Turning(e.radius(speed), e.onset(speed), a, air.reachPad(), extending, committed, height);
        }
    }

    /**
     * Height above the target along the path ahead: from path angle {@code pitch}, {@code below} blocks above it, the
     * path bends down on {@code bend} (blocks, the push a winged airframe allows itself) to the descent angle {@code
     * descent} and goes down to {@code floor}. A missile leaves its launch climbing at 20° and, pushing by half a g, rises
     * some 300 blocks before it comes down to its cruise height: a target near the launcher is met from high above.
     */
    public record Height(double pitch, double below, double bend, double descent, double floor) {
        /** Flown as now all the way. */
        static Height level(double pitch, double below) {
            return new Height(pitch, below, 0, 0, 0);
        }

        /** The airframe's return to its cruise height within its cruise push, climb and descent angles. */
        static Height settling(WeaponSpec.Airframe air, double speed, double pitch, double below) {
            WeaponSpec.Handling h = air.handling();
            return new Height(Math.max(pitch, -h.climbAngle()), below, speed * speed / h.cruise().push(0), h.descentAngle(), air.cruiseHeight());
        }

        /** {path angle, degrees, positive down; blocks above the target} after {@code length} blocks of path. */
        double[] after(double length) {
            if (bend <= 0 || length <= 0) return new double[] {pitch, below};
            double from = Math.toRadians(pitch), arc = Math.min(length, bend * Math.max(0, Math.toRadians(descent) - from));
            double to = from + arc / bend;
            double high = below + bend * (Math.cos(to) - Math.cos(from)) - (length - arc) * Math.sin(to);
            return high <= floor ? new double[] {0, floor} : new double[] {Math.toDegrees(to), high};
        }
    }

    /**
     * Remaining horizontal path as flown from heading {@code heading}, blocks: what {@link #lead}, the course loop and
     * the reapproach fly. The turn onto each point is a circle then the tangent to the point (Dubins CS); a corner up to
     * 90° is the fillet (R·Δψ in place of 2R·tan(Δψ/2) of the legs); a sharper corner starts its lead before the point
     * (one radius at most) and turns from there. A turn point inside the turn circle is passed on the turn ({@link
     * #update}), so the turn goes on toward the next one. A target inside the circle ({@link Autopilot#insideTurn}) is
     * flown past to the circle's reach ({@link Autopilot#turnReach}) and turned back to, as the autopilot does; within
     * the reattack range it counts straight where the dive reaches it. Radius 0 or no heading: the legs ({@link #remaining}).
     */
    public double flown(Vec3 pos, Vec3 heading, Vec3 target, Turning t) {
        double hx = heading.x, hz = heading.z, hl = Math.sqrt(hx * hx + hz * hz);
        if (t.radius() <= 0 || hl < 1e-3) return remaining(pos, target);
        List<Vec3> ahead = new ArrayList<>(points.subList(next, points.size()));
        ahead.add(target);
        return flown(ahead, pos, hx / hl, hz / hl, t, null);
    }

    /** {@link #flown} without turn points: the turn onto {@code target}, then straight. */
    public static double flownDirect(Vec3 pos, Vec3 heading, Vec3 target, Turning t) {
        double hx = heading.x, hz = heading.z, hl = Math.sqrt(hx * hx + hz * hz);
        if (t.radius() <= 0 || hl < 1e-3) return horizontal(pos, target);
        return flown(List.of(target), pos, hx / hl, hz / hl, t, null);
    }

    /**
     * Where the final straight onto {@code target} begins for a craft at {@code pos} on {@code heading} with no turn
     * point left ({@link #flownDirect}): at the end of its turn onto the target. A craft still turning arrives along the
     * tangent from its turn circle, not along the line from where it is now. {@code pos} without a heading or a radius.
     */
    public static Vec3 lineStart(Vec3 pos, Vec3 heading, Vec3 target, Turning t) {
        double hx = heading.x, hz = heading.z, hl = Math.sqrt(hx * hx + hz * hz);
        if (t.radius() <= 0 || hl < 1e-3) return pos;
        double[] line = new double[2];
        flown(List.of(target), pos, hx / hl, hz / hl, t, line);
        return new Vec3(line[0], target.y, line[1]);
    }

    /** {@code line}, when given: receives where the final straight begins (x, z). */
    private static double flown(List<Vec3> ahead, Vec3 pos, double hx, double hz, Turning t, double @Nullable [] line) {
        double radius = t.radius(), len = 0, x = pos.x, z = pos.z, dx = hx, dz = hz;
        for (int i = 0; i < ahead.size(); i++) {
            Vec3 q = ahead.get(i);
            boolean last = i + 1 == ahead.size();
            if (last) {
                double out = extension(x, z, dx, dz, q.x, q.z, t, len);
                len += out;
                x += dx * out;
                z += dz * out;
            }
            double[] arc = turnThenStraight(x, z, dx, dz, q.x, q.z, radius);
            // A turn point inside the turn circle is passed on the turn (within its lead or abeam, update): the
            // craft turns on toward the next one.
            if (arc == null && !last) continue;
            if (arc == null) {
                // The target inside the plain turn circle but on the autopilot's circle within its margin (or the
                // margin passed by the corner model above): the craft cannot turn onto it and flies out to the turn's
                // reach and back, as the reapproach does; within the reattack range it dives straight.
                double out = flyOut(x, z, dx, dz, q.x, q.z, t, len);
                if (out <= 0) return straight(len, x, z, q, line);
                len += out;
                x += dx * out;
                z += dz * out;
                arc = turnThenStraight(x, z, dx, dz, q.x, q.z, radius);
                if (arc == null) return straight(len, x, z, q, line);
            }
            if (last && arc[3] > 0) {
                // On course at the end of the turn, closer than where it began: a dive that no longer reaches the target
                // from there flies past it and comes back.
                double tx = q.x - arc[1] * arc[3], tz = q.z - arc[2] * arc[3], turned = arc[0] - arc[3];
                double out = extension(tx, tz, arc[1], arc[2], q.x, q.z, t, len + turned);
                double[] back = out <= 0 ? null : turnThenStraight(tx + arc[1] * out, tz + arc[2] * out, arc[1], arc[2], q.x, q.z, radius);
                if (back != null) {
                    len += turned + out;
                    arc = back;
                }
            }
            if (last && line != null) {
                line[0] = q.x - arc[1] * arc[3];
                line[1] = q.z - arc[2] * arc[3];
            }
            len += arc[0];
            dx = arc[1];
            dz = arc[2];
            x = q.x;
            z = q.z;
            if (last) break;
            // The corner at q onto the next leg.
            Vec3 n = ahead.get(i + 1);
            double ox = n.x - x, oz = n.z - z, out = Math.sqrt(ox * ox + oz * oz);
            if (out < 1e-6) continue;
            double turn = Math.abs(Math.atan2(dx * oz - dz * ox, dx * ox + dz * oz));
            double fillet = radius * Math.tan(turn / 2);
            if (turn <= Math.PI / 2 && fillet <= Math.min(arc[3], out)) {
                len += radius * turn - 2 * fillet;
                dx = ox / out;
                dz = oz / out;
            } else {
                double back = Math.min(radius, Math.min(arc[3], out));
                len -= back;
                x -= dx * back;
                z -= dz * back;
            }
        }
        return len;
    }

    /**
     * Straight flight past target (qx, qz) before turning back, blocks, by {@link Autopilot#next}: once the target lies
     * inside the turn circle (its centre {@code onset} ahead and one radius aside) by more than the margin, beyond the
     * reattack range, or while already extending, out until it is {@link Autopilot#turnReach} away; else 0.
     */
    private static double extension(double x, double z, double dx, double dz, double qx, double qz, Turning t, double len) {
        double px = qx - x, pz = qz - z, d2 = px * px + pz * pz, r = t.radius();
        double reach = Math.hypot(t.onset(), r) + r;
        double band = t.committed() ? t.attack().reattackMin() : t.attack().asks(), swing = t.attack().swing(t.committed());
        if (d2 <= band * band && !dives(px, pz, dx, dz, t, len)) return out(px, pz, dx, dz, reach);
        if (d2 <= swing * swing) return 0;
        if (!t.extending() || d2 >= reach * reach) {
            double side = dx * pz - dz * px >= 0 ? 1 : -1;
            double cx = px - dx * t.onset() + side * dz * r, cz = pz - dz * t.onset() - side * dx * r;
            double inner = Math.max(0, r - t.margin());
            if (cx * cx + cz * cz >= inner * inner) return 0;
        }
        return out(px, pz, dx, dz, reach);
    }

    /**
     * Fly-out past target (qx, qz) to the turn's reach regardless of the circle test; 0 within the reattack range where
     * the dive takes it.
     */
    private static double flyOut(double x, double z, double dx, double dz, double qx, double qz, Turning t, double len) {
        double px = qx - x, pz = qz - z;
        double swing = t.attack().swing(t.committed());
        if (px * px + pz * pz <= swing * swing && dives(px, pz, dx, dz, t, len)) return 0;
        return out(px, pz, dx, dz, Math.hypot(t.onset(), t.radius()) + t.radius());
    }

    /**
     * The craft turns or dives onto the target (px, pz) relative to here, after {@code len} blocks of path, heading (dx,
     * dz), without flying out, as the autopilot decides ({@link Turning}, {@code Autopilot.next}): committed, behind, or
     * reached by the dive.
     */
    private static boolean dives(double px, double pz, double dx, double dz, Turning t, double len) {
        if (t.committed()) return true;
        if (px * dx + pz * dz < 0) return true;
        double[] at = t.height().after(len);
        return Autopilot.diveReaches(Math.sqrt(px * px + pz * pz), at[1], at[0], t.attack().diveRadius(), t.attack().diveLead(), t.margin());
    }

    /** Straight distance along (dx, dz) until the point (px, pz) relative to here is {@code reach} away. */
    private static double out(double px, double pz, double dx, double dz, double reach) {
        double along = px * dx + pz * dz, d2 = px * px + pz * pz;
        return along + Math.sqrt(Math.max(0, along * along - d2 + reach * reach));
    }

    /** Straight from (x, z) to {@code q} after {@code len}: the final straight begins here. */
    private static double straight(double len, double x, double z, Vec3 q, double @Nullable [] line) {
        if (line != null) {
            line[0] = x;
            line[1] = z;
        }
        return len + Math.hypot(q.x - x, q.z - z);
    }

    /**
     * Turn on {@code r} toward point (qx, qz) from (x, z) heading (dx, dz), then straight to it: [length, heading
     * at the point x, z, straight part]. A point inside the circle: null.
     */
    private static double[] turnThenStraight(double x, double z, double dx, double dz, double qx, double qz, double r) {
        double px = qx - x, pz = qz - z, d = Math.sqrt(px * px + pz * pz);
        if (d < 1e-6) return new double[] {0, dx, dz, 0};
        double side = dx * pz - dz * px >= 0 ? 1 : -1;
        double cx = x - side * r * dz, cz = z + side * r * dx;
        double qcx = qx - cx, qcz = qz - cz, dc = Math.sqrt(qcx * qcx + qcz * qcz);
        if (dc <= r) return null;
        double tangent = Math.sqrt(dc * dc - r * r);
        double from = Math.atan2(z - cz, x - cx);
        double at = Math.atan2(qcz, qcx) - side * Math.acos(r / dc);
        double sweep = side * (at - from);
        sweep -= 2 * Math.PI * Math.floor(sweep / (2 * Math.PI));
        if (sweep > 2 * Math.PI - 1e-9) sweep = 0;
        double tx = cx + r * Math.cos(at), tz = cz + r * Math.sin(at);
        double sx = qx - tx, sz = qz - tz, sl = Math.sqrt(sx * sx + sz * sz);
        return sl < 1e-6 ? new double[] {r * sweep, dx, dz, 0} : new double[] {r * sweep + tangent, sx / sl, sz / sl, tangent};
    }

    public int size() {
        return points.size();
    }

    public int index() {
        return next;
    }

    public List<Vec3> points() {
        return List.copyOf(points);
    }

    static double horizontal(Vec3 a, Vec3 b) {
        double dx = b.x - a.x, dz = b.z - a.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    /**
     * Route about {@code length} long: launch → (lateral detour point) → entry point → target. Entry is {@code
     * entry} blocks before target along approach direction; if the direct path is too short, add a lateral detour
     * from the “launch–entry” midpoint, far enough to give the required length.
     *
     * @param approach horizontal target approach direction (unit vector, direction of flight on final leg)
     * @param side +1 detour left, -1 right
     */
    public static Route plan(Vec3 launch, Vec3 target, Vec3 approach, double length, double entry, double side) {
        return plan(launch, target, approach, length, entry, side, 0);
    }

    /**
     * {@link #plan(Vec3, Vec3, Vec3, double, double, double)} for a craft turning on {@code radius}: {@code entry} holds a
     * right-angle turn onto the final leg ({@code WeaponSpec#finalLeg}); a sharper turn at the entry point ends
     * R·(tan(Δψ/2) − 1) further along it ({@link #lead}), so the entry moves out by that much, no further than half the
     * route (the turn is then flown as late as the legs allow).
     */
    public static Route plan(Vec3 launch, Vec3 target, Vec3 approach, double length, double entry, double side, double radius) {
        Route r = place(launch, target, approach, length, entry, side);
        if (radius <= 0) return r;
        Vec3 e = r.points.getLast(), before = r.points.size() > 1 ? r.points.getFirst() : r.origin;
        double ax = e.x - before.x, az = e.z - before.z, bx = target.x - e.x, bz = target.z - e.z;
        double turn = Math.abs(Math.atan2(ax * bz - az * bx, ax * bx + az * bz));
        if (turn <= Math.PI / 2) return r;
        double extra = radius * (Math.tan(Math.min(turn, Math.PI - 1e-3) / 2) - 1);
        return place(launch, target, approach, length, Math.min(entry + extra, Math.max(entry, length / 2)), side);
    }

    private static Route place(Vec3 launch, Vec3 target, Vec3 approach, double length, double entry, double side) {
        Vec3 dir = new Vec3(approach.x, 0, approach.z);
        dir = dir.lengthSqr() < 1.0e-6 ? new Vec3(0, 0, 1) : dir.normalize();
        Vec3 e = new Vec3(target.x - dir.x * entry, 0, target.z - dir.z * entry);
        Vec3 l = new Vec3(launch.x, 0, launch.z);
        double le = horizontal(l, e);
        List<Vec3> pts = new ArrayList<>();
        double need = length - entry;
        if (need > le + 1) {
            Vec3 m = l.add(e).scale(0.5);
            Vec3 along = le > 1 ? e.subtract(l).normalize() : dir;
            Vec3 perp = new Vec3(-along.z, 0, along.x).scale(side);
            double half = le / 2;
            double h = Math.sqrt(Math.max(0, need * need / 4 - half * half));
            pts.add(m.add(perp.scale(h)));
        }
        pts.add(e);
        return new Route(pts, l);
    }

    /**
     * This route's remaining points in a salvo projectile's lane ({@code WeaponSpec.Lanes}): shift path sideways
     * {@code offset} blocks (sign gives side, like {@code side} in {@link #plan}), smoothly: path offset = offset
     * · min(1, s / exit) · min(1, r / converge), where s is path from route start, r is path to target. No shift
     * at start or target: projectile exits launch heading into its lane and converges on its own aim point
     * (target itself does not move). Offset route points (at turns use the bisector so both legs stay in lane;
     * above 120° use two points, one beside each leg: bisector would extend beyond 2·offset along path and swap
     * lane sides on a reversal). Add a point where lane entry ends (s = exit) or convergence begins (r =
     * converge) within a leg: between these, fly exactly parallel to the path. Requires route {@link #origin};
     * otherwise unchanged. Launch only: first leg runs from {@link #origin} to nearest unpassed point, valid only
     * before any point is captured.
     *
     * @param target aim point: projectile heads here after the last waypoint
     */
    public Route inLane(double offset, double exit, double converge, Vec3 target) {
        if (offset == 0 || origin == null) return this;
        List<Vec3> path = new ArrayList<>();
        path.add(origin);
        path.addAll(points.subList(next, points.size()));
        path.add(new Vec3(target.x, 0, target.z));
        double total = 0;
        for (int i = 1; i < path.size(); i++) total += horizontal(path.get(i - 1), path.get(i));
        // Points where offset stops growing and starts shrinking: within the leg, at least one block from its ends.
        double[] breaks = {Math.min(exit, total - converge), Math.max(exit, total - converge)};
        List<Vec3> pts = new ArrayList<>();
        List<Double> along = new ArrayList<>();
        double s = 0;
        for (int i = 1; i < path.size(); i++) {
            Vec3 a = path.get(i - 1), b = path.get(i);
            double len = horizontal(a, b);
            for (double at : breaks) {
                if (at > s + 1 && at < s + len - 1 && (along.isEmpty() || at > along.getLast() + 1)) {
                    pts.add(a.add(b.subtract(a).scale((at - s) / len)));
                    along.add(at);
                }
            }
            s += len;
            if (i < path.size() - 1) {
                pts.add(b);
                along.add(s);
            }
        }
        List<Vec3> out = new ArrayList<>(pts.size());
        for (int i = 0; i < pts.size(); i++) {
            Vec3 p = pts.get(i);
            Vec3 prev = i == 0 ? origin : pts.get(i - 1);
            Vec3 after = i == pts.size() - 1 ? path.getLast() : pts.get(i + 1);
            double sAt = along.get(i);
            double k = (exit > 0 ? Math.min(1, sAt / exit) : 1) * (converge > 0 ? Math.min(1, (total - sAt) / converge) : 1);
            for (Vec3 side : sides(prev, p, after)) out.add(p.add(side.scale(offset * k)));
        }
        return new Route(out, origin, operator);
    }

    /**
     * Unit lateral offsets at {@code p} between legs prev → p → next ({@link #across}): up to 120°, one along the
     * bisector, longer (1 / cos half-angle, at most 2) to keep both legs one unit from path; steeper, two, one
     * beside each leg (a reversal has no bisector and the lane must not switch sides).
     */
    private static List<Vec3> sides(Vec3 prev, Vec3 p, Vec3 next) {
        Vec3 in = across(prev, p), out = across(p, next);
        if (in == null) in = out;
        if (out == null) out = in;
        if (in == null) return List.of(Vec3.ZERO);
        Vec3 sum = in.add(out);
        double len = sum.length();
        // |in + out| = 2·cos(θ/2): less than 1 means a turn above 120°.
        if (len < 1) return List.of(in, out);
        return List.of(sum.scale(2 / (len * len)));
    }

    /** Horizontal unit sideways from a → b, toward {@code side} = +1 in {@link #plan}; null if points coincide. */
    @Nullable
    private static Vec3 across(Vec3 a, Vec3 b) {
        double dx = b.x - a.x, dz = b.z - a.z, len = Math.sqrt(dx * dx + dz * dz);
        return len < 1.0e-6 ? null : new Vec3(-dz / len, 0, dx / len);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        for (Vec3 p : points) {
            CompoundTag t = new CompoundTag();
            t.putDouble("x", p.x);
            t.putDouble("z", p.z);
            list.add(t);
        }
        tag.put("points", list);
        tag.putInt("next", next);
        if (origin != null) {
            tag.putDouble("origin_x", origin.x);
            tag.putDouble("origin_z", origin.z);
        }
        if (operator) tag.putBoolean("operator", true);
        return tag;
    }

    public static Route load(CompoundTag tag) {
        List<Vec3> pts = new ArrayList<>();
        for (Tag t : tag.getList("points", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            pts.add(new Vec3(c.getDouble("x"), 0, c.getDouble("z")));
        }
        Vec3 origin = tag.contains("origin_x") ? new Vec3(tag.getDouble("origin_x"), 0, tag.getDouble("origin_z")) : null;
        Route r = new Route(pts, origin, tag.getBoolean("operator"));
        r.next = Math.min(tag.getInt("next"), pts.size());
        return r;
    }
}
