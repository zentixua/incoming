package ua.zentix.incoming.client.fx.particle;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.layer.FxAtlas;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** The baked flame frames are consecutive, not a loop (review #854: the 31→0 step is a cut): a flame never plays across the end. */
class FlameLoopTest {
    @Test
    void aFlameNeverWrapsTheLoop() {
        for (int life = 1; life <= 20; life++) {
            int last = FlameStarts.of(life) - 1;
            double end = last + life * FxAtlas.flameFps() / 20.0;
            assertTrue(end <= FxAtlas.FLAME_FRAMES - 1, "life " + life + ": from frame " + last + " to " + end);
        }
    }

    /** Access to the package-private start range. */
    static final class FlameStarts {
        static int of(int life) {
            return FxParticle.flameStarts(life);
        }
    }
}
