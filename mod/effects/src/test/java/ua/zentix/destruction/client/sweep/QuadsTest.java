package ua.zentix.destruction.client.sweep;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/** A pane is an arm, a post and an arm, each with its strip of one picture: one face shows the same. */
class QuadsTest {
    /** Of a pane along z, seen from the west, from {@code z0} to {@code z1}; the picture as wide as the block, shifted by {@code off}. */
    private static int[] strip(float z0, float z1, float off) {
        int[] v = new int[32];
        float[][] c = {{1, z0}, {0, z0}, {0, z1}, {1, z1}};
        for (int i = 0; i < 4; i++) {
            v[i * 8] = Float.floatToRawIntBits(.4375f);
            v[i * 8 + 1] = Float.floatToRawIntBits(c[i][0]);
            v[i * 8 + 2] = Float.floatToRawIntBits(c[i][1]);
            v[i * 8 + 3] = -1;
            v[i * 8 + 4] = Float.floatToRawIntBits(1 - c[i][1] + off);
            v[i * 8 + 5] = Float.floatToRawIntBits(1 - c[i][0]);
        }
        return v;
    }

    private static final float A = .4375f, B = .5625f;

    @Test
    void stripsOfOnePictureAreOneFace() {
        int[] one = Quads.join(strip(0, A, 0), strip(A, B, 0), .01f, .01f);
        assertNotNull(one);
        assertArrayEquals(strip(0, 1, 0), Quads.join(one, strip(B, 1, 0), .01f, .01f));
        assertArrayEquals(strip(0, 1, 0), Quads.join(strip(B, 1, 0), one, .01f, .01f), "in whatever order");
    }

    @Test
    void othersStayTwo() {
        assertNull(Quads.join(strip(0, A, 0), strip(B, 1, 0), .01f, .01f), "a gap between them");
        assertNull(Quads.join(strip(0, A, 0), strip(A, 1, .2f), .01f, .01f), "another part of the picture");
        int[] bent = strip(A, 1, 0);
        for (int i = 2; i < 4; i++) bent[i * 8] = Float.floatToRawIntBits(.8f);
        assertNull(Quads.join(strip(0, A, 0), bent, .01f, .01f), "round a corner");
        int[] turned = strip(A, 1, 0);
        for (int i = 0; i < 4; i++) turned[i * 8 + 4] = Float.floatToRawIntBits(Float.intBitsToFloat(turned[i * 8 + 4]) * 2 - .5625f);
        assertNull(Quads.join(strip(0, A, 0), turned, .01f, .01f), "a picture twice as dense");
    }
}
