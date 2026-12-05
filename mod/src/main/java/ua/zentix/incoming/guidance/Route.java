package ua.zentix.incoming.guidance;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.phys.Vec3;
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
            double lead = h == null ? 1 : lead(from, wp, after, speed, h.cruise());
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
     * Aircraft, ch. 11 "fillets"), plus the roll-in ({@link WeaponSpec.Envelope#onset}). The fillet fits between the
     * legs: it starts no earlier than the leg in and ends no later than the leg out (a turn near 180° has no fly-by
     * and is flown as late as the legs allow). Without {@code from} the turn counts as 90°.
     */
    static double lead(@Nullable Vec3 from, Vec3 wp, Vec3 after, double speed, WeaponSpec.Envelope e) {
        double bx = after.x - wp.x, bz = after.z - wp.z;
        double legs = Math.sqrt(bx * bx + bz * bz);
        double turn = Math.PI / 2;
        if (from != null) {
            double ax = wp.x - from.x, az = wp.z - from.z;
            legs = Math.min(legs, Math.sqrt(ax * ax + az * az));
            if (ax * ax + az * az > 1e-6 && bx * bx + bz * bz > 1e-6) turn = Math.abs(Math.atan2(ax * bz - az * bx, ax * bx + az * bz));
        }
        double fillet = turn < Math.PI - 1e-6 ? e.radius(speed) * Math.tan(turn / 2) : Double.POSITIVE_INFINITY;
        return Math.min(fillet, legs) + e.onset(speed);
    }

    /** Remaining horizontal path length: to next point, through points, then last point to target. */
    public double remaining(Vec3 pos, Vec3 target) {
        double len = 0;
        Vec3 at = pos;
        for (int i = next; i < points.size(); i++) {
            len += horizontal(at, points.get(i));
            at = points.get(i);
        }
        return len + horizontal(at, target);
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
