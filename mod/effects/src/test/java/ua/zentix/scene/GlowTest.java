package ua.zentix.scene;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class GlowTest {
    @Test
    void lampReachesAsFarAsItIsSeen() {
        assertEquals(0, Glow.level(.8, 0));
        assertEquals(11, Glow.level(.8, 2));
        assertEquals(15, Glow.level(3, 5), "no more than the game's brightest");
        assertTrue(Glow.level(.2, 1) < Glow.level(.4, 1));
    }
}
