package ua.zentix.incoming.client.nuclear;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** How the wave's sounds move and swell at the listener ({@link WaveShape}) and several waves share the ceiling ({@link WaveCrowd}). */
class WaveShapeTest {
    @AfterEach
    void calm() {
        WaveCrowd.reset();
    }

    /** From the burst's side over the head and away behind, without a jump, whatever the burst's height. */
    @Test
    void theRushGoesOverTheHeadAndAway() {
        for (Vec3 from : new Vec3[]{new Vec3(1, 0, 0), new Vec3(0.6, 0.8, 0), new Vec3(0, 1, 0), new Vec3(0, -0.2, 0.98)}) {
            Vec3 flat = WaveShape.beside(from, 0);
            for (int side = -1; side <= 1; side += 2) {
                assertTrue(WaveShape.pass(from, side, 0).dot(flat) > 0.9);
                assertTrue(WaveShape.pass(from, side, WaveShape.PASS_S / 2).y > 0.5);
                assertTrue(WaveShape.pass(from, side, WaveShape.PASS_S).dot(flat) < -0.9);
                Vec3 last = WaveShape.pass(from, side, 0);
                for (int i = 1; i < 80; i++) {
                    Vec3 now = WaveShape.pass(from, side, i / 20.0);
                    assertEquals(1, now.length(), 1e-6);
                    assertTrue(now.distanceTo(last) < 0.25, "a step of " + now.distanceTo(last));
                    last = now;
                }
            }
        }
        // the two halves stand apart overhead
        double apart = WaveShape.pass(new Vec3(1, 0, 0), 1, WaveShape.PASS_S / 2).distanceTo(WaveShape.pass(new Vec3(1, 0, 0), -1, WaveShape.PASS_S / 2));
        assertTrue(apart > 1.4);
    }

    /** Near a crack, far one dull blow; the push of a greater burst is longer. */
    @Test
    void sizeIsHeardByDistance() {
        assertEquals(0, WaveShape.crack(0.5), 0);
        assertEquals(1, WaveShape.crack(5), 0);
        assertTrue(WaveShape.crack(1.5) > 0.2 && WaveShape.crack(1.5) < 0.8);
        assertEquals(1, WaveShape.push(0, 1), 0);
        assertTrue(WaveShape.push(8, 1.6) > 2 * WaveShape.push(8, 0.87));
        // the far recording's thunder does not swell over its blow
        assertEquals(1, WaveShape.roll(0, 0), 0);
        assertTrue(WaveShape.roll(1.5, 0) <= 0.46 && WaveShape.roll(6, 1) <= 0.46);
    }

    /** Near by nothing comes back; from far off a bang, a gap of some three seconds, then the thunder, later and longer the farther. */
    @Test
    void theThunderComesBackFromFarOff() {
        assertEquals(0, WaveShape.back(1, 1), 0);
        assertTrue(WaveShape.back(3, 0.7) < 0.2, "weak while the wind rules");
        assertEquals(1, WaveShape.back(11, 0), 0);
        double back = 0, peak = 0;
        for (double km = 1; km < 20; km += 0.5) {
            double height = WaveShape.returns(km) + WaveShape.SWELL_S;
            assertTrue(WaveShape.back(km, 0) >= back && height >= peak);
            back = WaveShape.back(km, 0);
            peak = height;
        }
        assertEquals(8.5, WaveShape.returns(11) + WaveShape.SWELL_S, 0.5);
        assertTrue(WaveShape.thunder(15, 11) > 2 * WaveShape.thunder(15, 3));
        assertEquals(1, WaveShape.gap(1, 1), 0);
        assertTrue(WaveShape.gap(2.5, 1) < 0.2);
        assertEquals(1, WaveShape.gap(10, 0), 0);
    }

    /** However many weak far waves: few thunders come back, and each wave brings fewer voices. */
    @Test
    void aSalvoRollsBackAsOneSky() {
        int rolls = 0;
        for (int i = 0; i < 12; i++) {
            WaveCrowd.add(0.3);
            if (WaveCrowd.roll()) rolls++;
        }
        assertEquals(3, rolls);
        assertTrue(WaveCrowd.dense());
        for (int i = 0; i < 400; i++) WaveCrowd.tick();
        assertTrue(WaveCrowd.roll());
        assertFalse(WaveCrowd.dense());
    }

    /** Any number of waves at once is as loud as one; when they have passed the volume comes back without a jump. */
    @Test
    void manyWavesShareTheCeiling() {
        WaveCrowd.add(1);
        assertEquals(1, WaveCrowd.factor(), 0);
        for (int i = 1; i < 12; i++) WaveCrowd.add(1);
        assertEquals(1 / Math.sqrt(12), WaveCrowd.factor(), 1e-9);
        assertTrue(WaveCrowd.dense());
        double last = WaveCrowd.factor();
        for (int i = 0; i < 400; i++) {
            WaveCrowd.tick();
            double now = WaveCrowd.factor();
            assertTrue(now >= last && now <= last * 1.021);
            last = now;
        }
        assertEquals(1, last, 0);
        assertFalse(WaveCrowd.dense());
    }
}
