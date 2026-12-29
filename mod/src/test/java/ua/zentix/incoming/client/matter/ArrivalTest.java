package ua.zentix.incoming.client.matter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Who comes 20 s after a burst saw an empty sky, then a whole mushroom in it. */
class ArrivalTest {
    private boolean level, empty; private long now = 5000;

    @Test
    void theLoadingScreenStaysForACloudOnItsWayButNotForEver() {
        Arrival a = new Arrival(() -> level, () -> empty, () -> now);
        assertFalse(a.getAsBoolean(), "the game's own reason holds it");
        now += 20_000; level = true; assertTrue(a.getAsBoolean(), "no burst: not a moment longer than the game has it");
        a = new Arrival(() -> level, () -> empty, () -> now); empty = true;
        assertFalse(a.getAsBoolean()); now += Arrival.MOST - 1; assertFalse(a.getAsBoolean());
        empty = false; assertTrue(a.getAsBoolean(), "the cloud is there");
        empty = true; now++; assertTrue(a.getAsBoolean(), "a slow card does not keep the player out");
    }
}
