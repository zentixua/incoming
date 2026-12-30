package ua.zentix.incoming.client;

import me.cortex.voxy.client.core.rendering.building.BuiltSection;
import me.cortex.voxy.common.world.WorldEngine;
import me.cortex.voxy.common.world.WorldSection;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Of a held square of the far picture what falls goes with the blow, and what is new in the ruins comes where the front has passed. */
class VoxyHoldTest {
    /** Voxy's manager with our hook in it, as {@code AsyncNodeManagerMixin} puts it there. */
    public static final class Manager {
        final List<String> shown = new ArrayList<>();

        void submitGeometryResult(BuiltSection mesh) {
            if (!VoxyHold.keeps(this, mesh)) shown.add(mesh.name);
        }

        void submitChildChange(WorldSection section) {}
    }

    private static final long SQUARE = VoxyHold.square(0, 0);
    private final Manager voxy = new Manager();

    private void mesh(int level, int x, int z, String name) {
        voxy.submitGeometryResult(new BuiltSection(WorldEngine.at(level, x, z), name));
    }

    @BeforeEach
    void begin() {
        VoxyHold.began(voxy);
        VoxyHold.hold(SQUARE);
    }

    @AfterEach
    void end() {
        VoxyHold.ended(voxy);
    }

    @Test
    void newBlocksWaitForTheFrontSectionBySection() {
        mesh(0, 0, 0, "near bare");
        mesh(0, 15, 0, "far bare");
        VoxyHold.second(SQUARE);
        mesh(0, 0, 0, "near whole");
        mesh(0, 15, 0, "far whole");
        mesh(4, 0, 0, "coarse whole");
        assertEquals(List.of(), voxy.shown);

        VoxyHold.blow(SQUARE, null, Runnable::run);
        assertEquals(List.of("far bare", "near bare"), voxy.shown.stream().sorted().toList());
        assertFalse(VoxyHold.holds(SQUARE), "the square has changed: its pieces are seen");

        voxy.shown.clear();
        // the front goes along x: so many chunks are behind it
        int[] front = {1};
        VoxyHold.Passed by = (x, z, chunks) -> x + chunks <= front[0];
        assertFalse(VoxyHold.pass(SQUARE, by, null, Runnable::run));
        assertEquals(List.of(), voxy.shown);
        front[0] = 2;
        assertFalse(VoxyHold.pass(SQUARE, by, null, Runnable::run));
        assertEquals(List.of("near whole"), voxy.shown);
        front[0] = 31;
        assertFalse(VoxyHold.pass(SQUARE, by, null, Runnable::run));
        assertEquals(List.of("near whole"), voxy.shown);
        front[0] = 32;
        assertTrue(VoxyHold.pass(SQUARE, by, null, Runnable::run));
        assertEquals(List.of("coarse whole", "far whole", "near whole"), voxy.shown.stream().sorted().toList());
        mesh(0, 0, 0, "later");
        assertEquals("later", voxy.shown.getLast(), "the square is held no more");
    }

    @Test
    void squareWithOnePictureIsLetGoWithTheBlow() {
        mesh(0, 0, 0, "ruins");
        VoxyHold.blow(SQUARE, null, Runnable::run);
        mesh(0, 1, 0, "next");
        assertEquals(List.of("ruins", "next"), voxy.shown);
        assertTrue(VoxyHold.pass(SQUARE, (x, z, chunks) -> false, null, Runnable::run));
    }

    @Test
    void newerMeshOfOnePictureFreesTheOlder() {
        BuiltSection old = new BuiltSection(WorldEngine.at(0, 0, 0), "old");
        voxy.submitGeometryResult(old);
        mesh(0, 0, 0, "bare");
        VoxyHold.second(SQUARE);
        mesh(0, 0, 0, "whole");
        assertEquals(1, old.freed);
        VoxyHold.release(SQUARE, null, Runnable::run);
        assertEquals(List.of("bare", "whole"), voxy.shown, "a strike called off: the newest is shown last");
    }

    @Test
    void anotherStrikeTakesOverWhatTheFirstLeft() {
        mesh(0, 0, 0, "bare");
        VoxyHold.second(SQUARE);
        mesh(0, 0, 0, "whole");
        VoxyHold.blow(SQUARE, null, Runnable::run);
        VoxyHold.hold(SQUARE);
        assertTrue(VoxyHold.holds(SQUARE));
        VoxyHold.blow(SQUARE, null, Runnable::run);
        assertEquals(List.of("bare", "whole"), voxy.shown);
    }

    /** A chunk that comes late, for the player has moved, is seen with the first picture, and a recording is told so: neither while it waits nor only when the front has passed. */
    @Test
    void aLateChunkIsToldOfAsItIsSeen() {
        mesh(0, 2, 0, "bare");
        VoxyHold.second(SQUARE);
        int usual = VoxyHold.picture(4, 0), before = VoxyHold.picture(1, 0);
        VoxyHold.late(1, 0);
        int late = VoxyHold.picture(1, 0);
        mesh(0, 0, 0, "late");
        mesh(0, 2, 0, "whole");
        assertEquals(List.of(), voxy.shown);
        assertTrue(VoxyHold.hides(1, 0, late) && VoxyHold.hides(1, 0, before) && VoxyHold.hides(4, 0, usual));

        VoxyHold.blow(SQUARE, null, Runnable::run);
        assertEquals(List.of("bare", "late"), voxy.shown.stream().sorted().toList());
        assertFalse(VoxyHold.hides(1, 0, late) || VoxyHold.hides(1, 0, before), "it is on the screen");
        assertTrue(VoxyHold.hides(4, 0, usual), "its whole ruins wait for the front");
        mesh(0, 0, 0, "later");
        assertEquals("later", voxy.shown.getLast());
        assertFalse(VoxyHold.hides(1, 0, VoxyHold.picture(1, 0)));
    }
}
