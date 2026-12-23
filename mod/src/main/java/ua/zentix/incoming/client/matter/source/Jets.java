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
     * Matter of {@code motor} along {@code path}, over ground {@code ground} at height {@code floor}; {@code radius}: of the trail as its
     * matter leaves the flame, m (twice {@code TrailModel.Trail.sigma0}).
     */
    public static MatterSource of(Motor motor, List<Nozzle> path, Ground ground, double floor, double radius, long seed) {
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
                double dust = ground.matter.loose ? LaunchJet.DUST_PER_KG * flow : 0;
                // the ground turns the jet's fall into outward flow and leaves its run along the ground
                Amounts g = products.plus(ground.dust(dust * Grains.MIX_FINE, dust * Grains.MIX_COARSE))
                        .plus(Amounts.push(push * jx, 0, push * jz)).plus(Amounts.outward(push * Math.abs(jy))).times(struck);
                out.add(Emitter.steady(g, a.age, b.age, Shape.disc(x + jx * l, floor, z + jz * l, 2 * r, Math.max(r, 0.5)), ground.dust, UNEVEN,
                        seed + i));
            }
            if (struck < 1) {
                Amounts air = products.plus(Amounts.push(push * jx, push * jy, push * jz)).times(1 - struck);
                double dx = b.x - a.x, dy = b.y - a.y, dz = b.z - a.z;
                Shape shape = dx * dx + dy * dy + dz * dz > 1e-6 ? Shape.column(a.x, a.y, a.z, dx, dy, dz, radius) : Shape.jet(x, y, z, jx, jy, jz, radius);
                out.add(Emitter.steady(air, a.age, b.age, shape, ground.dust, 0, seed));
            }
        }
        return MatterSource.of(out);
    }
}
