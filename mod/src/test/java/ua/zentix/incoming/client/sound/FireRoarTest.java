package ua.zentix.incoming.client.sound;

import org.junit.jupiter.api.Test;
import ua.zentix.scene.sound.Loudness;
import ua.zentix.base.api.sound.Propagation;
import ua.zentix.incoming.sound.Spectra;
import ua.zentix.base.api.sound.Spectrum;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rumble of fires according to the source law ({@link FireRoar}): heat → sound power → path ISO 9613. */
class FireRoarTest {
    private static final Spectrum FIRE = Spectra.NUKE_FIRE;
    private static final Propagation.Weather NIGHT = Propagation.Weather.NIGHT;

    /** It burns twice as much - 3 dB louder (the powers of the fires add up). */
    @Test
    void doubleHeatThreeDecibels() {
        assertEquals(10 * Math.log10(2), one(200, 2e8) - one(200, 1e8), 1e-9);
    }

    /**
     * The level at the ear is the same as at one lesion along {@link Propagation} directly: a ring with one lesion is the lesion itself
     *  (cos² at the quarter axis - 1).
     */
    @Test
    void singleFireIsTheLaw() {
        double watts = 5e7, d = 300;
        double[] bands = new double[Propagation.BANDS];
        double want = Propagation.level(Sources.lw(Sources.FLAME_EFFICIENCY * watts), FIRE,
                Propagation.Path.over(d, Propagation.EAR, NIGHT), bands);
        // on the quarter axis 0 (east) - all the power is in it
        assertEquals(want, one(d, watts), 0.01);
    }

    /**
     * The rings don’t lie: a thousand foci from 20 m to 6 km around the ear - in quarters within 0,5 dB of the exact amount for each
     *  foci (each has its own path).
     */
    @Test
    void ringsMatchExactSum() {
        Random r = new Random(7);
        FireRoar roar = new FireRoar();
        double[][] exact = new double[FireRoar.QUADRANTS][Propagation.BANDS];
        double[] bands = new double[Propagation.BANDS];
        for (int i = 0; i < 1000; i++) {
            double d = 20 * Math.pow(300, r.nextDouble()), az = 2 * Math.PI * r.nextDouble(), w = 1e6 + 5e7 * r.nextDouble(), dy = 4 * r.nextDouble();
            double dx = d * Math.cos(az), dz = d * Math.sin(az);
            roar.add(dx, dy, dz, w);
            double d3 = Math.sqrt(d * d + dy * dy);
            Propagation.level(Sources.lw(Sources.FLAME_EFFICIENCY * w), FIRE, Propagation.Path.over(d3, dy + Propagation.EAR, NIGHT), bands);
            double u = (az / (Math.PI / 2)), frac = u - Math.floor(u);
            int q0 = (int) Math.floor(u) % 4, q1 = (q0 + 1) % 4;
            double c = Math.cos(frac * Math.PI / 2), s = Math.sin(frac * Math.PI / 2);
            for (int b = 0; b < bands.length; b++) {
                exact[q0][b] += c * c * Math.pow(10, bands[b] / 10);
                exact[q1][b] += s * s * Math.pow(10, bands[b] / 10);
            }
        }
        roar.finish(FIRE, NIGHT);
        for (int q = 0; q < FireRoar.QUADRANTS; q++) {
            double sum = 0;
            for (double e : exact[q]) sum += e;
            assertEquals(10 * Math.log10(sum), roar.level(q), 0.5, "quarter " + q);
        }
    }

    /** Further - quieter; fire from all sides - in every quarter; without fire there is silence. */
    @Test
    void distanceAndSides() {
        assertTrue(one(100, 1e8) - one(200, 1e8) > 6 - 0.2, "spread: −6 dB for doubling and air");
        FireRoar roar = new FireRoar();
        roar.finish(FIRE, NIGHT);
        for (int q = 0; q < FireRoar.QUADRANTS; q++) assertEquals(0, roar.volume(q, Spectra.NUKE_FIRE_LUFS, Loudness.Law.HALF));
        roar.clear();
        for (int q = 0; q < 4; q++) roar.add(500 * Math.cos(q * Math.PI / 2), 0, 500 * Math.sin(q * Math.PI / 2), 1e8);
        roar.finish(FIRE, NIGHT);
        for (int q = 0; q < FireRoar.QUADRANTS; q++) assertTrue(roar.volume(q, Spectra.NUKE_FIRE_LUFS, Loudness.Law.HALF) > 0, "quarter " + q);
    }

    /** A-level of one source {@code watts} in the east in {@code d} m. */
    private static double one(double d, double watts) {
        FireRoar roar = new FireRoar();
        roar.add(d, 0, 0, watts);
        roar.finish(FIRE, NIGHT);
        return roar.level(0);
    }

    /**
     * Quarter shares without trigonometry are cos² and sin² of the azimuth from the quarter's axis, as by
     * {@code Math.atan2}: every direction, the axes and a fire straight above the ear (a signed-zero dx with dz = 0 is a fire at the ear's own column, whose quarter either law picks arbitrarily).
     */
    @Test
    void quarterSharesAreTheAzimuthLaw() {
        Random r = new Random(11);
        double[][] at = new double[2000][];
        for (int i = 0; i < at.length; i++) {
            double az = 2 * Math.PI * r.nextDouble(), d = 5 + 3000 * r.nextDouble();
            at[i] = new double[]{d * Math.cos(az), d * Math.sin(az)};
        }
        double[][] axes = {{7, 0}, {0, 7}, {-7, 0}, {0, -7}, {-7, -0.0}, {0.0, -7}, {-0.0, 7}, {7, -0.0}, {0, 0}};
        for (double[][] set : new double[][][]{at, axes}) {
            for (double[] p : set) {
                FireRoar roar = new FireRoar();
                roar.add(p[0], 3, p[1], 1e7);
                double az = Math.atan2(p[1], p[0]), u = (az < 0 ? az + 2 * Math.PI : az) / (Math.PI / 2);
                int q0 = (int) Math.floor(u) % 4, q1 = (q0 + 1) % 4;
                double frac = u - Math.floor(u), c = Math.cos(frac * Math.PI / 2), s = Math.sin(frac * Math.PI / 2);
                double all = roar.power(0) + roar.power(1) + roar.power(2) + roar.power(3);
                double[] want = new double[4];
                want[q0] += c * c;
                want[q1] += s * s;
                for (int q = 0; q < 4; q++) assertEquals(want[q], roar.power(q) / all, 1e-9, "quarter " + q + " at " + p[0] + ", " + p[1]);
            }
        }
    }
}
