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
}
