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

    /** A strike beside the eye minutes after a burst: the burst's smoke far off gives way, never the strike's, a house's that burns nearby, or a burst's in its first minute. */
    @Test
    void oldSmokeFarOffGivesWayToAFreshStrikeNearby() {
        Givers of = new Givers(); of.add(ball(2000, 60, 60, false)); of.add(ball(120, 2, 3, false)); of.pass(30, 0, 0);
        of.add(ball(60, 0, 3, false)); of.look(0, 2, 0);
        assertFalse(of.yields(), "the burst is still young"); of.pass(1, 0, 0);
        of.pass(89, 0, 0); of.look(0, 2, 0); assertFalse(of.yields(), "nothing fresh is near");
        of.add(ball(-60, 0, 3, false)); of.look(0, 2, 0); assertTrue(of.yields());
        assertTrue(of.far(1990, 60, 0, 64, 64), "the burst's smoke"); assertTrue(of.aside(1990, 60, 0, 64, 64) || of.far(1990, 60, 0, 64, 64));
        assertFalse(of.far(118, 2, 0, 8, 8), "a house nearby"); assertFalse(of.far(-64, 40, 0, 8, 8), "the strike's column");
        of.pass(61, 0, 0); of.look(0, 2, 0); assertFalse(of.near()); assertTrue(of.yields(), "till it has its own cells again"); of.yielded(); assertFalse(of.far(1990, 60, 0, 64, 64));
    }

    /** A great burst two kilometres off fills the view: the smoke an evening left beyond it gives way as it does for a strike beside the eye. A strike as far off, or the same burst from far beyond the horizon, is small, and nothing changes for it. */
    @Test
    void oldSmokeGivesWayToAGreatBurstFarOff() {
        for (double[] at : new double[][]{{2250, 260, 1}, {2250, 6, 0}, {60000, 260, 0}}) {
            Givers of = new Givers(); of.add(ball(-12000, 300, 40, false)); of.add(ball(40, 2, 3, false)); of.pass(600, 0, 0); of.add(ball(-12000, 300, 40, false)); of.pass(90, 0, 0);
            of.add(ball(at[0], 100, at[1], false)); of.look(0, 2, 0); boolean big = at[2] > 0; String what = at[1] + " m at " + at[0];
            assertTrue(of.yields() == big, what); if (!big) continue;
            assertTrue(of.far(-12050, 300, 0, 64, 64), "the old smoke"); assertFalse(of.far((float) at[0] - 64, 400, 0, 128, 128), "the burst's own cloud");
        }
    }

    /** The dust of a burst's wave lies about the eye too: a strike two minutes later stood in it as a lump. */
    @Test
    void aFrontsOldDustGivesWayBesideTheEye() {
        Givers of = new Givers(); Object wave = new Object(); of.front(wave, 2000, 0, 0, 3000, 80); of.add(ball(-120, 2, 3, false)); of.pass(120, 0, 0); of.front(wave, 2000, 0, 0, 6000, 80);
        of.look(0, 2, 0); assertFalse(of.yields(), "nothing fresh"); of.add(ball(60, 2, 3, false)); of.look(0, 2, 0); assertTrue(of.yields());
        assertTrue(of.far(0, 2, 40, 16, 16), "the wave's dust"); assertFalse(of.far(58, 2, 0, 8, 8), "the strike"); assertFalse(of.far(-122, 2, 0, 8, 8), "a house in the dust");
    }

    /** A great burst's smoke that grew old gave way to its own that was still young, and went on so with nothing fresh near: a strike two minutes after it did not begin it anew, and was born in the old smoke's cells, 2.5 times its own. */
    @Test
    void aStrikeBeginsItAnewWhereTheOldGivesWayAlready() {
        Givers of = new Givers(); Object wave = new Object(); of.front(wave, 5000, 0, 0, 3000, 80); of.add(ball(5000, 60, 200, false)); of.pass(30, 0, 0); of.add(ball(5000, 4000, 200, false)); of.pass(31, 0, 0);
        assertTrue(of.look(0, 2, 0), "the burst's dust gives way to the last of its cloud"); of.handed(); assertFalse(of.look(0, 2, 0), "once");
        of.pass(60, 0, 0); assertFalse(of.look(0, 2, 0)); assertTrue(of.yields()); assertFalse(of.near(), "nothing is fresh");
        of.add(ball(60, 2, 3, false)); assertTrue(of.look(0, 2, 0), "a strike"); assertTrue(of.look(0, 2, 0), "until it is done"); of.handed(); assertTrue(of.far(5000, 60, 0, 64, 64)); assertFalse(of.far(58, 2, 0, 8, 8));
        of.pass(1, 0, 0); of.add(ball(-90, 2, 3, false)); assertFalse(of.look(0, 2, 0), "the next of a raid: the first is fresh still");
    }

    /** A burst's fires came as hundreds of new clouds every minute: they were all fresh, and they crowded out the front that lifted the dust. */
    @Test
    void aBurstsFiresAreNotFreshAndLeaveItsFront() {
        Givers of = new Givers(); Object wave = new Object(); of.front(wave, 5000, 0, 0, 100, 80); of.pass(120, 0, 0);
        for (int i = 0; i < 600; i++) of.add(ball(4000 + 10 * i, 2, 3, false).aged());
        of.front(wave, 5000, 0, 0, 4500, 80); of.add(ball(60, 2, 3, false)); of.look(0, 2, 0); assertTrue(of.yields());
        assertTrue(of.far(5000, 2, 0, 64, 64), "the fires"); assertTrue(of.far(600, 2, 0, 16, 16), "the wave's dust"); assertFalse(of.far(58, 2, 0, 8, 8), "the strike");
    }

    /** The wind makes a new cloud of each fire every few metres: a strike beside the eye was crowded out in seconds, and its smoke went the way of the city's. */
    @Test
    void aBurningCityDoesNotCrowdAStrikeOut() {
        Givers of = new Givers(); Object wave = new Object(); of.look(0, 2, 0); of.front(wave, 2000, 0, 0, 3000, 80); of.pass(120, 0, 0); of.add(ball(60, 2, 3, false));
        for (int s = 0; s < 50; s++) {
            of.pass(1, 10, 0); for (int i = 0; i < 64; i++) of.add(ball(1000 + 40 * i, 2, 3, false).aged());
            of.front(wave, 2000, 0, 0, 6000, 80); of.look(0, 2, 0); assertTrue(of.near(), "at " + s); assertFalse(of.far(66 + 10 * s, 4, 0, 8, 8), "the strike at " + s);
        }
        assertTrue(of.far(3000, 2, 0, 64, 64), "the fires");
    }

    /** Every strike has a front of its own: hundreds of them, long over, left no place for the next strike. */
    @Test
    void aLongRaidsFrontsLeaveRoomForTheNextStrike() {
        Givers of = new Givers(); of.look(0, 2, 0);
        for (int i = 0; i < 400; i++) { of.add(ball(400 + 5 * i, 2, 3, false)); of.front(new Object(), 400 + 5 * i, 0, 0, 60, 6); of.pass(1.1f, 0, 0); }
        of.add(ball(60, 2, 3, false)); of.look(0, 2, 0); assertTrue(of.near()); assertFalse(of.far(58, 2, 0, 8, 8));
    }

    /** A fire gives a new breath every second for as long as it burns: it keeps its cells, but does not hold back a great cloud's for hours. */
    @Test
    void aFireThatBurnsOnIsNoFreshStrike() {
        Givers of = new Givers(); Object wave = new Object(); of.front(wave, 2000, 0, 0, 3000, 80); of.pass(120, 0, 0);
        of.add(ball(100, 2, 3, false).aged()); of.look(0, 2, 0); assertFalse(of.yields()); of.add(ball(-60, 2, 3, false)); of.look(0, 2, 0); assertTrue(of.yields());
        for (int s = 0; s < 61; s++) { of.pass(1, 0, 0); of.add(ball(100, 2, 3, false).aged()); of.look(0, 2, 0); assertFalse(of.far(98, 2, 0, 8, 8), "the fire"); }
        assertFalse(of.near());
    }

    /** What burns for a minute drifts with the wind and is a new cloud every few metres: it is fresh by its event's beginning, or a tank's fire by the crater held a mushroom in fine cells for two minutes. */
    @Test
    void aDriftingFireIsFreshByItsEventsBeginning() {
        Givers of = new Givers(); Object wave = new Object(); of.front(wave, 5000, 0, 0, 3000, 80); of.pass(60, 0, 0);
        for (int s = 0; s < 60; s++) { of.add(ball(5000, 2, 3, false).aged(s)); of.pass(1, 10, 0); }
        of.pass(1, 10, 0); of.add(ball(-60, 2, 3, false)); of.look(0, 2, 0); assertTrue(of.yields());
        for (int x = 5000; x < 5600; x += 50) assertTrue(of.far(x, 0, 0, 8, 8), "at " + x);
        assertFalse(of.far(-62, 2, 0, 8, 8));
    }

    /** A strike that falls into the smoke of an old fire takes its own cells where it is born: merged with the fire's source it once began in cells of eight metres, lost its throw and lay as a heap. */
    @Test
    void aStrikeBesideAnOldFireIsBornInItsOwnCells() {
        Givers of = new Givers(); Object wave = new Object(); of.front(wave, 5000, 0, 0, 3000, 80); of.pass(120, 0, 0);
        of.add(ball(7, 2, 3, true)); of.pass(1, 0, 0);
        of.add(ball(0, 2, 3, false)); of.look(0, 2, 0); assertTrue(of.yields());
        for (int x = -4; x < 4; x += 4) assertFalse(of.far(x, 0, 0, 8, 8), "at " + x);
    }

    /** An evening's smoke is there longer than its sources are remembered: it gives way to a blast near the eye all the same, until the air is clean. */
    @Test
    void smokeWhoseSourceIsForgottenGivesWay() {
        Givers of = new Givers(); of.add(ball(3000, 100, 200, false).aged()); for (int i = 0; i < 700; i++) of.pass(1, 0, 0);
        assertTrue(of.alone(), "its source is known no more"); assertTrue(of.forgot);
        of.add(ball(0, 0, 4, false)); of.look(0, 2, 60); assertTrue(of.yields()); assertTrue(of.far(5000, 100, 0, 512, 512), "the old haze"); assertFalse(of.far(-4, 0, -4, 8, 8), "the blast");
        of.clear(); assertFalse(of.forgot); of.add(ball(0, 0, 4, false)); of.look(0, 2, 60); assertFalse(of.yields(), "in clean air there is nothing to give way");
    }
}
