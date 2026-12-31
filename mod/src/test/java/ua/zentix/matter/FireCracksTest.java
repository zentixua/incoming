package ua.zentix.matter;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.matter.source.Mushroom;

/** The cracks in a ball's fire go by its size ({@link MatterPicture#cracks}): by those of a great one a ball of 5 kt on the ground had seven lumps across, and from 2 km off was a disc of light and dark squares. */
class FireCracksTest {
    /** The clouds of bursts so many kt on the ground, side by side, and their hot bodies, at {@code t} s. */
    private static float[] cracks(double t, double... kts) {
        float[] whole = new float[5 * kts.length], hot = new float[28]; int n = 0;
        for (int i = 0; i < kts.length; i++) {
            var cap = Mushroom.cap(kts[i], 0, true, 1, 1, 0, 0); var ball = cap.apply(t); float x = 5000 * i;
            whole[5 * i] = x; whole[5 * i + 1] = (float) ball.y(); whole[5 * i + 3] = (float) ball.radius();
            float[] of = Mushroom.hot(t, kts[i], true, 1, 1, cap); of[0] += x; System.arraycopy(of, 0, hot, 7 * n++, 7);
        }
        return MatterPicture.cracks(whole, hot);
    }

    @Test
    void aSmallBallHasAsManyLumpsAcrossAsAGreatOne() {
        for (double kt : new double[]{3, 5, 8}) for (double t : new double[]{2, 3, 4, 6}) {
            float[] c = cracks(t, kt); double finer = c[1] / (c[0] + c[1]), across = 2 * Mushroom.cap(kt, 0, true, 1, 1, 0, 0).apply(t).radius() / (64 * Math.pow(2, -finer));
            assertTrue(across > 9.5, kt + " kt at " + t + " s: " + across);
        }
    }

    @Test
    void aGreatBallKeepsItsOwnToTheBit() {
        for (double kt : new double[]{15, 100}) for (double t : new double[]{2, 3, 4, 6}) assertArrayEquals(new float[]{1, 0}, cracks(t, kt), kt + " kt at " + t);
        assertArrayEquals(new float[]{1, 0}, MatterPicture.cracks(new float[0], new float[28]), "no fire");
    }

    /** A great ball goes out beside a small one that burns: the small one's cracks do not leap. */
    @Test
    void nothingLeapsAsOneOfTwoGoesOut() {
        float[] whole = {0, 0, 0, 340, 0, 5000, 0, 0, 217, 0}, both = new float[28], one = new float[28]; both[3] = 400; both[4] = 611; both[7] = 5000; both[10] = 250; both[11] = 4000; System.arraycopy(both, 7, one, 0, 7);
        assertArrayEquals(MatterPicture.cracks(whole, one), MatterPicture.cracks(whole, both), .01f); assertTrue(MatterPicture.cracks(whole, one)[1] > .5f);
    }
}
