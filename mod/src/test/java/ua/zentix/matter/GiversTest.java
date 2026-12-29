package ua.zentix.matter;

import org.junit.jupiter.api.Test;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Shape;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Whose cells give way: a trail's along its whole length, never a burst's that stands in it. */
class GiversTest {
    private static Release ball(double x, double y, double r, boolean aside) {
        Release s = new Release((float) x, (float) y, 0, Shape.ball(0, 0, 0, r), Amounts.NONE, 0, 0, Dust.EARTH, false); return aside ? s.giving() : s;
    }

    @Test
    void aTrailGivesWayAndABurstInItDoesNot() {
        Givers of = new Givers();
        of.add(ball(0, 0, 2, false));
        assertFalse(of.aside(300, 100, 0, 8, 8), "with no trail in the air nothing gives way");
        for (int i = 0; i <= 60; i++) of.add(ball(10 * i, 50, 1, true));
        assertFalse(of.aside(-4, -4, -4, 8, 8), "the launch's own cloud");
        for (int x = 20; x <= 600; x += 40) assertTrue(of.aside(x, 46, -4, 8, 8), "the trail at " + x);
        of.add(ball(300, 50, 6, false));
        assertFalse(of.aside(300, 50, 0, 8, 8), "the burst in the trail");
        assertFalse(of.aside(310, 46, -4, 8, 8), "the burst's cloud over the trail");
        assertTrue(of.aside(400, 46, -4, 8, 8), "the trail beyond it");
        of.pass(10, 5, 0);
        assertFalse(of.aside(350, 50, 0, 8, 8), "the burst's cloud goes with the wind");
        of.clear();
        assertFalse(of.aside(400, 46, -4, 8, 8));
    }

    /** However many trails there were since, a strike's cloud is its own, up to where it has risen. */
    @Test
    void aStrikeIsNeitherForgottenNorLeftBehind() {
        Givers of = new Givers(); of.add(ball(0, 0, 6, false));
        for (int i = 0; i < 2000; i++) of.add(ball(1000 + 10 * i, 50, 1, true));
        assertFalse(of.aside(-4, 0, -4, 8, 8));
        of.pass(9, 0, 0); for (int x = -300; x <= 300; x += 10) of.add(ball(x, 120, 1, true));
        for (int y = 0; y <= 96; y += 8) assertFalse(of.aside(-4, y, -4, 8, 8), "its column at " + y);
        assertTrue(of.aside(200, 116, -4, 8, 8), "the trail beside it");
        for (int i = 0; i < 700; i++) of.pass(1, 0, 0);
        assertTrue(of.alone());
    }

    /** Dust a strike's front lifts is the strike's, as wide as the front has run, with a trail nearer to it than the strike's own cloud. */
    @Test
    void whatAFrontLiftsDoesNotGiveWay() {
        Givers of = new Givers(); Object front = new Object(); of.add(ball(0, 2, 4, false));
        for (int y = 0; y <= 300; y += 10) of.add(ball(80, y, 1, true));
        assertTrue(of.aside(72, 0, -4, 8, 8));
        of.front(front, 0, 0, 0, 90, 6);
        assertFalse(of.aside(72, 0, -4, 8, 8), "under the trail"); assertFalse(of.aside(-88, 0, -4, 8, 8));
        assertTrue(of.aside(76, 200, -4, 8, 8), "the trail high over it");
        of.pass(10, 5, 0); of.front(front, 0, 0, 0, 120, 6);
        assertFalse(of.aside(-118, 0, -4, 8, 8), "the front runs on while the first dust goes with the wind");
    }
}
