package ua.zentix.incoming.nuclear.model;

import ua.zentix.base.api.BlackBody;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MushroomModelTest {
    /** Adjusting the eye at night ({@code Sight.adapted} in the light of the sky 0,17): the light appears so many times brighter. */
    private static final double NIGHT = 1 / Math.pow(0.17, 4);

    /** The ball rolls into a ring in 2,5·√(R/g): for 15 the kt is about 12 s; the share of the ring increases from 0 to 1. */
    @Test
    void ballRollsUpIntoARing() {
        double tr = MushroomModel.rollUpSeconds(15, false);
        assertTrue(tr > 9 && tr < 14, "15 kt: " + tr + " s");
        assertTrue(MushroomModel.rollUpSeconds(1, false) < tr);
        assertEquals(0, MushroomModel.rollUp(0, 15, false), 0);
        assertEquals(1, MushroomModel.rollUp(tr, 15, false), 1e-12);
        double last = 0;
        for (double t = 0; t <= 2 * tr; t += 0.05) {
            double r = MushroomModel.rollUp(t, 15, false);
            assertTrue(r >= last, t + " s");
            last = r;
        }
    }

    /**
     * On the outside, the ball is the ball itself (the entire fraction of the difference in the core at the edge, a smooth sphere), curled up, the edge mixed with air
     * ({@link MushroomModel#EDGE_HEAT}); the apparent temperature is not higher than the core, without a jump, only falling from the end of the
     *  second maximum.
     */
    @Test
    void edgeCoolsAsTheBallRollsUp() {
        double tr = MushroomModel.rollUpSeconds(15, false);
        assertEquals(1, MushroomModel.edgeShare(0.2 * tr, 15, false), 0);
        assertEquals(MushroomModel.EDGE_HEAT, MushroomModel.edgeShare(tr, 15, false), 1e-12);
        assertEquals(FireballModel.temperature(1, 15), MushroomModel.edgeTemperature(1, 15, false), 1e-9);
        double last = Double.MAX_VALUE, tm = FireballModel.secondMaximumSeconds(15);
        for (double t = tm; t < 600; t *= 1.01) {
            double edge = MushroomModel.edgeTemperature(t, 15, false);
            assertTrue(edge <= MushroomModel.coreTemperature(t, 15, false) + 1e-9, t + " s");
            assertTrue(edge <= last, t + " s: " + edge);
            assertTrue(last == Double.MAX_VALUE || last - edge < 0.02 * last, t + " s: jump " + last + " → " + edge);
            last = edge;
        }
    }

    @Test
    void capCarriesSoilOnlyNearTheGround() {
        double rf = FireballModel.maxRadius(2, false);
        assertEquals(1, MushroomModel.soil(2, 0, true), 0);
        assertEquals(1, MushroomModel.soil(2, 500, true), 0, "ground - always with soil");
        assertEquals(.02, MushroomModel.soil(15, 160, false), .005, "Grable: at the fallout-free height");
        // 2 kt on 302 m (ball 92 m): there is only condensation in the cap - when cooled it is white
        assertEquals(0, MushroomModel.soil(2, 302, false), 1e-6);
        double last = 1;
        for (double h = 0; h <= 3 * rf; h += rf / 16) {
            double s = MushroomModel.soil(2, h, false);
            assertTrue(s <= last, "higher - no more soil: " + h);
            last = s;
        }
    }

    /**
     * The light of the ball and the cap around ({@link MushroomModel#light}): at the surface - the brightness of the black body of its apparent temperature,
     *  further - like (R/d)²; in the daytime, after a second, the ball 15 kt in 5 km shines brighter than the sun, and through 20 s a curled cap - already
     *  not even a fraction of a percent of the day.
     */
    @Test
    void ballLightsItsSurroundings() {
        MushroomModel.Shape s = MushroomModel.shape(1, 15, 0, true);
        double surface = BlackBody.luminance(FlashLight.temperature(1, 15, true, s.capR()));
        assertEquals(surface, MushroomModel.light(s, 15, true, 0), 1e-9 * surface);
        assertEquals(surface / 4, MushroomModel.light(s, 15, true, 2 * s.capR()), 1e-9 * surface);
        assertTrue(MushroomModel.light(s, 15, true, 5_000) > 1, "1 s to 5 km: " + MushroomModel.light(s, 15, true, 5_000));
        MushroomModel.Shape late = MushroomModel.shape(20, 15, 0, true);
        assertTrue(MushroomModel.light(late, 15, true, 2_000) < 1e-3, "20 s to 2 km: " + MushroomModel.light(late, 15, true, 2_000));
    }

    /** The core of the cap is the same ball before folding and cools down by mixing after: the temperature does not jump and only drops. */
    @Test
    void coreCoolsWithoutAJump() {
        double tr = MushroomModel.rollUpSeconds(15, false);
        assertEquals(MushroomModel.coreTemperature(tr - 1e-6, 15, false), MushroomModel.coreTemperature(tr + 1e-6, 15, false), 0.01);
        double last = Double.MAX_VALUE;
        for (double t = 0.2; t < 900; t += 0.2) {
            double k = MushroomModel.coreTemperature(t, 15, false);
            assertTrue(k <= last && k > MushroomModel.AMBIENT_K, t + " s: " + k);
            last = k;
        }
    }

    /**
     * At night the 15 kt core glows for minutes: bright after one minute (brighter than a white wall at noon,
     * with eye adaptation), still visible after two and a half, invisible after ten. At 1 kt it fades sooner.
     */
    @Test
    void coreGlowsForMinutesAtNight() {
        assertTrue(night(60, 15) > 1, "60 s: " + night(60, 15));
        assertTrue(night(150, 15) > 0.05, "150 s: " + night(150, 15));
        assertTrue(night(600, 15) < 0.01, "600 s: " + night(600, 15));
        assertTrue(night(60, 1) < 0.05 * night(60, 15), "1 kt in a minute: " + night(60, 1));
    }

    private static double night(double t, double yieldKt) {
        return BlackBody.luminance(MushroomModel.coreTemperature(t, yieldKt, false)) * NIGHT;
    }

    /**
     * Mushroom: before detonation and after dispersal it is not present; cap - first the fireball itself (the sphere of its radius at its height,
     *  opaque), the ring grows from it.
     */
    @Test
    void shapeFollowsTheCloud() {
        assertNull(MushroomModel.shape(0, 15, 0, true));
        assertNull(MushroomModel.shape(MushroomModel.lifeSeconds(15) + 1, 15, 0, true));
        MushroomModel.Shape early = MushroomModel.shape(0.5, 15, 0, true);
        assertNotNull(early);
        assertEquals(0, early.ringR(), 0);
        assertEquals(FireballModel.radius(0.5, 15, true), early.capR(), 1e-9);
        assertEquals(FireballModel.radius(0.5, 15, true), early.ringB(), 1e-9);
        assertEquals(FireballModel.centreHeight(0.5, 0, 15, true), early.capY(), 1e-9);
        // ball - hot gas without droplets
        assertEquals(0, early.capDrops(), 0);
        for (double t = 1; t < MushroomModel.lifeSeconds(15); t += 3) {
            MushroomModel.Shape s = MushroomModel.shape(t, 15, 0, true);
            assertNotNull(s, t + " s");
            assertTrue(s.ringR() + s.ringA() <= s.capR() + 1e-9, t + " s: ring wider than cap");
            assertTrue(s.top() >= s.capY(), t + " s");
        }
        MushroomModel.Shape late = MushroomModel.shape(60, 15, 0, true);
        assertEquals(MushroomModel.RING * late.capR(), late.ringR(), 1e-9);
        double tau = late.capDrops() * 2 * Math.min(late.ringA(), late.ringB());
        assertTrue(tau > 30, "cap after a minute thick: " + tau);
    }

    /**
     * The ball becomes a cap of one shape: after the second maximum (the ball no longer grows jerkily), the shape numbers per hundredth of
     * seconds change by fractions of a percent - without a jump on the folding.
     */
    @Test
    void ballTurnsIntoTheCapWithoutAJump() {
        for (boolean surface : new boolean[]{true, false}) {
            double hob = surface ? 0 : 2 * FireballModel.maxRadius(15, false), dt = 0.01, from = 2 * FireballModel.secondMaximumSeconds(15);
            MushroomModel.Shape last = MushroomModel.shape(from, 15, hob, surface);
            for (double t = from + dt; t < 60; t += dt) {
                MushroomModel.Shape s = MushroomModel.shape(t, 15, hob, surface);
                double[] a = {last.capY(), last.capR(), last.ringR(), last.ringB(), last.top()};
                double[] b = {s.capY(), s.capR(), s.ringR(), s.ringB(), s.top()};
                for (int i = 0; i < a.length; i++) {
                    assertTrue(Math.abs(b[i] - a[i]) < 0.02 * s.capR() + 2, (surface ? "ground " : "air ") + t + " s, number " + i + ": " + a[i] + " → " + b[i]);
                }
                last = s;
            }
        }
    }

    /**
     * Substance cap. Drops: σ = 3·LWC/(2·ρw·r_e) - 0,075 1/m at 0,5 g/m³ and 10 µm, come with a ring (the ball has them no),
     *  and cap 15 kt after rise - τ ≈ 130 across the section of the ring, within 30–450 for a cumulus cloud of such a height.
     * NO₂: all that the explosion gave (share of NOx per power), - in cap volume; absorbs eight times more strongly in blue than in
     *  red (Bogumil et al. 2003).
     */
    @Test
    void capHoldsDropsAndTheNo2OfTheBurst() {
        assertEquals(0.075, MushroomModel.DROP_SIGMA, 1e-12);
        for (double kt : new double[]{1, 15, 1000}) {
            double hob = 240 * Math.cbrt(kt), tr = MushroomModel.rollUpSeconds(kt, false);
            assertEquals(0, MushroomModel.shape(0.2 * tr, kt, hob, false).capDrops(), 0, kt + " kt: drops in a ball");
            MushroomModel.Shape rolled = MushroomModel.shape(CloudModel.stabilizationSeconds(kt), kt, hob, false);
            assertEquals(MushroomModel.DROP_SIGMA, rolled.capDrops(), 1e-12, kt + " kt: drops in a ring");
            for (double t = 0.5; t < MushroomModel.lifeSeconds(kt); t *= 1.7) {
                MushroomModel.Shape s = MushroomModel.shape(t, kt, hob, false);
                double molecules = s.capNo2() * MushroomModel.capVolume(s);
                assertEquals(MushroomModel.NO2_SHARE * MushroomModel.NOX_PER_KT * kt * s.life(), molecules, 1e-9 * molecules, kt + " kt, " + t + " s");
            }
        }
        assertEquals(8.1, MushroomModel.NO2_CROSS[2] / MushroomModel.NO2_CROSS[0], 0.1);
        double stab = CloudModel.stabilizationSeconds(15);
        MushroomModel.Shape s = MushroomModel.shape(stab, 15, 592, false);
        double tau = s.capDrops() * 2 * Math.min(s.ringA(), s.ringB());
        assertTrue(tau > 100 && tau < 200, "15 kt after ascent: τ " + tau);
        // volume cap - spheroid: for a ball - its volume
        MushroomModel.Shape ball = MushroomModel.shape(0.5, 15, 592, false);
        assertEquals(4.0 / 3 * Math.PI * Math.pow(ball.capR(), 3), MushroomModel.capVolume(ball), 1e-6 * MushroomModel.capVolume(ball));
    }

    /** The rate at which the top of a cloud rises is a derivative of its height; the ball floats up at the same speed. */
    @Test
    void riseSpeedIsTheSlopeOfTheTop() {
        for (boolean surface : new boolean[]{false, true}) {
            for (double t = 0.5; t < 600; t += 7.3) {
                double slope = (CloudModel.top(t + 1e-3, 0, 15, surface) - CloudModel.top(t - 1e-3, 0, 15, surface)) / 2e-3;
                assertEquals(slope, CloudModel.riseSpeed(t, 0, 15, surface), 1e-4 * Math.max(slope, 1), t + " s");
                double ball = (FireballModel.centreHeight(t + 1e-3, 0, 15, surface) - FireballModel.centreHeight(t - 1e-3, 0, 15, surface)) / 2e-3;
                assertEquals(slope, ball, 1e-4 * Math.max(slope, 1), t + " s: ball");
            }
        }
    }

    /**
     * The mushroom is visible while it rises and while turbulence dissipates it: pairs of particles diverge by radius cap,
     * ⟨r²⟩ = g·ε·t³ (Richardson - Obukhov). Dispersion grows with the size of the cloud, so life grows with power - everywhere
     *  from 0,1 kt to 1 Mt, although 1 kt stabilizes twice as long as 15 kt (τ “Wospa”): the previous 4 stabilizations gave 1 kt
     * 45 minutes, and 15 kt - 24. 15 kt - 27 minutes, 1 Mt - more than an hour (“about an hour or more”, Glasstone and Dolan, §2.15).
     * The first half of the dispersion the entire mushroom is visible, but towards the end it is not.
     */
    @Test
    void lifeGrowsWithYield() {
        double prev = 0;
        for (double kt = 0.1; kt <= 1000.001; kt *= 1.02) {
            double life = MushroomModel.lifeSeconds(kt), r = CloudModel.capRadius(kt), td = MushroomModel.dispersalSeconds(kt);
            assertTrue(life > prev, kt + " kt: " + life + " s after " + prev);
            assertEquals(CloudModel.stabilizationSeconds(kt) + td, life, 1e-9, kt + " kt");
            assertEquals(r * r, MushroomModel.RICHARDSON * MushroomModel.DISSIPATION * td * td * td, 1e-9 * r * r, kt + " kt");
            prev = life;
        }
        assertEquals(27 * 60, MushroomModel.lifeSeconds(15), 60, "15 kt");
        assertTrue(MushroomModel.lifeSeconds(1) < MushroomModel.lifeSeconds(15), "1 kt");
        assertTrue(MushroomModel.lifeSeconds(1000) > 3600, "1 Mt: " + MushroomModel.lifeSeconds(1000));
        for (double kt : new double[]{1, 15, 1000}) {
            double stab = CloudModel.stabilizationSeconds(kt), td = MushroomModel.dispersalSeconds(kt);
            assertEquals(1, MushroomModel.shape(stab + 0.5 * td - 1, kt, 0, true).life(), 0, kt + " kt: scattering center");
            assertEquals(0.5, MushroomModel.shape(stab + 0.75 * td, kt, 0, true).life(), 1e-9, kt + " kt: melting");
            assertNull(MushroomModel.shape(MushroomModel.lifeSeconds(kt) + 1e-3, kt, 0, true), kt + " kt: dissipated");
        }
    }

    /**
     * Rising is the same law for a ball and a cloud: the top of the mushroom and the middle of the ring cap never fall - neither while the ball is folded into a ring (the shape goes from the ball to the cap), nor then. Air and ground blasting, 1, 15 and 1000 kt.
     */
    @Test
    void topAndRingNeverGoDown() {
        for (double kt : new double[]{1, 15, 1000}) {
            for (boolean surface : new boolean[]{false, true}) {
                double hob = surface ? 0 : 240 * Math.cbrt(kt), life = MushroomModel.lifeSeconds(kt);
                MushroomModel.Shape prev = null;
                for (double t = 0.005; t < life; t += t < 60 ? 0.005 : 0.5) {
                    MushroomModel.Shape s = MushroomModel.shape(t, kt, hob, surface);
                    if (s == null) break;
                    if (prev != null) {
                        String at = kt + " kt, " + (surface ? "ground" : "air") + ", " + t + " s";
                        assertTrue(s.top() >= prev.top() - 1e-9, at + ": top down " + prev.top() + " → " + s.top());
                        assertTrue(s.capY() >= prev.capY() - 1e-9, at + ": ring dropped " + prev.capY() + " → " + s.capY());
                    }
                    prev = s;
                }
            }
        }
    }
}
