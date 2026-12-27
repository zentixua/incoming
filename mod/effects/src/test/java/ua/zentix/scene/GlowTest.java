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

    @Test
    void aLampComesAndGoesInSteps() {
        assertEquals(4, Glow.toward(0, 13), "never at once");
        assertEquals(8, Glow.toward(4, 13));
        assertEquals(13, Glow.toward(8, 13), "and to the end, not a level short of it");
        assertEquals(13, Glow.toward(13, 14), "a flicker builds no sections");
        assertEquals(9, Glow.toward(13, 0));
        assertEquals(0, Glow.toward(1, 0), "out is out");
    }

    @Test
    void onlyLampsWhoseLightComesInMakeWayForAChunk() {
        assertTrue(Glow.reaches(5, 5, 1, 0, 0), "its own chunk");
        assertTrue(Glow.reaches(29, 5, 15, 0, 0), "14 blocks off, a level left");
        assertTrue(!Glow.reaches(30, 5, 15, 0, 0), "15 blocks off, none");
        assertTrue(Glow.reaches(-7, -7, 15, 0, 0));
        assertTrue(!Glow.reaches(-8, -8, 15, 0, 0), "round the corner the way is the sum of both");
    }
}
