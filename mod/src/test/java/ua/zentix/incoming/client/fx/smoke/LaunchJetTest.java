package ua.zentix.incoming.client.fx.smoke;

import ua.zentix.base.api.Stability;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.ClientWeaponSpec;
import ua.zentix.incoming.client.fx.plume.Motor;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.strike.WeaponType;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A launch jet on the ground: how far it reaches as a jet (Morton length), what the ground takes and the column between. */
class LaunchJetTest {
    private static Motor motor(WeaponType w) {
        return ClientWeaponSpec.of(w).airframe(false).far().stage(FlightPhase.BOOST).motor();
    }

    /**
     * Morton length M^¾/F^½ from engine spec: for “Grad” (10,5 kg/s, 2 000 m/s, ~50 MW in air) - ~40 m, at the
     *  Shahed accelerator - ~24 m, at the rocket accelerator - ~41 m, at the first stage of the ICBM - ~100 m.
     */
    @Test
    void mortonLengthFromThePassport() {
        Motor grad = motor(WeaponType.ROCKET);
        double m = grad.exhaust() * grad.velocity() / 1.225, f = 9.80665 * grad.heatFlow() / (1.225 * 1005 * 288.15);
        assertEquals(Math.pow(m, 0.75) / Math.sqrt(f), LaunchJet.mortonLength(grad), 1e-9);
        assertEquals(40, LaunchJet.mortonLength(grad), 3);
        assertEquals(24, LaunchJet.mortonLength(motor(WeaponType.DRONE)), 3);
        assertEquals(41, LaunchJet.mortonLength(motor(WeaponType.MISSILE)), 4);
        assertEquals(104, LaunchJet.mortonLength(motor(WeaponType.NUKE)), 10);
    }

    /**
     * The jet touches the ground half-width: vertically downward - at the height of the nozzle, sideways - at the height / 0,094, upwards - never; at the nozzle
     *  at 2,5 m above the ground under 30° “Grad” gives its products to the cloud until it flies ~35 m.
     */
    @Test
    void jetHitsTheGroundWithinItsMortonLength() {
        assertEquals(10, LaunchJet.reach(10, -1), 1e-9);
        assertEquals(10 / LaunchJet.SPREAD, LaunchJet.reach(10, 0), 1e-6);
        assertEquals(Double.POSITIVE_INFINITY, LaunchJet.reach(10, 0.5));
        Motor grad = motor(WeaponType.ROCKET);
        double sin = Math.sin(Math.toRadians(30)), cos = Math.cos(Math.toRadians(30));
        double fed = -1;
        for (double s = 0; s < 200; s += 0.5) {
            if (LaunchJet.groundShare(grad, 2.5 + s * sin, -sin) < 0.5) {
                fed = s;
                break;
            }
        }
        double l0 = 2.5 / (sin + LaunchJet.SPREAD * cos), k = sin + LaunchJet.SPREAD * cos;
        // ℓ = (2,5 + s·sin)/k ≤ L_M
        assertEquals((LaunchJet.mortonLength(grad) * k - 2.5) / sin, fed, 0.6);
        assertTrue(fed > 20 && fed < 50, "presentation path " + fed + " (ℓ at the pipe " + l0 + ")");
        // shahed from the rail at 2 m under 15° - half the accelerator path
        assertTrue(LaunchJet.groundShare(motor(WeaponType.DRONE), 2, -Math.sin(Math.toRadians(15))) > 0.5);
        assertTrue(LaunchJet.groundShare(motor(WeaponType.DRONE), 20, -Math.sin(Math.toRadians(15))) < 0.5);
    }

    /**
     * The ground's share of the products falls smoothly over the jet-to-plume transition (a factor 5 of reach over the Morton length,
     * Papanicolaou and List 1988), half at L_M: a switch there leaves a hole in the missile's trail where the jet leaves the
     * ground (the last cloud point carries 0.031 of the trail's matter, the next the whole of it). The cloud holds about what the
     * switch gives it.
     */
    @Test
    void theGroundsShareFallsSmoothlyThroughTheTransition() {
        for (WeaponType w : new WeaponType[]{WeaponType.ROCKET, WeaponType.MISSILE, WeaponType.DRONE}) {
            Motor m = motor(w);
            double lm = LaunchJet.mortonLength(m), sin = Math.sin(Math.toRadians(35)), cos = Math.cos(Math.toRadians(35));
            double k = sin + LaunchJet.SPREAD * cos, h0 = 2;
            assertEquals(1, LaunchJet.groundShare(m, lm / Math.sqrt(5) * k * 0.99, -sin), 1e-9, w + ": jet-like, all to the ground");
            assertEquals(0.5, LaunchJet.groundShare(m, lm * k, -sin), 1e-9, w + ": half at the Morton length");
            assertEquals(0, LaunchJet.groundShare(m, lm * Math.sqrt(5) * k * 1.01, -sin), 1e-9, w + ": plume-like, none");
            double last = LaunchJet.groundShare(m, h0, -sin), fed = 0, step = 0.25, switched = 0;
            for (double s = step; s < 400; s += step) {
                double g = LaunchJet.groundShare(m, h0 + s * sin, -sin);
                assertTrue(g <= last + 1e-12, w + ": never rises on the climb");
                assertTrue(last - g < 0.03, w + ": no switch at path " + s + " m: " + last + " → " + g);
                // a point laid here carries what the ground does not take: never a hole against its neighbour
                assertTrue(Math.abs(LaunchJet.pointMatter(g, 0) - LaunchJet.pointMatter(last, 0)) < 0.03);
                fed += g * step;
                if (g >= 0.5) switched += step;
                last = g;
            }
            assertEquals(switched, fed, 0.3 * switched, w + ": the cloud holds about what the switch at L_M gave it (path fed, m)");
        }
        assertEquals(1, LaunchJet.pointMatter(0, 0.03), 1e-12, "past the transition: the whole trail");
        assertEquals(0.03, LaunchJet.pointMatter(1, 0.03), 1e-12, "jet-like: the jet column only");
        // what hangs in the jet and what has landed are the products once: both were given whole
        for (double ground = 0; ground <= 1; ground += 0.1) for (double column : new double[]{0, 0.03, 0.4, 1}) for (double laid : new double[]{0.24, 0.57, 1})
            assertEquals(laid * (1 - ground) + ground, laid * LaunchJet.pointMatter(ground, column) + ground * LaunchJet.lands(column, laid), 1e-12, ground + " " + column + " " + laid);
        // a Grad's trail is laid along its real burn: at the game's speed it carries half of the smoke, and the ground keeps the other half
        var grad = ClientWeaponSpec.of(WeaponType.ROCKET).airframe(false).far().stage(FlightPhase.BOOST).trail();
        double speed = 193, laid = grad.inverseSpeed(speed, 0) * speed;
        assertTrue(laid > 0.4 && laid < 0.7 && LaunchJet.lands(1, laid) > 0.3, "laid " + laid);
    }

    /**
     * While the jet hits the ground, its products are a cloud near the ground, but between the nozzle and the ground they are carried by the jet itself: under the rocket a
     *  column is visible to the cloud (launch frame from behind, F4: in 3.5.x on 1,5 s under the rocket it was empty - all points of the trail before ~38 m heights
     *  were given over entirely to the cloud). Column - substance per meter ṁ/u(x), u(x) = u₀·B·d′/x: does not depend on how quickly
     * the rocket was moving when it was at this point, and behind the flame, up to Morton’s length, it can be seen.
     */
    @Test
    void jetColumnStandsBetweenNozzleAndGround() {
        var stage = ClientWeaponSpec.of(WeaponType.MISSILE).airframe(false).far().stage(FlightPhase.BOOST);
        Motor m = stage.motor();
        var trail = stage.trail();
        double flame = stage.flame(ua.zentix.base.api.Air.SEA, ua.zentix.base.api.Air.SEA).flame(), morton = LaunchJet.mortonLength(m);
        double[] look = new double[ua.zentix.incoming.client.fx.plume.TrailModel.LOOK];
        for (double v : new double[]{3, 10, 30}) {
            double inv = ua.zentix.incoming.client.fx.plume.TrailModel.inverseSpeed(v, 0);
            for (double x = 1.5 * flame; x <= morton; x += 1) {
                double share = LaunchJet.column(m, x, inv);
                assertTrue(share > 0 && share <= 1, "share " + share);
                // substance per meter of column - from the jet, and not from the speed of the rocket, as long as the column is less than the required trace
                if (share < 1) assertEquals(m.velocity() * LaunchJet.JET_DECAY * LaunchJet.diameter(m) / x, 1 / (share * inv), 1e-6 * x + 1e-6);
                ua.zentix.incoming.client.fx.plume.TrailModel.look(trail, 0.5, inv, 0, 0, 0, 0, 0.01, Stability.D, share, share, look);
                assertTrue(look[1] > 0.3, "pillar in " + x + " m behind the nozzle (rocket " + v + " m/s) visible: opacity " + look[1]);
            }
        }
        // at the nozzle the jet is faster than any projectile: the column there is less frequent than the trace
        assertTrue(LaunchJet.column(m, 1, ua.zentix.incoming.client.fx.plume.TrailModel.inverseSpeed(30, 0)) < 0.05);
    }
}
