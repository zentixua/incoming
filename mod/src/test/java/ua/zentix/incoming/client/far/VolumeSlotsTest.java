package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Volume slot overflow: with more blast clouds than {@link FarBlasts#VOL_MAX} slots (300 at once), exactly the largest on screen
 * hold a slot whatever order they come in; the rest stay matter rows of their clumps (their emission is not held back).
 */
class VolumeSlotsTest {
    @Test
    void largestCloudsHoldTheSlots() {
        int clouds = 300, max = FarBlasts.VOL_MAX;
        Random random = new Random(7);
        for (int round = 0; round < 20; round++) {
            double[] p = new double[clouds];
            for (int i = 0; i < clouds; i++) p[i] = random.nextDouble() * (round % 2 == 0 ? 1 : 1e-3) + (i % 7 == 0 ? 10 : 0);
            double[] score = new double[max];
            int n = 0;
            for (double v : p) {
                int at = FarBlasts.slotFor(score, n, max, v);
                if (at < 0) continue;
                if (at == n) n++;
                score[at] = v;
            }
            assertEquals(max, n, "every slot used");
            double[] kept = Arrays.copyOf(score, n), largest = p.clone();
            Arrays.sort(kept);
            Arrays.sort(largest);
            assertArrayEquals(Arrays.copyOfRange(largest, clouds - max, clouds), kept, 0, "the largest " + max + " hold the slots");
        }
    }

    /**
     * Handover by need: a slotted cloud keeps its whole volume at any age, near the eye or far (an age handover turned the near
     * clouds into haze at half their life while far ones kept their billows); only what its slot leaves goes to the haze within
     * the grid's cover, the rest to its matter rows, always whole.
     */
    @Test
    void aSlottedCloudKeepsItsVolumeAtAnyAge() {
        for (double cover : new double[]{0, 0.5, 1}) {
            double[] s = FarBlasts.shares(1, cover, true);
            assertEquals(1, s[0], 0, "slotted: its volume whole (cover " + cover + ")");
            assertEquals(0, s[1], 0, "no haze for a slotted cloud");
        }
        for (double slot = 0; slot <= 1; slot += 0.1)
            for (double cover : new double[]{0, 0.3, 1}) {
                double[] s = FarBlasts.shares(slot, cover, true);
                assertEquals(1, s[0] + s[1] + s[2], 1e-12, "matter whole");
                assertEquals((1 - slot) * cover, s[1], 1e-12, "the haze draws what the fading slot leaves");
            }
    }

    @Test
    void underTheCapEveryCloudHoldsASlot() {
        double[] score = new double[FarBlasts.VOL_MAX];
        for (int n = 0; n < 150; n++) assertEquals(n, FarBlasts.slotFor(score, n, FarBlasts.VOL_MAX, 1e-9));
        assertEquals(-1, FarBlasts.slotFor(score, 0, 0, 1), "no slots: matter rows only");
    }
}
