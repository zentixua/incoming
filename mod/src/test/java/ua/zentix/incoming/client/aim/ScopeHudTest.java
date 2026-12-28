package ua.zentix.incoming.client.aim;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The line over the hotbar and the binoculars' order never share pixels, whatever bars stand over the hotbar. */
class ScopeHudTest {
    /** Height of a line of text. */
    private static final int TEXT = 9;

    @Test
    void messageStandsClearOfTheOrder() {
        // health; armour, absorption, air and a mount's health add rows of ten
        for (int bars = 39; bars <= 109; bars += 10) {
            // counted from the bottom of the screen, as Gui.renderOverlayMessage and ScopeHud.render place them
            int message = Math.max(bars + 9, 68) + 4 + ScopeHud.lift(bars, false), order = 46 + bars - 22;
            assertTrue(message - TEXT > order, "bars " + bars + ": message " + message + ", order " + order);
        }
    }

    /** Without bars the order lies low enough: the message stays where the game puts it. */
    @Test
    void creativeKeepsTheGamesPlace() {
        assertEquals(0, ScopeHud.lift(39, true));
    }
}
