package ua.zentix.matter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** The shining bodies at a time between two solutions ({@link MatterPicture#at}). */
class BodiesBetweenTest {
    private static float[] of(float[]... all) { float[] to = new float[28]; for (int i = 0; i < all.length; i++) System.arraycopy(all[i], 0, to, 7 * i, 7); return to; }

    @Test
    void theEdgeOfABodyGoesOnFromOneSolutionToTheNext() {
        float[] cap = {0, 500, 0, 356, 3000, 9, .2f}, bell = {0, 300, 0, 359, 3100, 7, .1f}, cap2 = {2, 505, 0, 367, 2900, 9, .3f}, bell2 = {2, 285, 0, 371, 2800, 7, .2f};
        // sorted by heat: they have changed places
        float[] was = of(bell, cap), is = of(cap2, bell2);
        for (float share : new float[]{0, .25f, .5f, 1}) {
            float[] early = MatterPicture.at(was, is, share, 7), late = MatterPicture.at(is, was, 1 - share, 7);
            for (int i = 0; i < 7; i++) { assertEquals(early[i], late[7 + i], 1e-3f); assertEquals(early[7 + i], late[i], 1e-3f); }
            assertEquals(359 + share * 12, early[3], 1e-3f); assertEquals(300 - share * 15, early[1], 1e-3f);
        }
    }

    @Test
    void aBodyThatOneSolutionHasNotStaysInTheOther() {
        float[] one = of(new float[]{0, 500, 0, 300, 700, 9, 1}), none = new float[28], far = of(new float[]{2000, 500, 0, 300, 700, 9, 1});
        assertArrayEquals(one, MatterPicture.at(one, none, .5f, 7)); assertArrayEquals(none, MatterPicture.at(none, one, .5f, 7)); assertArrayEquals(one, MatterPicture.at(one, far, .5f, 7));
    }
}
