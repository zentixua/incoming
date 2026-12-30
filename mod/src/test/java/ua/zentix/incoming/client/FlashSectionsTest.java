package ua.zentix.incoming.client;

import net.minecraft.world.level.LevelAccessor;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.FlashSections.Burst;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The land a flash burns is shown at once: never by single sections, at any speed of the server. */
class FlashSectionsTest {
    private static Burst burst(double front, boolean sight) {
        return new Burst(1, 0, 0, 1000, front, sight, false);
    }

    /** Between two worlds the game draws a frame: nothing may work on the old one in it. A server's own world of a single-player game is not the player's. */
    @Test
    void aWorldThatIsLeftWaitsForNothing() {
        FlashSections.holdForTest(burst(0, false));
        FlashSections.left(world(false));
        assertFalse(FlashSections.idle());
        FlashSections.left(world(true));
        assertTrue(FlashSections.idle());
    }

    private static LevelAccessor world(boolean clientSide) {
        return (LevelAccessor) java.lang.reflect.Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(), new Class<?>[]{LevelAccessor.class},
                (p, m, a) -> m.getName().equals("isClientSide") ? clientSide : null);
    }

    /** Built sections wait for the server's word, and the word for the builders. */
    @Test
    void nothingIsShownUntilTheLandInSightIsThereAndBuilt() {
        assertFalse(FlashSections.shows(List.of(burst(0, false)), true));
        assertFalse(FlashSections.shows(List.of(burst(0, true)), false));
        assertTrue(FlashSections.shows(List.of(burst(0, true)), true));
        // a second burst whose land is still to come: a section may be of both
        assertFalse(FlashSections.shows(List.of(burst(0, true), burst(0, false)), true));
        assertTrue(FlashSections.shows(List.of(), false));
    }

    /** A word that is late or lost holds nothing up without end, and what comes without one is shown in steps, not one by one. */
    @Test
    void whatHasComeIsShownAtTheEndOfTheWhite() {
        long second = 1_000_000_000L;
        assertFalse(FlashSections.late(FlashSections.WHITE - 1, false, 9 * second, 9 * second));
        assertFalse(FlashSections.late(FlashSections.WHITE + 5, true, 9 * second, 9 * second), "the picture is still white");
        assertTrue(FlashSections.late(FlashSections.WHITE, false, 9 * second, 9 * second));
        assertFalse(FlashSections.late(FlashSections.WHITE + 5, false, second / 20, 9 * second), "the rest is on its way");
        assertTrue(FlashSections.late(FlashSections.ENOUGH, false, second / 20, 9 * second), "a server that takes seconds");
        assertFalse(FlashSections.late(FlashSections.WHITE + 5, false, second, second / 4));
        assertTrue(FlashSections.late(FlashSections.WHITE + 25, false, second, second));
    }

    /** What the wave has reached comes with it, and what no light reaches is not touched. */
    @Test
    void onlyTheLandBetweenTheWaveAndTheEndOfTheLightWaits() {
        Burst b = burst(300, false);
        assertFalse(b.holds(290, 0));
        assertTrue(b.holds(310, 0));
        assertTrue(b.holds(0, 1000));
        assertFalse(b.holds(0, 1100));
        // before the client knows where the wave is all of it waits
        assertTrue(burst(Double.NaN, false).holds(0, 0));
    }
}
