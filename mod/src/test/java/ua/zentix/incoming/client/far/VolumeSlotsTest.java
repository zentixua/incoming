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
     * The handover to the haze: none before {@link FarBlasts#HANDOVER} of a cloud's visible life, all of it after the fade, smooth
     * and monotone between (the matter is conserved: the haze draws 1 − the volume's share, {@code FarBlasts.haze}).
     */
    @Test
    void oldCloudsHandOverSmoothly() {
        double life = 276, prev = 0;
        assertEquals(0, FarBlasts.handedOver(life, FarBlasts.HANDOVER * life - 1e-6), 0);
        assertEquals(1, FarBlasts.handedOver(life, (FarBlasts.HANDOVER + FarBlasts.HANDOVER_FADE) * life + 1e-6), 0);
        for (double t = 0; t <= life; t += 0.05) {
            double h = FarBlasts.handedOver(life, t);
            // a smoothstep's steepest step: 1.5 · dt / its span (no jump anywhere)
            org.junit.jupiter.api.Assertions.assertTrue(h >= prev && h - prev <= 1.5 * 0.05 / (FarBlasts.HANDOVER_FADE * life) + 1e-9,
                    "smooth and monotone at " + t + " s");
            prev = h;
        }
    }

    @Test
    void underTheCapEveryCloudHoldsASlot() {
        double[] score = new double[FarBlasts.VOL_MAX];
        for (int n = 0; n < 150; n++) assertEquals(n, FarBlasts.slotFor(score, n, FarBlasts.VOL_MAX, 1e-9));
        assertEquals(-1, FarBlasts.slotFor(score, 0, 0, 1), "no slots: matter rows only");
    }
}
