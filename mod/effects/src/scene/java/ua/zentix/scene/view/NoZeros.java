package ua.zentix.scene.view;

import java.util.function.IntBinaryOperator;

/**
 * A picture without blocks of 8 x 8 texels that are all zero. NVIDIA's driver 595.84 keeps such a block as "cleared to zero" and later shows the colour of some other clear there, the sky's or the loading screen's: the empty
 * corners of every fireball stood as a white rectangle (RTX 4060 Ti; right again in 595.112.07). For pictures laid over the frame by their own colour; what the game cuts by alpha does not show it.
 */
public final class NoZeros {
    private NoZeros() {}

    public static final int BLOCK = 8;
    /** Blue 1 of 255 at alpha 0 (ABGR), the least there is and the colour the eye sees least; red and green of a motion map are the motion. */
    public static final int SPECK = 0x00010000;

    /** Sets a texel. */
    public interface Put { void at(int x, int y, int abgr); }

    /** One texel in the middle of each block of zeros of a picture {@code w} by {@code h} gets {@link #SPECK}. */
    public static void speck(int w, int h, IntBinaryOperator get, Put put) {
        for (int y = 0; y < h; y += BLOCK) for (int x = 0; x < w; x += BLOCK) if (empty(x, y, w, h, get)) put.at(Math.min(x + 3, w - 1), Math.min(y + 3, h - 1), SPECK);
    }

    private static boolean empty(int x0, int y0, int w, int h, IntBinaryOperator get) {
        for (int y = y0; y < Math.min(y0 + BLOCK, h); y++) for (int x = x0; x < Math.min(x0 + BLOCK, w); x++) if (get.applyAsInt(x, y) != 0) return false;
        return true;
    }
}
