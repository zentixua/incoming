package ua.zentix.incoming.client.fx;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import ua.zentix.incoming.client.flight.FlightTrack;
import ua.zentix.incoming.client.flight.FlightTracks;
import ua.zentix.incoming.client.fx.particle.Fx;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.guidance.Ballistics;
import ua.zentix.incoming.strike.WeaponSpec;

/**
 * Decoy flares a weapon drops near its target ({@link WeaponSpec.Decoys}): seen from the flight's track alone, near and far, so
 * the server sends nothing for them. A pair every {@code gap} ticks of the flight, thrown to both sides and down: a white-hot
 * magnesium point that falls and burns out in some three seconds, with a soft glow around it.
 */
public final class Flares {
    /** Burn time, ticks, and its spread (est.: decoy flares burn 3–5 s). */
    private static final int LIFE = 60, LIFE_SPREAD = 20;

    private Flares() {}

    /** Once per client tick after {@code FlightTracks.tick}, while the level runs. */
    public static void tick(ClientLevel level) {
        double t = FlightTracks.now() - 1;
        for (FlightTrack track : FlightTracks.all()) {
            WeaponSpec.Decoys d = track.weapon == null ? null : track.weapon.spec().decoys();
            if (d == null || track.isDead() || !track.covers(t) || !route(FlightPhase.byId(track.phase(t)))) continue;
            if ((long) track.age(t) % d.gap() != 0) continue;
            double[] at = new double[3];
            track.at(t, at);
            Vec3 aim = track.aim(t);
            if (d.dropping(Math.hypot(aim.x - at[0], aim.z - at[2]))) pair(level, new Vec3(at[0], at[1], at[2]), track.velocity(t));
        }
    }

    /** Past its launch and not yet spent. */
    private static boolean route(FlightPhase ph) {
        return ph == FlightPhase.CRUISE || ph == FlightPhase.POP_UP || ph == FlightPhase.TERMINAL;
    }

    private static void pair(ClientLevel level, Vec3 at, Vec3 v) {
        Vec3 flat = new Vec3(-v.z, 0, v.x);
        Vec3 side = flat.lengthSqr() < 1e-8 ? new Vec3(1, 0, 0) : flat.normalize();
        var r = level.random;
        for (int s = -1; s <= 1; s += 2) {
            int life = LIFE + r.nextInt(LIFE_SPREAD);
            Vec3 out = v.scale(0.35).add(side.scale(s * (0.35 + 0.15 * r.nextDouble()))).add(0, -0.15 - 0.1 * r.nextDouble(), 0);
            // presentation: the glow is the glare a burning magnesium flare leaves in the eye and the lens
            Fx.spark().color(0xFFFFFF, 0xFFD9A0).size(0.35f, 0.18f).hdr(12).fadeIn(0).fadeFrom(0.85f).streak(1).drag(0.96f)
                    .gravity((float) Ballistics.GRAVITY).life(life).vel(out).spawn(level, at);
            Fx.flash().color(0xFFF0D8, 0xFFB060).size(2.2f, 1.2f).alpha(0.55f).fadeIn(0).fadeFrom(0.8f).drag(0.96f)
                    .gravity((float) Ballistics.GRAVITY).wind(0).life(life).vel(out).spawn(level, at);
        }
    }
}
