package ua.zentix.incoming.client.fx.layer;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A quad's screen rectangle for the half-resolution plan ({@link FxQuads#screenRect}): one reaching behind the eye covers what
 * its part in front of the near plane projects to, not the whole frame. Taken as the whole frame, fire around the camera inside a
 * 300-strike raid cut 985 of 1000 tiles and put every smoke quad behind it at full resolution (quads pass 11.9 ms against 1.2).
 */
class QuadScreenRectTest {
    @Test
    void aQuadInFrontIsItsProjection() {
        float[] r = new float[4];
        assertTrue(FxQuads.screenRect(new float[]{-0.5f, 0.5f, 0.5f, -0.5f}, new float[]{-0.5f, -0.5f, 0.5f, 0.5f}, new float[]{1, 1, 1, 1}, 100, 100, r));
        assertEquals(25, r[0], 1e-4);
        assertEquals(25, r[1], 1e-4);
        assertEquals(75, r[2], 1e-4);
        assertEquals(75, r[3], 1e-4);
    }

    @Test
    void aQuadReachingBehindTheEyeCoversOnlyItsSide() {
        // a quad at the right of the view, its far edge 1 deep, its near edge behind the eye
        float[] r = new float[4];
        assertTrue(FxQuads.screenRect(new float[]{0.5f, 0.5f, 0.5f, 0.5f}, new float[]{0, 0.5f, 0.5f, 0}, new float[]{1, 1, -1, -1}, 100, 100, r));
        assertEquals(75, r[0], 1e-3, "from its far edge rightwards");
        assertEquals(50, r[1], 1e-3);
        assertTrue(r[2] > 100, "out past the frame's right edge");
    }

    @Test
    void aQuadWhollyBehindTheEyeCoversNothing() {
        assertFalse(FxQuads.screenRect(new float[]{0, 1, 1, 0}, new float[]{0, 0, 1, 1}, new float[]{-1, -1, -2, -2}, 100, 100, new float[4]));
    }
}
