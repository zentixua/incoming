package ua.zentix.blast.client;

import ua.zentix.base.api.Shock;
import ua.zentix.base.api.sound.Outdoor;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The sound of an ordinary explosion by charge and pressure at the ear: volume increases with charge, tone and length - according to ∛W (Sax), angles -
 *  as one recording without steps, junction with the distant model on 640 blocks, impact at the ear from the model - where the near angle leaves.
 */
class BlastMixTest {
    private static final double[] SURFACE = {3, 6.4, 50, 450};

    /** On the ground. */
    private static BlastMix.Charge of(double kg) {
        return new BlastMix.Charge(kg, Shock.GROUND * kg, 1);
    }

    /** Direct sound volume, LUFS: angles of one recording (one option) are added by amplitude. */
    private static double direct(BlastMix.Layers l) {
        return 20 * Math.log10(l.near() * Math.pow(10, BlastMix.NEAR_LUFS / 20) + l.mid() * Math.pow(10, BlastMix.MID_LUFS / 20)
                + l.far() * Math.pow(10, BlastMix.FAR_LUFS / 20));
    }

    @Test
    void louderWithChargeAtEveryDistance() {
        for (double d = 5; d <= Outdoor.NEAR; d *= 1.3) {
            double prev = Double.NEGATIVE_INFINITY;
            for (double kg : new double[]{1, 3, 6.4, 20, 50, 150, 450, 2000}) {
                double l = BlastMix.loudness(BlastMix.pressure(of(kg), d));
                assertTrue(l >= prev, kg + " kg per " + d + " bl: " + l + " < " + prev);
                prev = l;
            }
        }
    }

    /** Recording time - × ∛(W/W₀): tone ∛(W₀/W) (Minecraft compresses and stretches the recording with tone), within the engine. */
    @Test
    void durationScalesWithCubeRootOfCharge() {
        assertEquals(1, BlastMix.pitch(BlastMix.REFERENCE_KG), 1e-6);
        for (double kg : new double[]{6.25, 10, 50, 150, 400}) {
            assertEquals(Math.cbrt(kg / BlastMix.REFERENCE_KG), 1 / BlastMix.pitch(kg), 1e-5, kg + " kg");
        }
        // the more, the lower and longer; 3 kg and 2400 kg are at the engine's limits
        assertTrue(BlastMix.pitch(150) < BlastMix.pitch(50) && BlastMix.pitch(6.4) > BlastMix.pitch(50));
        assertEquals(2, BlastMix.pitch(3), 1e-6);
        assertEquals(0.5, BlastMix.pitch(2400), 1e-6);
    }

    @Test
    void perspectivesAreOneRecordingAndQuietDownSmoothly() {
        for (double w : SURFACE) {
            BlastMix.Charge s = of(w);
            double prev = Double.POSITIVE_INFINITY;
            for (double d = 2; d <= Outdoor.NEAR; d += 0.5) {
                BlastMix.Layers l = BlastMix.at(s, d);
                double near = BlastMix.far(d), crack = BlastMix.crack(BlastMix.pressure(s, d));
                // shares of angles in the sum 1
                assertEquals(1, (1 - near) * crack + (1 - near) * (1 - crack) + near, 1e-9);
                double v = direct(l);
                assertTrue(v <= prev + 0.05, w + ": louder on " + d + " bl");
                // volume - by pressure: the angles together give it (the near and middle are equal, the far is quieter)
                assertEquals(BlastMix.loudness(BlastMix.pressure(s, d)), v, 1.6, w + " on " + d);
                // up to 1 psi a layer is at most its file; above it grows by the same law and the mix brings it to the ceiling
                double top = Math.max(1, Math.sqrt(BlastMix.pressure(s, d) / BlastMix.FULL_PA)) + 1e-6;
                assertTrue(l.near() <= top && l.mid() <= top && l.far() <= top && l.sub() <= top && l.pulse() <= top, w + " on " + d + ": " + l);
                prev = v;
            }
        }
    }

    @Test
    void edgeOfTheNearModelIsTheFarModel() {
        for (double w : SURFACE) {
            BlastMix.Layers l = BlastMix.at(of(w), Outdoor.NEAR);
            assertEquals(0, l.near(), 1e-6);
            assertEquals(0, l.mid(), 1e-6);
            assertEquals(BlastMix.v640(of(w)), l.far(), 1e-6, w + " kg: far angle on the edge - volume of the far model");
        }
    }

    /** Up close - close-up view with a jump; where the jump grows slowly (weaker ~1 kPa), it is played by the model. */
    @Test
    void crackIsTheNearPerspectiveUpCloseAndTheModelFurther() {
        BlastMix.Charge some = of(50);
        BlastMix.Layers close = BlastMix.at(some, 10);
        assertTrue(close.near() > 0.95 && close.mid() < 0.05 * close.near() && close.pulse() < 0.05 * close.near(), "in 10 m: " + close);
        assertEquals(0, close.sub(), 1e-6, "the blow to the chest is in the close-up");
        assertTrue(BlastMix.crack(10_000) > 0.99 && BlastMix.crack(300) < 0.1);
        BlastMix.Layers mid = BlastMix.at(some, 400);
        assertTrue(mid.pulse() > 0.1 && mid.far() > mid.near() + mid.mid(), "in 400 m: " + mid);
        // less charge - the jump is weaker at the same distance: the closest one leaves earlier
        assertTrue(BlastMix.at(of(3), 150).near() < BlastMix.at(of(450), 150).near());
    }

    /** Water breaks the first jump into a roll: no crack and no blow, the low end stays. */
    @Test
    void underWaterItIsADullBlow() {
        BlastMix.Layers open = BlastMix.at(new BlastMix.Charge(50, 90, 1), 30), wet = BlastMix.at(new BlastMix.Charge(50, 90, .15), 30);
        assertTrue(wet.near() < .2 * open.near() && wet.mid() > 5 * open.mid(), open + " " + wet);
        assertEquals(open.near(), wet.near() + wet.sub(), 1e-6, "the blow is all there, in the close-up or alone");
    }

    /** The wave comes as the law of its pressure says, whatever the charge: before sound does, and by less the farther. */
    @Tag("manual")
    @Test
    void arrivalScalesFromOneKilogram() {
        for (double kg : new double[]{1, 11.5, 90, 4000}) {
            float[] at = Shock.arrival(700, kg);
            for (int d : new int[]{5, 20, 100, 640}) assertEquals(at[d], BlastSound.arrival(kg, d), .0015 * Math.cbrt(kg), kg + " kg, " + d + " m");
            assertTrue(BlastSound.arrival(kg, 100) < 100 / Shock.SOUND);
        }
        assertEquals(1, BlastSound.arrival(0, Shock.SOUND), 1e-9);
        assertEquals(10_000 / Shock.SOUND, BlastSound.arrival(1, 10_000), .05);
    }

    /** Who comes to a place after the wave has passed it does not hear it; who stood there does, however late his client was. */
    @Test
    void whoComesLaterMissesTheWave() {
        assertTrue(BlastMix.missed(160, 5000) && BlastMix.missed(100, Double.POSITIVE_INFINITY));
        assertTrue(!BlastMix.missed(60, 3) && !BlastMix.missed(4, 5000) && !BlastMix.missed(-100, 5000));
    }
}
