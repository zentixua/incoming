package ua.zentix.incoming.client.nuclear;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Where the wave's sounds stand round the listener ({@link WaveShape}) and several waves share the ceiling ({@link WaveCrowd}). */
class WaveShapeTest {
    @AfterEach
    void calm() {
        WaveCrowd.reset();
    }

    @Test
    void theSidesStandLevelRoundTheHead() {
        for (Vec3 from : new Vec3[]{new Vec3(1, 0, 0), new Vec3(0.6, 0.8, 0), new Vec3(0, 1, 0), new Vec3(0, -0.2, 0.98)}) {
            Vec3 left = WaveShape.beside(from, -Math.toRadians(70)), right = WaveShape.beside(from, Math.toRadians(70));
            assertEquals(1, left.length(), 1e-6);
            assertEquals(0, left.y, 0);
            assertTrue(left.distanceTo(right) > 1.8);
        }
    }

    /** The thunder comes later and rolls longer the farther the burst. */
    @Test
    void theThunderComesBackFromFarOff() {
        double peak = 0;
        for (double km = 1; km < 20; km += 0.5) {
            double height = WaveShape.returns(km) + WaveShape.SWELL_S;
            assertTrue(height >= peak);
            peak = height;
        }
        assertEquals(8.5, WaveShape.returns(11) + WaveShape.SWELL_S, 0.5);
        assertTrue(WaveShape.thunder(15, 11) > 2 * WaveShape.thunder(15, 3));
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
