package ua.zentix.incoming.client.matter.source;

import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.matter.source.Shape;
import ua.zentix.incoming.client.fx.plume.Motor;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.LaunchJet;
import ua.zentix.incoming.client.fx.smoke.Matter;

import java.util.ArrayList;
import java.util.List;

/**
 * Motors: launches and trails are one law. Along each piece of the path the products go where the jet does: into the ground, whose dust
 * and outward flow they become ({@link LaunchJet#groundShare}), and into the air behind the nozzle.
 */
public final class Jets {
    static final double UNEVEN = 0.5;

    private Jets() {}

    /** Nozzle at age {@code age}, s: place, m, and unit direction of the jet; {@code thrust}: share of the motor's plateau. */
    public record Nozzle(double age, double x, double y, double z, double jx, double jy, double jz, double thrust) {}

    /**
     * What a motor's jet does to the ground during one tick, its nozzle on the way from {@code a} to {@code b}, heights over the ground; {@code lands}: share of the smoke going there that
     * its trail has not laid in the air on the way; {@code dust}: of the dust it raises, the same ({@link LaunchJet#columnDust}). Its heat and its push stay whole; the part in the air is the trail's.
     */
    public static MatterSource struck(Motor motor, Nozzle a, Nozzle b, Ground ground, double lands, double dust) {
        MatterSource s = of(motor, List.of(a, b), ground, 0, motor.exitRadius(), 3, 0, lands, dust);
        return new MatterSource(s.emitters().stream().filter(e -> e.shape(0).kind() == Shape.Kind.DISC).toList(), null);
    }

    /**
     * What a motor's trail is while its nozzle goes from {@code a} to {@code b}, that {@code high} m over the ground (NaN: not known); {@code share}: of all the motor gives. Far over the ground for the law of what that takes: its share is taken off already.
     * {@code dust}: kg of {@code ground}'s among it ({@link LaunchJet#columnDust}).
     */
    public static MatterSource trail(Motor motor, Nozzle a, Nozzle b, double radius, double share, double high, Ground ground, double dust, long seed) {
        Amounts lifted = ground.matter.loose ? ground.dust(dust * Grains.MIX_FINE, dust * Grains.MIX_COARSE) : Amounts.heat(0);
        MatterSource s = of(motor, List.of(a, b), ground, -1e6, radius, seed, b.jy < 0 && high > 0 ? high / -b.jy : Double.MAX_VALUE);
        return new MatterSource(s.emitters().stream().filter(e -> e.shape(0).kind() != Shape.Kind.DISC).map(e -> new Emitter(e.total().times(share).plus(lifted), e.keys(), e.dust(), .5, e.seed())).toList(), null);
    }

    /**
     * Matter of {@code motor} along {@code path}, over ground {@code ground} at height {@code floor}; {@code radius}: of the trail as its
     * matter leaves the flame, m (twice {@code TrailModel.Trail.sigma0}).
     */
    public static MatterSource of(Motor motor, List<Nozzle> path, Ground ground, double floor, double radius, long seed) { return of(motor, path, ground, floor, radius, seed, 0); }

    /**
     * A jet of push {@code k} m⁴/s² (thrust over the air's density) has run {@link #RUN} k^¼ √t after t s in still air, and is {@link #WIDE} of that wide on the mean (starting turbulent jets, Hill and Ouellette 1999;
     * half-width .11 of the way, Fischer et al. 1979). What the motor gives in a piece of its path lies along all that way: laid at the nozzle, all it gave while the missile still stood
     * became one ball on a thin neck.
     */
    static final double RUN = 2.7, WIDE = .055;

    /** The same, the air's part along the run of its jet, {@code most} m of it at most. */
    public static MatterSource of(Motor motor, List<Nozzle> path, Ground ground, double floor, double radius, long seed, double most) { return of(motor, path, ground, floor, radius, seed, most, 1, 1); }

    /** The same, of what strikes the ground the shares {@code lands} of the smoke and {@code raised} of the dust. */
    private static MatterSource of(Motor motor, List<Nozzle> path, Ground ground, double floor, double radius, long seed, double most, double lands, double raised) {
        List<Emitter> out = new ArrayList<>();
        double[] mass = new double[2];
        for (int i = 1; i < path.size(); i++) {
            Nozzle a = path.get(i - 1), b = path.get(i);
            double dt = b.age - a.age, thrust = 0.5 * (a.thrust + b.thrust);
            if (!(dt > 0) || !(thrust > 0)) continue;
            double x = 0.5 * (a.x + b.x), y = 0.5 * (a.y + b.y), z = 0.5 * (a.z + b.z), jx = 0.5 * (a.jx + b.jx), jy = 0.5 * (a.jy + b.jy),
                    jz = 0.5 * (a.jz + b.jz), len = Math.sqrt(jx * jx + jy * jy + jz * jz);
            jx /= len;
            jy /= len;
            jz /= len;
            double burn = dt * thrust, flow = motor.exhaust() * burn;
            // the jet leaves at its speed past the nozzle, which itself flies away from it
            double vx = (b.x - a.x) / dt, vy = (b.y - a.y) / dt, vz = (b.z - a.z) / dt, away = -(vx * jx + vy * jy + vz * jz);
            double push = flow * Math.max(0, motor.velocity() - away) / CloudAir.RHO;
            Amounts products = Amounts.heat(motor.heatFlow() * burn).plus(Amounts.gas(flow / CloudAir.RHO));
            if (motor.smoke() != null) {
                Matter.of(motor.smoke(), motor.smokeFlow() * burn, mass);
                products = products.plus(Amounts.matter(mass[0] * CloudModel.SOOT_K, 0, 0, mass[1] * CloudModel.DROP_K));
            }
            double struck = LaunchJet.groundShare(motor, y - floor, jy);
            if (struck > 0) {
                double l = LaunchJet.reach(y - floor, jy), r = LaunchJet.SPREAD * l + motor.exitRadius() * Math.sqrt(motor.nozzles());
                double dust = ground.matter.loose ? LaunchJet.DUST_PER_KG * flow * raised : 0; Amounts p = products;
                // the ground turns the jet's fall into outward flow and leaves its run along the ground
                Amounts g = new Amounts(p.soot() * lands, p.fine(), p.coarse(), p.mist() * lands, p.grains(), p.heat(), p.gas(), p.pushX(), p.pushY(), p.pushZ(), p.outward()).plus(ground.dust(dust * Grains.MIX_FINE, dust * Grains.MIX_COARSE))
                        .plus(Amounts.push(push * jx, 0, push * jz)).plus(Amounts.outward(push * Math.abs(jy))).times(struck);
                out.add(Emitter.steady(g, a.age, b.age, Shape.disc(x + jx * l, floor, z + jz * l, 2 * r, Math.max(r, 0.5)), ground.dust, UNEVEN,
                        seed + i));
            }
            if (struck < 1) {
                Amounts air = products.plus(Amounts.push(push * jx, push * jy, push * jz)).times(1 - struck);
                double dx = b.x - a.x, dy = b.y - a.y, dz = b.z - a.z;
                double run = Math.min(RUN * Math.sqrt(Math.sqrt(push / dt) * dt), most), wide = Math.max(radius, WIDE * run);
                Shape shape = run > 0 ? Shape.column(a.x + jx * run, a.y + jy * run, a.z + jz * run, dx - jx * run, dy - jy * run, dz - jz * run, wide)
                        : dx * dx + dy * dy + dz * dz > 1e-6 ? Shape.column(a.x, a.y, a.z, dx, dy, dz, radius) : Shape.jet(x, y, z, jx, jy, jz, radius);
                out.add(Emitter.steady(air, a.age, b.age, shape, ground.dust, 0, seed));
            }
        }
        return MatterSource.of(out);
    }
}
