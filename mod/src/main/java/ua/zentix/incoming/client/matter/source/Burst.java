package ua.zentix.incoming.client.matter.source;

import ua.zentix.blast.client.LandBlast;
import ua.zentix.blast.client.Shot;
import ua.zentix.blast.client.WaterBlast;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.blast.law.FuelBall;
import ua.zentix.incoming.nuclear.model.CraterModel;

import java.util.ArrayList;
import java.util.List;

/** A strike's charge going off: what it gives is the explosions library's law ({@link LandBlast}, {@link WaterBlast}); here only its charge, fuel, ground and crater. */
public final class Burst {
    private Burst() {}

    /** Charge {@code c}, its tank flying at ({@code vx}, {@code vy}, {@code vz}) m/s when it went off. */
    static Shot shot(Charge c, double vx, double vy, double vz) {
        return new Shot(c.tnt(), c.freeCarbon(), FuelBall.ballKg(c.fuelKg()), c.fuel().heatJPerKg, c.fuel().sootYield, vx, vy, vz);
    }

    /** Charge {@code c} at {@code hob} m above ground {@code ground}. The event's point is the charge. */
    public static MatterSource of(Charge c, Ground ground, double hob, double vx, double vy, double vz, long seed) {
        return of(c, ground, hob, vx, vy, vz, false, Double.POSITIVE_INFINITY, seed);
    }

    /** As above; {@code few}, {@code open}: {@link LandBlast.Place}. */
    public static MatterSource of(Charge c, Ground ground, double hob, double vx, double vy, double vz, boolean few, double open, long seed) {
        boolean digs = c.tnt() > 0 && ground != Ground.WATER && CraterModel.digs(CraterModel.chargeDepth(c.tnt(), ground.soil), Math.max(0, hob));
        double hole = digs ? CraterModel.chargeRadius(c.tnt(), ground.soil) : 0, volume = digs ? CraterModel.chargeVolume(c.tnt(), ground.soil) : 0;
        return LandBlast.of(shot(c, vx, vy, vz), new LandBlast.Place(ground.dug, hob, hole, volume, open, few, Ground.LIES), seed);
    }

    /** Charge {@code c} {@code depth} m under the surface of water {@code water} m deep. The event's point is on the surface. */
    public static MatterSource inWater(Charge c, double depth, double water, double vx, double vz, boolean few, long seed) {
        return WaterBlast.of(shot(c, vx, 0, vz), Math.max(0, depth), water, 1, few, seed);
    }

    /** Ground {@code volume} m³ thrown out of a hole of radius {@code r}, m, without heat: a body striking it. */
    public static MatterSource thrown(Ground ground, double volume, double r, long seed) {
        List<Emitter> out = new ArrayList<>();
        LandBlast.thrown(out, ground.dug, volume * ground.matter.density, r, 0, LandBlast.STEEP, false, false, seed);
        return MatterSource.of(out);
    }
}
