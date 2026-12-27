package ua.zentix.incoming.client.fx;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FireSmokeTest {
    /** Oil of a dead substation has no fire blocks: near the player its flame was nobody's, and smoke rose from nothing. */
    @Test
    void oilShowsItsFlameAtAnyDistance() {
        assertEquals(1, FireSmoke.body(false, 0));
        assertEquals(0, FireSmoke.body(true, 0), "fire blocks are the flame there");
        assertEquals(1, FireSmoke.body(true, 1));
    }

    /** In a room the flame ends at the ceiling: its body is one square, whose top stood on the floor above. */
    @Test
    void flameEndsAtTheCeiling() {
        assertEquals(4.6, FireSmoke.under(4.6, 0.5, up -> false));
        assertEquals(2.5, FireSmoke.under(4.6, 0.5, up -> up == 3 || up == 4));
        assertEquals(4.6, FireSmoke.under(4.6, 0.5, up -> up == 6), "a high ceiling");
    }
}
