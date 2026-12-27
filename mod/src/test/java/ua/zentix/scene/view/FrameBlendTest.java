package ua.zentix.scene.view;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.lwjgl.opengl.GL11;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The sky over a nuclear burst turned white in one frame: a pack's particle had changed OpenGL's blending behind the game's cache, which then skipped every call for the usual one. */
class FrameBlendTest {
    private static final List<Integer> USUAL = List.of(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
    private static final List<Integer> PACK = List.of(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);

    private static final class Driver implements FrameBlend.Keeper {
        boolean on = true;
        List<Integer> way = USUAL;

        @Override
        public void off() {
            on = false;
        }

        @Override
        public void way(int src, int dst, int srcAlpha, int dstAlpha) {
            way = List.of(src, dst, srcAlpha, dstAlpha);
        }
    }

    /** Like {@code GlStateManager}: passes on only what it takes for a change. */
    private static final class Cache implements FrameBlend.Keeper {
        final Driver driver;
        boolean on;
        List<Integer> way;

        Cache(Driver driver, boolean on, List<Integer> way) {
            this.driver = driver;
            this.on = on;
            this.way = way;
        }

        @Override
        public void off() {
            if (on) driver.off();
            on = false;
        }

        @Override
        public void way(int src, int dst, int srcAlpha, int dstAlpha) {
            List<Integer> its = List.of(src, dst, srcAlpha, dstAlpha);
            if (!its.equals(way)) driver.way(src, dst, srcAlpha, dstAlpha);
            way = its;
        }
    }

    @Test
    void whateverEitherOfThemTookForTrueBothHaveTheUsualWay() {
        for (List<Integer> cached : List.of(USUAL, PACK)) for (List<Integer> real : List.of(USUAL, PACK)) for (boolean on : new boolean[] {true, false}) {
            Driver driver = new Driver();
            driver.way = real;
            Cache game = new Cache(driver, on, cached);
            FrameBlend.agree(driver, game);
            assertEquals(USUAL, driver.way);
            assertEquals(USUAL, game.way);
            assertEquals(false, driver.on);
            assertEquals(false, game.on);
        }
    }
}
