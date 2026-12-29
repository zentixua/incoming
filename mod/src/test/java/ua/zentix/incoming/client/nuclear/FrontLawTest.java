package ua.zentix.incoming.client.nuclear;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.nuclear.model.BlastModel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** One wave, one law: over any distance and yield it changes without a step, and only grows weaker, duller and later. */
class FrontLawTest {
    private static double volume(double psi) {
        FrontLaw.Parts p = FrontLaw.parts(psi);
        return (p.near() + p.far() + p.dull()) * FrontLaw.loud(psi) * Math.min(1, Math.sqrt(psi));
    }

    @Test
    void theTwoTakesAreThemselves() {
        assertEquals(1, FrontLaw.parts(FrontLaw.NEAR_PSI).near(), 1e-9);
        assertEquals(1, FrontLaw.parts(200).near(), 1e-9);
        FrontLaw.Parts far = FrontLaw.parts(FrontLaw.FAR_PSI);
        assertEquals(0, far.near() + far.dull(), 1e-9);
        assertEquals(FrontLaw.FAR, far.far(), 1e-9);
        assertEquals(0, FrontLaw.parts(.2).far(), 1e-9);
    }

    @Test
    void weakensEvenlyWithDistance() {
        for (double kt : new double[]{1, 15, 100, 1000}) {
            double last = Double.NaN;
            FrontLaw.Parts was = null;
            for (double m = 300; m < 60_000; m *= 1.02) {
                double psi = BlastModel.psi(BlastModel.overpressureKpa(m, kt * 1e6, true)), v = volume(psi);
                FrontLaw.Parts p = FrontLaw.parts(psi);
                assertTrue(p.near() + p.far() + p.dull() <= 1 + 1e-9 && v > 0);
                if (was != null) {
                    assertTrue(v <= last * 1.0001 && v > last * .93, kt + " kt, " + m + " m: " + last + " to " + v);
                    assertTrue(Math.abs(p.near() - was.near()) < .1 && Math.abs(p.dull() - was.dull()) < .1);
                }
                last = v;
                was = p;
            }
        }
    }

    /** At 12 km from 15 kt it is an event still. */
    @Test
    void aFarWaveIsStillHeard() {
        double psi = BlastModel.psi(BlastModel.overpressureKpa(12_000, 15e6, true));
        assertTrue(volume(psi) > .3 && FrontLaw.parts(psi).dull() > .8);
    }

    @Test
    void aGreaterBurstPushesLonger() {
        for (double near : new double[]{0, .5, 1}) {
            assertEquals(1, FrontLaw.hold(.3, 1, near), 1e-9);
            double last = 0;
            for (double phase = .3; phase < 8; phase += .1) {
                double v = FrontLaw.hold(4, phase, near);
                assertTrue(v >= last);
                last = v;
            }
            assertEquals(1, last, 1e-9);
        }
        // at the phases the recordings stand for the lift is taken off whole
        assertEquals(-FrontLaw.LIFT_DB, 20 * Math.log10(FrontLaw.hold(5, FrontLaw.NEAR_PHASE, 1)), 1e-9);
        assertEquals(-FrontLaw.LIFT_DB, 20 * Math.log10(FrontLaw.hold(5, FrontLaw.FAR_PHASE, 0)), 1e-9);
    }

    @Test
    void groundAndThunder() {
        assertEquals(1, FrontLaw.shudder(1.5));
        assertEquals(0, FrontLaw.shudder(.3), 1e-9);
        assertEquals(0, FrontLaw.back(1));
        assertEquals(1, FrontLaw.back(.3), 1e-9);
    }
}
