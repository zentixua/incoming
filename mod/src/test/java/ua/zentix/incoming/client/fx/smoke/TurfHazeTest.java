package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.nuclear.model.BlastLitter;
import ua.zentix.incoming.nuclear.model.ChemicalFront;
import ua.zentix.incoming.nuclear.model.DustModel;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.util.Stability;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The low haze of a strike on a meadow lives its law: the soil torn turf frees over the ring the front tears
 * ({@link GroundDust#turfSoil}) is the same wave
 * layer as loose soil's, so its fines stay up for minutes and drift with the wind. Measure: the wide low layer's optical depth
 * seen across the wind at eye height (1.6 m), the most over every crosswind line from the site downwind (the haze drifts:
 * at 3 m/s it is 180 m off at a minute). Reference: field footage of surface bursts on grass, a see-through beige low haze
 * over the site for one to two minutes (est.), never gone in seconds, never a brown wall (the turf's whole soil supply: τ 30–40
 * at 3–5 s). The light 3 m/s wind here is the slow end: a cruise missile's layer at its densest line is τ 2–6 at 10 s,
 * 0.5–2 at 30 s and still a haze at a minute; a 6–7 m/s wind halves it at 10 s and carries it off sooner.
 */
class TurfHazeTest {
    private static final CloudModel.Air AIR = new CloudModel.Air(CloudModel.N_STANDARD, 3, 0, 0.1, (int) Stability.C, 0.5);
    private static final double EYE = 1.6;

    @Test
    void meadowHazeLastsMinutesAndIsNoWall() {
        CloudModel missile = meadow(WeaponType.MISSILE);
        double t10 = layer(missile, 10), t30 = layer(missile, 30), t60 = layer(missile, 60), t120 = layer(missile, 120);
        assertTrue(t10 > 2 && t10 < 6, "10 s: " + t10);
        assertTrue(t30 > 0.5 && t30 < 2, "30 s: " + t30);
        assertTrue(t60 > 0.2, "a minute: still a visible haze, " + t60);
        assertTrue(t120 < 0.3 && t120 < 0.5 * t60, "two minutes: thinned out, " + t120);
        for (double t = 1; t <= 30; t += 1) assertTrue(layer(missile, t) < 9, t + " s: no brown wall, " + layer(missile, t));
    }

    /**
     * From the front's passage the freed soil lies over the whole torn ring, not only under the cloud's foot: at 3 s the layer's
     * column across the wind at 0.7 of the turf-tearing radius (the grass ring's own law) is a visible haze, and the soil lies
     * where the front tore the turf, nothing beyond it.
     */
    @Test
    void earlyLayerCoversTheTornRing() {
        for (WeaponType w : new WeaponType[]{WeaponType.MISSILE, WeaponType.DRONE}) {
            CloudModel m = meadow(w);
            double torn = tornRadius(BlastSource.of(w, false).chargeKg());
            double mid = column(m, 3, 0, 0.7 * torn), side = column(m, 3, 0, -0.7 * torn), past = column(m, 1, 0, 1.6 * torn);
            assertTrue(mid > 0.05 && side > 0.05, w + ": 3 s at 0.7 of the torn " + torn + " m: " + mid + ", " + side);
            assertTrue(past < 0.1 * mid, w + ": 1 s, beyond the torn ring: " + past);
        }
    }

    /** Turf-tearing radius of a surface burst of {@code kg} TNT, m (the grass ring's law). */
    static double tornRadius(double kg) {
        ChemicalFront front = ChemicalFront.cached(kg, true);
        double torn = 0;
        for (double r = 1; r < 300; r += 0.5) if (BlastLitter.tearsTurf(front, r, 0)) torn = r;
        return torn;
    }

    /** Vertical optical depth of the wave-lifted ground layer over ground point (x, z) at age t. */
    static double column(CloudModel m, double t, double x, double z) {
        double sum[] = new double[1];
        m.blobs(t, new CloudModel.Blobs() {
            public void blob(double bx, double by, double bz, double sh, double sv, double soot, double dust, double water, double k, double rise) {}
            public void ground(double bx, double by, double bz, double sh, double sv, double dust, double k) {
                if (sh > 0) sum[0] += DustModel.K_MIX * dust / (2 * Math.PI * sh * sh)
                        * Math.exp(-0.5 * ((bx - x) * (bx - x) + (bz - z) * (bz - z)) / (sh * sh));
            }
            public void tube(double ax, double ay, double az, double sa, double ma, double bx, double by, double bz, double sb, double mb, double k, double rise) {}
        });
        return sum[0];
    }

    /** A Shahed-136 (50 kg) leaves less haze than a cruise missile (150 kg), and it thins sooner; both live their law. */
    @Test
    void smallerChargeLeavesLessHaze() {
        CloudModel drone = meadow(WeaponType.DRONE), missile = meadow(WeaponType.MISSILE);
        for (double t : new double[]{10, 30, 60}) assertTrue(layer(drone, t) < layer(missile, t), t + " s");
        assertTrue(layer(drone, 30) > 0.2, "30 s: " + layer(drone, 30));
        assertTrue(layer(drone, 60) > 0.05, "a minute: " + layer(drone, 60));
    }

    /** Turf gives less than bare soil: the roots hold the sod. */
    @Test
    void turfGivesLessThanBareSoil() {
        var dirt = new GroundDust.Ground(GroundDust.Ground.filled(1), GroundDust.Ground.filled(0), GroundDust.Ground.filled(0),
                GroundDust.Ground.filled(0), (a, b) -> 0);
        CloudModel bare = new CloudModel(BlastSource.of(WeaponType.MISSILE, false), AIR, false, 0, dirt), grass = meadow(WeaponType.MISSILE);
        for (double t : new double[]{5, 10, 30}) assertTrue(layer(grass, t) < 0.2 * layer(bare, t), t + " s");
    }

    /**
     * The stem over a meadow: the crater's share and the torn turf's soil drawn into the cloud make a column the eye cannot see
     * through for its first ten seconds (as in footage of 100-250 kg bursts), which thins with the cloud and never ends in a cut;
     * bare soil feeds it more.
     */
    @Test
    void meadowStemIsAColumnThatThinsWithTheCloud() {
        CloudModel missile = meadow(WeaponType.MISSILE);
        var dirt = new GroundDust.Ground(GroundDust.Ground.filled(1), GroundDust.Ground.filled(0), GroundDust.Ground.filled(0),
                GroundDust.Ground.filled(0), (a, b) -> 0);
        CloudModel bare = new CloudModel(BlastSource.of(WeaponType.MISSILE, false), AIR, false, 0, dirt);
        assertTrue(stem(missile, 5) > 5, "5 s: " + stem(missile, 5));
        assertTrue(stem(missile, 10) > 2, "10 s: " + stem(missile, 10));
        assertTrue(stem(missile, 40) < 1 && stem(missile, 40) > 0.2, "40 s: " + stem(missile, 40));
        for (double t = 5; t < 60; t += 1) assertTrue(stem(missile, t + 1) <= stem(missile, t) * 1.05 && stem(missile, t + 1) > 0.5 * stem(missile, t),
                t + " s: thins smoothly, " + stem(missile, t) + " to " + stem(missile, t + 1));
        for (double t : new double[]{5, 20}) assertTrue(stem(bare, t) > stem(missile, t), t + " s: bare soil feeds the stem more");
    }

    /** Most optical depth across the stem through its axis (a Gaussian tube: K·λ/(√(2π)σ) at either end of a piece). */
    static double stem(CloudModel m, double t) {
        double most[] = new double[1];
        m.blobs(t, new CloudModel.Blobs() {
            public void blob(double bx, double by, double bz, double sh, double sv, double soot, double dust, double water, double k, double rise) {}
            public void ground(double bx, double by, double bz, double sh, double sv, double dust, double k) {}
            public void tube(double ax, double ay, double az, double sa, double ma, double bx, double by, double bz, double sb, double mb, double k, double rise) {
                if (sa > 0) most[0] = Math.max(most[0], DustModel.K_MIX * ma / (Math.sqrt(2 * Math.PI) * sa));
                if (sb > 0) most[0] = Math.max(most[0], DustModel.K_MIX * mb / (Math.sqrt(2 * Math.PI) * sb));
            }
        });
        return most[0];
    }

    static CloudModel meadow(WeaponType weapon) {
        var grass = new GroundDust.Ground(GroundDust.Ground.filled(0), GroundDust.Ground.filled(1), GroundDust.Ground.filled(0),
                GroundDust.Ground.filled(0), (a, b) -> 0);
        return new CloudModel(BlastSource.of(weapon, false), AIR, false, 0, grass);
    }

    /** Most optical depth of the wave-lifted ground layer along a crosswind line at eye height, over lines from the site downwind. */
    static double layer(CloudModel m, double t) {
        double most = 0;
        for (double x = -60; x <= 600; x += 5) {
            double line = x, sum[] = new double[1];
            m.blobs(t, new CloudModel.Blobs() {
                public void blob(double bx, double by, double bz, double sh, double sv, double soot, double dust, double water, double k, double rise) {}
                public void ground(double bx, double by, double bz, double sh, double sv, double dust, double k) {
                    if (sh > 0 && sv > 0) sum[0] += DustModel.K_MIX * dust / (2 * Math.PI * sh * sv)
                            * Math.exp(-0.5 * ((bx - line) * (bx - line) / (sh * sh) + (EYE - by) * (EYE - by) / (sv * sv)));
                }
                public void tube(double ax, double ay, double az, double sa, double ma, double bx, double by, double bz, double sb, double mb, double k, double rise) {}
            });
            most = Math.max(most, sum[0]);
        }
        return most;
    }
}
