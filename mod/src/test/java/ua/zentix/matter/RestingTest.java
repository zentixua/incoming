package ua.zentix.matter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** How often the pictures of the frame's size are made anew while the window changes ({@link Resting}). */
class RestingTest {
    private static final long MS = 1_000_000L;

    /** Sizes made for by a view that asks once a frame and makes its pictures when it may. */
    private static final class View {
        final Resting size = new Resting(); long now = 50 * MS; int made, width;

        void frames(int count, int width, long each) {
            for (int i = 0; i < count; i++) { now += each * MS; if (size.takes(width, 500, now) && width != this.width) { this.width = width; made++; } }
        }
    }

    @Test void theFirstPictureAndASingleChangeWaitForNothing() {
        View v = new View(); v.frames(1, 854, 10); assertEquals(1, v.made);
        v.frames(200, 854, 10); v.frames(1, 1920, 10); assertEquals(2, v.made, "a window made full screen has its pictures in that very frame");
    }

    @Test void aWindowDrawnByHandIsFollowedTwice() {
        View v = new View(); v.frames(200, 800, 10);
        for (int i = 1; i <= 90; i++) v.frames(1, 800 + 5 * i, 16);
        assertEquals(2, v.made, "where it began, and nothing of the 89 sizes after it");
        v.frames(6, 1250, 16); assertEquals(2, v.made);
        v.frames(1, 1250, 16); assertEquals(3, v.made); assertEquals(1250, v.width, "the size it was left at");
    }

    @Test void aFastGameIsNoDifferent() {
        View v = new View(); v.frames(2000, 800, 1);
        for (int i = 1; i <= 90; i++) v.frames(16, 800 + 5 * i, 1);
        assertEquals(2, v.made, "sixteen frames of every size do not make it one that stands");
    }

    @Test void anotherShapeIsNotStretched() {
        assertTrue(Resting.alike(1600, 900, 800, 450)); assertTrue(Resting.alike(1640, 900, 1600, 900));
        assertFalse(Resting.alike(1250, 500, 800, 500)); assertFalse(Resting.alike(800, 500, 800, 600));
    }

    @Test void aSlowGameWaitsForOneFrame() {
        View v = new View(); v.frames(20, 800, 300); v.frames(1, 900, 300); v.frames(1, 950, 300); assertEquals(2, v.made);
        v.frames(1, 950, 300); assertEquals(3, v.made);
    }

    @Test void aSizeThatComesBackIsNotMadeAnew() {
        View v = new View(); v.frames(200, 800, 10); v.frames(10, 900, 10); v.frames(1, 850, 10); v.frames(20, 900, 10);
        assertEquals(2, v.made);
    }

    @Test void changesFarApartAreEachTaken() {
        View v = new View(); v.frames(200, 800, 10);
        for (int i = 1; i <= 6; i++) v.frames(170, 800 + 50 * i, 10);
        assertEquals(7, v.made);
    }

    @Test void howLongASizeHasStood() {
        Resting r = new Resting(); r.takes(800, 500, 7 * MS); r.takes(800, 500, 9 * MS); assertEquals(2 * MS, r.stood(9 * MS));
        r.takes(801, 500, 10 * MS); assertEquals(0, r.stood(10 * MS));
    }
}
