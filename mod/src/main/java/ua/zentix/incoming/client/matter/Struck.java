package ua.zentix.incoming.client.matter;

import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Wind;
import ua.zentix.incoming.client.far.FarBlasts;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.matter.source.Buried;
import ua.zentix.incoming.client.matter.source.Burst;
import ua.zentix.incoming.client.matter.source.Charge;
import ua.zentix.incoming.client.matter.source.Ground;
import ua.zentix.incoming.warhead.BuriedBlast;
import ua.zentix.matter.Matter;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.MatterSource;

import java.util.Locale;

/**
 * What a strike's charge gives the matter engine: the one place where that is said. The game ({@link MatterGame#strike}, {@link MatterGame#buried}) and the lab ({@code LabStrikes}) both make its event here,
 * as {@link Detonated} for a detonation; nothing here asks for the client.
 *
 * @param under  the bomb that broke out of the ground, null: the charge went off over it
 * @param ground what it stands on; WATER: the event's point is on the surface
 * @param high   of the charge over the ground, m
 * @param way    of its burning fuel, m/s ({@link #way})
 * @param few    its soil goes in fewer streams ({@link #few})
 * @param open   how far the ground lies open round it, m ({@link OurLand#open})
 * @param depth  of the charge under water, m
 * @param water  depth of the water, m
 * @param soaked the ground is wet with rain
 */
public record Struck(BlastSource source, @Nullable BuriedBlast under, Ground ground, double high, Vec3 way, boolean few, double open, double depth, double water, boolean soaked, long seed) {
    /** From here on, or in a raid, a crater's soil goes in fewer streams: a stream is thinner than a cell there. */
    private static final double FAR = 400;
    /** Strikes within the last two seconds that make a raid. */
    private static final int RAID = 6;

    /** Fuel flies on as the weapon did, along {@code axis}; without fuel, or where the way is not known, nothing does. */
    public static Vec3 way(BlastSource source, @Nullable Vec3 axis) {
        return axis == null || source.weapon() == null || source.fuelKg() <= 0 ? Vec3.ZERO : axis.normalize().scale(source.weapon().spec().airframe().diveSpeed() * 20);
    }

    /** Whether a strike at the clock's {@code born}, s, is one of a raid or far from the eye. */
    public static boolean few(Matter matter, double born, Vec3 at, Vec3 eye) {
        long now = Math.round(born * 20); int raid = 0;
        for (Matter.Event e : matter.events()) { long b = Math.round(e.born() * 20); if (bursts(e.source()) && now >= b && now - b < 40) raid++; }
        return raid >= RAID || at.distanceTo(eye) > FAR;
    }

    /** A charge has gone off there: it drives a wave over land or throws water up. */
    private static boolean bursts(MatterSource s) { return s.wave() != null || s.emitters().stream().anyMatch(e -> e.dust() == Dust.WATER); }

    public MatterSource matter() {
        double carbon = source.explosive().freeCarbon();
        if (under != null && ground == Ground.WATER) return column(under.airCharge(BlastSource.hole()), carbon, seed);
        Charge c = new Charge(source.chargeKg(), carbon, source.fuel(), source.fuelKg());
        if (ground == Ground.WATER) return Burst.inWater(c, depth, water, way.x, way.z, few, seed);
        MatterSource s = under != null ? Buried.of(under, carbon, ground, BlastSource.hole(), open, seed) : Burst.of(c, ground, high, way.x, way.y, way.z, few, open, seed);
        return soaked ? s.soaked() : s;
    }

    /** Water thrown by the part {@code kg} TNT of a bomb's charge that reaches it from the ground below. */
    static MatterSource column(double kg, double freeCarbon, long seed) { return Burst.inWater(Charge.bare(kg, freeCarbon), 0, Double.POSITIVE_INFINITY, 0, 0, false, seed); }

    /** Its event at the charge {@code at} over ground of height {@code base}, lit by the fire {@code model} knows. */
    public Matter.Event give(Detonated.Maker to, Vec3 at, double base, CloudModel model) {
        return to.make(matter(), ground == Ground.WATER ? new Vec3(at.x, base, at.z) : at, base, seed, false).sudden().glow(new Fireball(model));
    }

    /** The words by which the lab plays the same strike from the same place ({@code LabStrikes}): all that its matter depends on but the shape of the land; {@code land}: what lies round it, whose dust the wave lifts, {@code wind}: the world's. */
    public String words(Vec3 at, double base, Ground land, Wind wind, Vec3 eye) {
        return String.format(Locale.ROOT, "weapon=%s kg=%s fuel=%s under=%s earth=%s land=%s high=%s way=%s:%s:%s raid=%d open=%s depth=%s water=%s soaked=%d seed=%d x=%s z=%s base=%s winddir=%s windspeed=%s eyes=%.2f:%.2f:%.2f", source.weapon() == null ? "none" : source.weapon().name().toLowerCase(Locale.ROOT),
                source.chargeKg(), source.fuelKg(), under == null ? "none" : under.tnt() + ":" + under.depth(), ground.name().toLowerCase(Locale.ROOT), land.name().toLowerCase(Locale.ROOT), high, way.x, way.y, way.z, few ? 1 : 0, open, depth, water, soaked ? 1 : 0, seed, at.x, at.z, base, wind.direction(), wind.speed(), eye.x, eye.y, eye.z);
    }

    /** The light of a charge's fire on its smoke. */
    record Fireball(CloudModel model) implements Matter.Glow {
        private static final double[] LIGHT = new double[4];

        @Override public double end() { return model.fireSeconds; }

        @Override
        public void at(double age, double[] out) {
            out[3] = FarBlasts.held(model, age, out); if ((float) out[3] <= 0) return;
            model.emittedLight(age, LIGHT); System.arraycopy(LIGHT, 0, out, 4, 3);
        }
    }
}
