package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.strike.WeaponType;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Launch cloud on the strike cloud's laws (Artem, 29.11: launch smoke as strike clouds; "too intrusive" in play): the visible
 * life a·W^⅓ of the TNT mass with its buoyant heat, reached by thinning without a step; the smoke starts as the wall jet's
 * stalled air, low and wide (launch footage: 122/128 mm smoke along the ground at 1–2 launcher heights); stable puff identity.
 */
class LaunchCloudLifeTest {
    private static LaunchCloud grad() {
        return LaunchProbeTest.launch(LaunchProbeTest.KINDS[0], 1);
    }

    /** One Grad rocket's cloud held 991 s and a cruise missile's 3600 s by the optical threshold; now the strike law's a·W^⅓. */
    @Test
    void lifeIsTheStrikeLaw() {
        for (LaunchProbeTest.Kind k : LaunchProbeTest.KINDS) {
            LaunchCloud c = LaunchProbeTest.launch(k, 1);
            double a = CloudModel.LIFE_AIR + (CloudModel.LIFE_SOIL - CloudModel.LIFE_AIR) * Math.min(1, c.loftedShare() / CloudModel.LOFT_FULL);
            double law = a * Math.cbrt(c.tntEquivalent());
            assertEquals(law, c.life(), 1e-6 * law, k.w() + ": life");
            assertTrue(c.life() < 330, k.w() + " visible " + c.life() + " s");
            // the drawn share thins without a step and ends where the drawn optical depth is the visibility threshold, as a strike cloud's
            double last = c.cloudShare(0), lastGround = c.groundShare(0);
            for (double t = 0.05; t <= c.life() + 1; t += 0.05) {
                double s = c.cloudShare(t), g = c.groundShare(t);
                assertTrue(s <= last + 1e-12 && (last - s < 0.01 || s == 0 && c.tau(t - 0.05) * last < 1.01 * CloudModel.SEEN),
                        k.w() + ": cloud thins without a step at " + t);
                assertTrue(g <= lastGround + 1e-12 && (lastGround - g < 0.01 || g == 0 && c.groundTau(t - 0.05) * lastGround < 1.01 * CloudModel.SEEN),
                        k.w() + ": ground dust thins without a step at " + t);
                last = s;
                lastGround = g;
            }
            assertEquals(0, c.cloudShare(c.life()), 0);
            assertTrue(c.groundShare(CloudModel.SKIRT_LIFE * c.life() + 0.01) == 0, k.w() + ": ground dust ends on the skirt's clock");
        }
        // stone: products alone live as an airburst's (a = 7 s·kg^-⅓)
        LaunchCloud stone = LaunchProbeTest.launch(LaunchProbeTest.KINDS[0], 0);
        assertEquals(CloudModel.LIFE_AIR * Math.cbrt(stone.tntEquivalent()), stone.life(), 1e-6 * stone.life());
    }

    /** The products stop with the air the wall jet has slowed to the wind (V = I/(ρU)): low and wide, then a slow lift. */
    @Test
    void smokeLiesLowAtFirst() {
        LaunchCloud c = grad();
        Thermal th = c.thermal();
        assertTrue(th.height(5) < 10, "centre at 5 s " + th.height(5));
        assertTrue(th.sigmaH(1) > 4, "wide from the start " + th.sigmaH(1));
        double g = Thermal.buoyancy(c.heat()) / c.stalled();
        assertTrue(g < 0.5, "start excess g' " + g + " m/s²: a few kelvin");
    }

    /** The cloud and its ground dust keep their puff numbers every emission (SmokeJitterTest's identity law). */
    @Test
    void slotsAreStable() {
        LaunchCloud c = grad();
        List<Integer> slots = new ArrayList<>();
        SmokeGrid.Sink sink = new SmokeGrid.Sink() {
            @Override public void slot(int id) { slots.add(id); }
            @Override public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double soot,
                                          double dust, double water, float r, float g, float b, double kelvin, double rise) {}
        };
        double s0 = SmokeGrid.seconds(0);
        for (double t = 0.5; t < c.life(); t += 7) {
            slots.clear();
            assertTrue(c.emit(s0 + t, sink));
            assertEquals(List.of(LaunchCloud.SLOT_CLOUD, LaunchCloud.SLOT_GROUND), slots, "at " + t);
        }
        assertFalse(c.emit(s0 + c.life() + 1, sink));
    }
}
