package ua.zentix.incoming.nuclear.model;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FalloutModelTest {
    /** 15 kt ground, wind 24 km/h east (+x). */
    private static final FalloutModel GROUND = new FalloutModel(15, 0, 0, FalloutModel.REFERENCE_WIND);

    /** Axial contours H+1 against reference NUKEMAP, tolerance 25%. */
    @ParameterizedTest
    @CsvSource({"1000, 4000", "100, 13000", "10, 40000"})
    void contoursDownwind(double rate, double rangeM) {
        assertEquals(rangeM, contour(GROUND, rate, 0), rangeM * 0.25);
    }

    @Test
    void upwindShorterThanDownwind() {
        for (double rate : new double[]{1000, 100, 10}) {
            assertTrue(contour(GROUND, rate, Math.PI) < contour(GROUND, rate, 0) / 3, "outline " + rate);
        }
        // across the trail is also narrower than along
        assertTrue(contour(GROUND, 100, Math.PI / 2) < contour(GROUND, 100, 0) / 3);
    }

    @Test
    void windDirectionRotatesTrail() {
        FalloutModel north = new FalloutModel(15, 0, Math.PI / 2, FalloutModel.REFERENCE_WIND);
        assertEquals(GROUND.doseRateAtH1(8000, 300), north.doseRateAtH1(-300, 8000), 1e-6);
    }

    @Test
    void decaySevenTen() {
        double h1 = GROUND.doseRate(5000, 0, 1);
        assertEquals(GROUND.doseRateAtH1(5000, 0), h1, 1e-9);
        assertEquals(0.1, GROUND.doseRate(5000, 0, 7) / h1, 0.01);
        assertEquals(0.01, GROUND.doseRate(5000, 0, 49) / h1, 0.001);
    }

    @Test
    void zeroBeforeArrival() {
        double arrival = GROUND.arrivalHours(10000, 0);
        assertEquals(10000 / FalloutModel.REFERENCE_WIND / 3600, arrival, 1e-9);
        assertEquals(0, GROUND.doseRate(10000, 0, arrival - 1e-3), 0);
        assertTrue(GROUND.doseRate(10000, 0, arrival + 1e-3) > 0);
    }

    /**
     * Under the cloud, against the wind and from the side, precipitation is not before large particles reach: 4·Y^0.2 min (Miller model),
     * 1 Mt - 16 min, as in “Attack Environment Manual" (1973).
     */
    @Test
    void nothingFallsBeforeLargestParticles() {
        assertEquals(6.9 / 60, GROUND.firstArrivalHours(), 0.1 / 60);
        assertEquals(16.0 / 60, new FalloutModel(1000, 0, 0, FalloutModel.REFERENCE_WIND).firstArrivalHours(), 0.2 / 60);
        double first = GROUND.firstArrivalHours();
        for (double[] p : new double[][]{{0, 0}, {-1000, 0}, {0, 1000}, {500, 0}}) {
            assertEquals(first, GROUND.arrivalHours(p[0], p[1]), 1e-9);
            assertEquals(0, GROUND.doseRate(p[0], p[1], first - 1e-3), 0);
            assertTrue(GROUND.doseRate(p[0], p[1], first + 1e-3) > 0);
        }
    }

    @Test
    void airBurstHasNoFallout() {
        FalloutModel air = new FalloutModel(15, Yield.optimalBurstHeight(15), 0, FalloutModel.REFERENCE_WIND);
        assertEquals(0, air.surfaceFraction(), 0);
        assertEquals(0, air.doseRateAtH1(2000, 0), 0);
        assertEquals(1, GROUND.surfaceFraction(), 0);
        double low = new FalloutModel(15, 100, 0, FalloutModel.REFERENCE_WIND).surfaceFraction();
        assertTrue(low > 0 && low < 1);
    }

    /**
     * Change 8 of time.md §9 by the review probe's numbers ({@code r2_p4.py} §2): a 15 kt surface burst in the reference wind
     * peaks at 1.5·10⁵ R/h at H+1 at ground zero; its trace still lands above the floor 270 km downwind, 11.24 h after the burst
     * (the probe's 1 % search steps read 271 km, 11.3 h);
     * ground zero falls below the floor after 9.55·10⁵ world hours, 109 world years (1.5 real years on a vanilla day).
     */
    @Test
    void falloutFollowsItsLawToTheFloor() {
        assertEquals(1.5e5, GROUND.peakH1(), 1);
        double last = GROUND.lastLandingHours();
        assertEquals(11.24, last, 0.01);
        assertEquals(270, last * 3600 * FalloutModel.REFERENCE_WIND / 1000, 0.5);
        // the landing dose rate there is the floor
        double x = last * 3600 * FalloutModel.REFERENCE_WIND;
        assertEquals(FalloutModel.FLOOR, FalloutModel.groundRate(GROUND.doseRateAtH1(x, 0), last), FalloutModel.FLOOR * 1e-6);
        double end = Math.pow(GROUND.peakH1() / FalloutModel.FLOOR, 1 / FalloutModel.DECAY_EXP);
        assertEquals(9.55e5, end, 0.01e5);
        assertEquals(109, end / 8760, 1);
        assertEquals(1.5, end * 50 / (365 * 86400), 0.05, "real years on a vanilla day");
        // a weaker wind lands longer and nearer; an air burst has nothing to land
        assertTrue(new FalloutModel(15, 0, 0, 2).lastLandingHours() > last);
        assertEquals(0, new FalloutModel(15, Yield.optimalBurstHeight(15), 0, FalloutModel.REFERENCE_WIND).lastLandingHours(), 0);
    }

    /**
     * The reach bound ({@link FalloutModel#boundH1}, {@link FalloutModel#reachMetres}) never misses fallout: every point at
     * least r from ground zero is at most the bound, for several yields, winds and directions; and after one world year the
     * reach above the floor holds the axis' 5.5 km (probe §2).
     */
    @Tag("manual")
    @Test
    void theReachBoundsTheField() {
        java.util.Random rnd = new java.util.Random(7);
        for (FalloutModel m : new FalloutModel[]{GROUND, new FalloutModel(1000, 0, 1, 2), new FalloutModel(0.1, 5, 4, 15),
                new FalloutModel(15, 0, -2, 0.1), new FalloutModel(15, 0, 0, FalloutModel.REFERENCE_WIND, bent(15, 0, 1.7), 5),
                new FalloutModel(1000, 0, 1, 15, bent(1000, 1, -1.7), 6), new FalloutModel(1, 0, 3, 5, bent(1, 3, 0.8), 7)}) {
            for (int i = 0; i < 20_000; i++) {
                double r = Math.exp(rnd.nextDouble() * Math.log(2e6)), a = rnd.nextDouble() * 2 * Math.PI;
                double x = r * Math.cos(a), z = r * Math.sin(a);
                assertTrue(m.doseRateAtH1(x, z) <= m.boundH1(r) * (1 + 1e-9), m + " at " + x + ", " + z);
                assertTrue(m.doseRateAtH1(x, z) <= m.peakH1() * (1 + 1e-9), m + " above its peak at " + x + ", " + z);
            }
            for (int i = 1; i < 2000; i++) assertTrue(m.boundH1(i * 100) <= m.boundH1((i - 1) * 100), "bound grows at " + i * 100);
        }
        double year = 8760, reach = GROUND.reachMetres(year, FalloutModel.FLOOR);
        assertTrue(reach >= 5500 && reach < 15_000, "reach after a year " + reach);
        assertTrue(GROUND.reachMetres(10, FalloutModel.FLOOR * 1e-3) > GROUND.reachMetres(year, FalloutModel.FLOOR * 1e-3));
        assertEquals(0, GROUND.reachMetres(1e6, FalloutModel.FLOOR), 0, "past the floor: nowhere");
        // the cost bound of an old field: beyond this a player or mob costs one distance check (GroundFallout.NEGLIGIBLE)
        assertEquals(344, GROUND.reachMetres(7 * 24, FalloutModel.FLOOR / 10) / 1000, 5, "km after a world week");
        assertEquals(36, GROUND.reachMetres(year, FalloutModel.FLOOR / 10) / 1000, 1, "km after a world year");
    }

    /**
     * A real trace is the even one bent and in patches: over many bursts the axis reads the even law on average, half of them
     * put each contour within 25 % of the reference, and single ones differ by times; the amount of fallout stays (a ring's
     * mean over directions). One burst's ring differs from the law by 0.38, so the means take thousands of bursts.
     */
    @Tag("manual")
    @Test
    void patchesKeepTheLawOnAverage() {
        double[] rates = {1000, 100, 10}, km = {4, 13, 40};
        int bursts = 5000, contours = 300;
        double[][] far = new double[3][contours];
        double axis = 0, square = 0, ring = 0, even = 0;
        int n = 0;
        for (int k = 0; k < bursts; k++) {
            FalloutModel m = uneven(k);
            for (double r = 2000; r < 60_000; r *= 1.13) {
                double[] p = m.axis(r);
                double f = m.doseRateAtH1(p[0], p[1]) / GROUND.doseRateAtH1(r, 0);
                axis += f;
                square += f * f;
                n++;
            }
            if (k < contours) for (int i = 0; i < 3; i++) for (double r = 500; r < 200_000; r *= 1.01) {
                double[] p = m.axis(r);
                if (m.doseRateAtH1(p[0], p[1]) >= rates[i]) far[i][k] = r / 1000;
            }
            for (double at = -0.6; at < 0.6; at += 0.02) {
                double a = at + m.bend(13_000);
                ring += m.doseRateAtH1(13_000 * Math.cos(a), 13_000 * Math.sin(a));
                even += GROUND.doseRateAtH1(13_000 * Math.cos(at), 13_000 * Math.sin(at));
            }
        }
        assertEquals(1, axis / n, 0.03, "mean on the axis");
        double spread = Math.sqrt(square / n - Math.pow(axis / n, 2));
        assertTrue(spread > 0.4 && spread < 1, "patches differ from the law by " + spread);
        assertEquals(1, ring / even, 0.03, "fallout at 13 km");
        for (int i = 0; i < 3; i++) {
            java.util.Arrays.sort(far[i]);
            assertEquals(km[i], far[i][contours / 2], km[i] * 0.25, "middle contour " + rates[i]);
        }
    }

    /**
     * The trace leaves along the wind at the burst and bends toward the wind aloft, by half of its turn at most (a grain
     * falls through all of it); it lands along its axis at the wind's pace. A straight wind leaves it straight.
     */
    @Test
    void theTraceGoesWhereTheWindCarriesIt() {
        FalloutModel m = new FalloutModel(15, 0, 0, FalloutModel.REFERENCE_WIND, bent(15, 0, Math.toRadians(80)), FalloutModel.EVEN);
        assertTrue(Math.toDegrees(m.bend(500)) < 3, "at once by " + Math.toDegrees(m.bend(500)));
        double far = Math.toDegrees(m.bend(300_000));
        assertTrue(far > 35 && far <= 40, "far away by " + far);
        double[] p = m.axis(20_000);
        assertEquals(20_000, Math.hypot(p[0], p[1]), 1e-6);
        assertEquals(GROUND.doseRateAtH1(20_000, 0), m.doseRateAtH1(p[0], p[1]), 1e-6);
        assertEquals(GROUND.arrivalHours(20_000, 0), m.arrivalHours(p[0], p[1]), 1e-9);
        assertTrue(m.doseRateAtH1(20_000, 0) < m.doseRateAtH1(p[0], p[1]) / 10, "nothing left on the straight line");
        // a wind that swerves behind a place turns the trace there, not before it; one that turns back does not break it
        var swerve = FalloutModel.Path.of(15, 0, 7, (x, z, h) -> x < 10_000 ? 0 : 0.5);
        assertEquals(0, swerve.angle(9_000), 1e-6);
        assertTrue(swerve.angle(30_000) > 0.2 && swerve.angle(30_000) < 0.5, "after the swerve " + swerve.angle(30_000));
        var back = FalloutModel.Path.of(15, 0, 7, (x, z, h) -> x < 10_000 ? 0 : Math.PI);
        assertEquals(0, back.angle(500_000), 1e-6);
    }

    /** The path in a wind that turns evenly with height by {@code turn} up to the cloud's top. */
    private static FalloutModel.Path bent(double kt, double dir, double turn) {
        return FalloutModel.Path.of(kt, dir, FalloutModel.REFERENCE_WIND, (x, z, h) -> dir + turn * h / CloudModel.stabilizedTop(kt));
    }

    /** History waits for the last landing: nowhere does fallout above the floor land later. */
    @Tag("manual")
    @Test
    void nothingLandsAfterTheLastLanding() {
        for (int k = 0; k < 20; k++) {
            FalloutModel m = uneven(k);
            double last = m.lastLandingHours();
            for (double r = 100_000; r < 600_000; r += 2000) for (double off = -0.2; off <= 0.2; off += 0.02) {
                double a = m.windDirRad() + m.bend(r) + off, x = r * Math.cos(a), z = r * Math.sin(a), at = m.arrivalHours(x, z);
                assertTrue(at <= last || FalloutModel.groundRate(m.doseRateAtH1(x, z), at) < FalloutModel.FLOOR, m + " lands at " + r / 1000 + " km");
            }
        }
    }

    /** The patches belong to the place and the wind: a near miss keeps them, another place or day draws others. */
    @Test
    void patchesBelongToPlaceAndWind() {
        assertEquals(FalloutModel.patchesAt(100, 100, 3), FalloutModel.patchesAt(110, 90, 3));
        assertTrue(FalloutModel.patchesAt(100, 100, 3) != FalloutModel.patchesAt(1100, 100, 3));
        assertTrue(FalloutModel.patchesAt(100, 100, 3) != FalloutModel.patchesAt(100, 100, 4));
    }

    private static FalloutModel uneven(int k) {
        return new FalloutModel(15, 0, 0, FalloutModel.REFERENCE_WIND, bent(15, 0, Math.toRadians(-100 + 200 * (k % 300) / 300.0)), FalloutModel.patchesAt(k * 1000, 0, k));
    }

    /** The distance from the epicenter is in the direction of angle, where the power at H+1 drops to rate. */
    private static double contour(FalloutModel m, double rate, double angle) {
        double c = Math.cos(angle), s = Math.sin(angle);
        return Solve.decreasingRoot(r -> m.doseRateAtH1(r * c, r * s), rate, 1, 1e6);
    }
}
