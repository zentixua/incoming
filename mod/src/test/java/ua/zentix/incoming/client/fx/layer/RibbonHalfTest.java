package ua.zentix.incoming.client.fx.layer;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A ribbon piece goes to the half-resolution target by its width alone ({@link FxQuads#wideOnScreen}): a tube's end is laid as short
 * pieces, and one left at full resolution beside half-resolution neighbours drew a dotted seam (frames round 8, Shahed-136 6 s).
 */
class RibbonHalfTest {
    @Test
    void aShortWidePieceOfAWideStripIsHalfResolution() {
        // corners a −, a +, b +, b −: 100 px across, 10 px along
        float[] x = {0, 0, 10, 10}, y = {0, 100, 100, 0};
        assertTrue(FxQuads.wideOnScreen(true, x, y, HalfPass.WIDE), "a ribbon piece: its width decides");
        assertFalse(FxQuads.wideOnScreen(false, x, y, HalfPass.WIDE), "a club 10 px thin stays at full resolution");
        // a strip narrower than the threshold stays at full resolution however long
        float[] lx = {0, 0, 400, 400}, ly = {0, 20, 20, 0};
        assertFalse(FxQuads.wideOnScreen(true, lx, ly, HalfPass.WIDE));
    }
}
