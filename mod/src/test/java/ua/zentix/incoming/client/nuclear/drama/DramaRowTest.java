package ua.zentix.incoming.client.nuclear.drama;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The ears of the dramatic mode: continuous, bounded, and exactly themselves again at the end. */
class DramaRowTest {
    private static void run(DramaRow r, double seconds) {
        for (int i = 0; i < Math.round(seconds * 20); i++) r.tick();
    }

    @Test
    void untouchedEarsHearTheWorldAsItIs() {
        DramaRow r = new DramaRow();
        run(r, 1);
        assertEquals(1f, r.gain());
        assertEquals(1f, r.highs());
        assertEquals(0f, r.hum() + r.ring());
        assertEquals(1.0, r.open(true));
    }

    @Test
    void continuousBoundedAndBackToExactlyOne() {
        for (double wave : new double[]{Double.NaN, 1, 4, 6.9, 7.1, 12, 30, 200}) {
            for (double v : new double[]{0.1, 0.5, 1}) {
                DramaRow r = new DramaRow();
                r.flash(v, wave);
                double g = 1, h = 1, ring = 0, hum = 0, pitch = r.ringPitch();
                for (int i = 1; i <= 45 * 20; i++) {
                    if (wave > 0 && i == Math.round(wave * 20)) r.cover(1);
                    r.tick();
                    double ng = 20 * Math.log10(r.gain()), nh = 20 * Math.log10(r.highs());
                    if (i > 1) {
                        assertTrue(Math.abs(ng - g) < 12, "gain jumps " + (ng - g) + " dB at " + i / 20.0);
                        assertTrue(Math.abs(nh - h) < 17, "highs jump " + (nh - h) + " dB at " + i / 20.0);
                        assertTrue(Math.abs(r.ring() - ring) < 0.12 && Math.abs(r.hum() - hum) < 0.2, "ring or hum jumps at " + i / 20.0);
                        if (ring > 0 && r.ring() > 0) assertTrue(Math.abs(r.ringPitch() - pitch) < 0.01, "tone jumps");
                    }
                    assertTrue(r.gain() > 0.05 && r.gain() <= 1 && r.highs() > 0.004 && r.highs() <= 1);
                    assertTrue(r.ring() <= 1 && r.hum() <= 1 && r.open(true) >= 0 && r.open(true) <= 1);
                    g = ng;
                    h = nh;
                    ring = r.ring();
                    hum = r.hum();
                    pitch = r.ringPitch();
                }
                assertFalse(r.any());
                assertEquals(1f, r.gain(), "wave " + wave);
                assertEquals(1f, r.highs());
                assertEquals(0f, r.ring());
                assertEquals(0f, r.hum());
            }
        }
    }

    /** A wave some time off finds clear ears and the roar already heard; one that comes at once strikes into the dullness. */
    @Test
    void theEarsAreClearBeforeADistantWave() {
        for (double wave = DramaRow.SOON + 0.1; wave < 90; wave += 1.3) {
            DramaRow r = new DramaRow();
            r.flash(1, wave);
            run(r, wave - 1);
            assertEquals(1f, r.gain(), "wave " + wave);
            assertEquals(1.0, r.open(true), "wave " + wave);
        }
        DramaRow near = new DramaRow();
        near.flash(1, 3);
        run(near, 3);
        assertTrue(near.gain() < 0.1);
    }

    @Test
    void theRowInItsOrder() {
        DramaRow r = new DramaRow();
        r.flash(1, Double.NaN);
        run(r, 3);
        assertTrue(r.gain() < 0.1 && r.highs() < 0.03 && r.open(true) == 0);
        run(r, 5);
        assertTrue(r.ring() > 0.95, "highest at 5-13 s");
        assertTrue(r.ringPitch() * DramaRow.RECORDED > 4660 && r.ringPitch() * DramaRow.RECORDED < 4820);
        run(r, 16);
        assertTrue(r.ring() < 0.05 && r.gain() > 0.2, "the ring is gone as the world returns");
        assertTrue(r.gain() / 1 > r.highs(), "mids before highs");
        run(r, 3.05);
        assertEquals(1.0, r.open(true));
    }

    /** With the stopped ears switched off the cloud waits only for the end of the strike. */
    @Test
    void withoutStoppedEarsTheRoarComesSoon() {
        DramaRow r = new DramaRow();
        r.flash(1, Double.NaN);
        run(r, 2);
        assertEquals(0.0, r.open(false));
        run(r, 3.1);
        assertEquals(1.0, r.open(false));
        assertEquals(0.0, r.open(true));
    }

    /** A second flash prolongs the one dullness and lifts nothing before its time; ten make no more than one. */
    @Test
    void manyFlashesAreOneDullness() {
        DramaRow r = new DramaRow();
        double least = 1, most = 0;
        for (int i = 0; i < 10; i++) {
            r.flash(1, Double.NaN);
            run(r, 3);
            least = Math.min(least, r.gain());
            most = Math.max(most, r.ring());
        }
        assertTrue(least >= Math.pow(10, -DramaRow.DEEP / 20) - 1e-6 && most <= 1);
        assertTrue(r.gain() < 0.1, "still dull 3 s after the last");
        run(r, 25);
        assertEquals(1f, r.gain());
        r.flash(1, Double.NaN);
        run(r, 5);
        r.clear();
        assertEquals(1f, r.gain());
        assertFalse(r.any());
    }

    @Test
    void aGlowDoesNothing() {
        DramaRow r = new DramaRow();
        r.flash(0, 5);
        assertFalse(r.any());
    }
}
