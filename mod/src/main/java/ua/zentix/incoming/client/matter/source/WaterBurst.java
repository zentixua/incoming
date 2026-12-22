package ua.zentix.incoming.client.matter.source;

import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.matter.source.Shape;
import ua.zentix.matter.source.Unevenness;
import ua.zentix.incoming.client.fx.smoke.WaterBlast;

import java.util.ArrayList;
import java.util.List;

/**
 * A charge going off in water ({@link WaterBlast}): a column of drops thrown up, and the fine spray its fall drives out along the water.
 * No dust and no wave dust.
 */
public final class WaterBurst {
    static final double UNEVEN = 0.7;

    private WaterBurst() {}

    /**
     * Charge {@code c} {@code depth} m under the surface of water {@code waterDepth} m deep below it, its tank flying at ({@code vx},
     * {@code vz}) m/s along the water. The event's point is on the surface.
     */
    public static MatterSource of(Charge c, double depth, double waterDepth, double vx, double vz, long seed) {
        if (!(c.tnt() > 0)) return MatterSource.NONE;
        List<Emitter> out = new ArrayList<>();
        WaterBlast w = new WaterBlast(c.tnt(), depth, waterDepth);
        // products that break out above the water: half of a surface burst's ball, none from as deep as the ball's radius (est.)
        double air = 0.5 * Math.max(0, 1 - Math.max(0, depth) / (Burst.BALL_R * Math.cbrt(c.tnt())));
        if (air > 0) Burst.products(out, c.tnt() * air, c.freeCarbon(), 0, Amounts.NONE, Ground.WATER, seed);
        // the fuel burns over the water as over land, less of it the deeper the tank breaks (est.)
        Burst.fuel(out, new Charge(c.tnt(), c.freeCarbon(), c.fuel(), c.fuelKg() * 2 * air), 0, vx, 0, vz, Ground.WATER, seed + 1);
        double cube = Math.cbrt(c.tnt()), mouth = Math.max(0.5, 0.5 * cube);
        int jets = Burst.JETS;
        double drops = w.water * (1 - WaterBlast.MIST);
        // the drops' push on the air of the column: they drag along what is between them, a tenth of their momentum (est.)
        double push = 0.1 * drops * 0.5 * w.speed / CloudAir.RHO;
        for (int i = 0; i < jets; i++) {
            double az = 2 * Math.PI * (i + Unevenness.hash((int) seed, i, 1, 0)) / jets, tilt = w.cone * Unevenness.hash((int) seed, i, 2, 0);
            double x = Math.cos(az) * Math.sin(tilt), y = Math.cos(tilt), z = Math.sin(az) * Math.sin(tilt);
            out.add(Emitter.steady(Amounts.grains(drops / jets * Grains.drops(5e-4)).plus(Amounts.push(push * x / jets, push * y / jets, push * z / jets)),
                    0, 0.15 * w.rise, Shape.jet(mouth * x, mouth, mouth * z, x, y, z, mouth), Ground.WATER.dust, 0, seed + i));
        }
        double from = w.landing(), reach = w.surgeReach(), top = w.surgeTop(), s = 2 * reach / Math.max(w.speed, 1e-6);
        double mist = w.water * WaterBlast.MIST * Grains.drops(WaterBlast.MIST_DROP_R);
        // the falling column pushes out the air at its foot as fast as it falls
        double wind = 2 * Math.PI * w.radius * top * top * w.speed;
        out.add(Emitter.of(Amounts.matter(0, 0, 0, mist).plus(Amounts.outward(wind)), from, from + s, 6, new Emitter.Course() {
            @Override
            public double share(double f) {
                return 1 - Math.exp(-2 * f);
            }

            @Override
            public Shape shape(double f) {
                double at = w.radius + reach * (1 - Math.exp(-2 * f));
                return Shape.ring(0, Math.max(0, at - w.radius), at, 0.5 * top);
            }
        }, Ground.WATER.dust, UNEVEN, seed + 9));
        return MatterSource.of(out);
    }
}
