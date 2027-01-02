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

        final List<WorldSection> told = new ArrayList<>();

        void submitChildChange(WorldSection section) {
            if (!VoxyHold.keepsChildren(this, section)) told.add(section);
        }
    }

    private static final long SQUARE = VoxyHold.square(0, 0);
    private final Manager voxy = new Manager();
    private int number;

    private void mesh(int level, int x, int z, String name) {
        voxy.submitGeometryResult(new BuiltSection(WorldEngine.at(level, x, z), name));
    }

    @BeforeEach
    void begin() {
        VoxyHold.began(voxy);
        number = VoxyHold.hold(SQUARE, null, Runnable::run);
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

        VoxyHold.blow(SQUARE, number, null, Runnable::run);
        assertEquals(List.of("far bare", "near bare"), voxy.shown.stream().sorted().toList());
        assertFalse(VoxyHold.holds(SQUARE, number), "the square has changed: its pieces are seen");

        voxy.shown.clear();
        // the front goes along x: so many chunks are behind it
        int[] front = {1};
        VoxyHold.Passed by = (x, z, chunks) -> x + chunks <= front[0];
        assertFalse(VoxyHold.pass(SQUARE, number, by, null, Runnable::run));
        assertEquals(List.of(), voxy.shown);
        front[0] = 2;
        assertFalse(VoxyHold.pass(SQUARE, number, by, null, Runnable::run));
        assertEquals(List.of("near whole"), voxy.shown);
        front[0] = 31;
        assertFalse(VoxyHold.pass(SQUARE, number, by, null, Runnable::run));
        assertEquals(List.of("near whole"), voxy.shown);
        front[0] = 32;
        assertTrue(VoxyHold.pass(SQUARE, number, by, null, Runnable::run));
        assertEquals(List.of("coarse whole", "far whole", "near whole"), voxy.shown.stream().sorted().toList());
        mesh(0, 0, 0, "later");
        assertEquals("later", voxy.shown.getLast(), "the square is held no more");
    }

    @Test
    void squareWithOnePictureIsLetGoWithTheBlow() {
        mesh(0, 0, 0, "ruins");
        VoxyHold.blow(SQUARE, number, null, Runnable::run);
        mesh(0, 1, 0, "next");
        assertEquals(List.of("ruins", "next"), voxy.shown);
        assertTrue(VoxyHold.pass(SQUARE, number, (x, z, chunks) -> false, null, Runnable::run));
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
        VoxyHold.blow(SQUARE, number, null, Runnable::run);
        number = VoxyHold.hold(SQUARE, null, Runnable::run);
        assertTrue(VoxyHold.holds(SQUARE, number));
        VoxyHold.blow(SQUARE, number, null, Runnable::run);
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

        VoxyHold.blow(SQUARE, number, null, Runnable::run);
        assertEquals(List.of("bare", "late"), voxy.shown.stream().sorted().toList());
        assertFalse(VoxyHold.hides(1, 0, late) || VoxyHold.hides(1, 0, before), "it is on the screen");
        assertTrue(VoxyHold.hides(4, 0, usual), "its whole ruins wait for the front");
        mesh(0, 0, 0, "later");
        assertEquals("later", voxy.shown.getLast());
        assertFalse(VoxyHold.hides(1, 0, VoxyHold.picture(1, 0)));
    }

    /** The front crosses a square for a second and more: a section waits for the first house of its own, not for that of the square, and the whole ruins behind it for the front. */
    @Test
    void sectionsGoAtTheirOwnTime() {
        mesh(0, 0, 0, "near bare");
        mesh(0, 15, 0, "far bare");
        mesh(4, 0, 0, "coarse bare");
        VoxyHold.second(SQUARE);
        mesh(0, 0, 0, "near whole");
        mesh(0, 15, 0, "far whole");
        FirstFalls falls = new FirstFalls();
        falls.add(1, 0, 1);
        falls.add(31, 1, 2);
        double[] now = {1};
        VoxyHold.Passed breaks = (x, z, chunks) -> falls.first(Integer.numberOfTrailingZeros(chunks) - 1, x, z) <= now[0];

        VoxyHold.blow(SQUARE, number, breaks, breaks, null, Runnable::run);
        assertEquals(List.of("coarse bare", "near bare"), voxy.shown.stream().sorted().toList());
        assertTrue(VoxyHold.holds(SQUARE, number), "the rest still waits");
        assertFalse(VoxyHold.hides(0, 0, 1));
        assertTrue(VoxyHold.hides(30, 0, 1));

        voxy.shown.clear();
        assertFalse(VoxyHold.pass(SQUARE, number, (x, z, chunks) -> x + chunks <= 2, null, Runnable::run));
        assertEquals(List.of("near whole"), voxy.shown, "a part the front has passed does not wait for the others");

        voxy.shown.clear();
        now[0] = 2;
        VoxyHold.blow(SQUARE, number, breaks, breaks, null, Runnable::run);
        VoxyHold.blow(SQUARE, number, null, Runnable::run);
        assertEquals(List.of("far bare"), voxy.shown);
        assertFalse(VoxyHold.holds(SQUARE, number));
        assertTrue(VoxyHold.pass(SQUARE, number, (x, z, chunks) -> true, null, Runnable::run));
        assertEquals(List.of("far bare", "far whole"), voxy.shown);
    }

    /** With one picture, a mesh that is ready only after its section has changed is not kept back. */
    @Test
    void aMeshAfterItsSectionGoesAtOnce() {
        VoxyHold.blow(SQUARE, number, (x, z, chunks) -> x == 0, (x, z, chunks) -> x == 0, null, Runnable::run);
        mesh(0, 0, 0, "here");
        mesh(0, 15, 0, "there");
        assertEquals(List.of("here"), voxy.shown);
        assertFalse(VoxyHold.pass(SQUARE, number, (x, z, chunks) -> false, null, Runnable::run), "a part of it still waits");
        VoxyHold.blow(SQUARE, number, null, Runnable::run);
        assertEquals(List.of("here", "there"), voxy.shown);
    }

    /** Another strike over a square half changed: nothing that was ready is lost. */
    @Test
    void anotherStrikeOverASquareHalfChanged() {
        int first = number;
        mesh(0, 0, 0, "near");
        mesh(0, 15, 0, "far");
        VoxyHold.blow(SQUARE, number, (x, z, chunks) -> x == 0, (x, z, chunks) -> x == 0, null, Runnable::run);
        number = VoxyHold.hold(SQUARE, null, Runnable::run);
        assertEquals(List.of("near", "far"), voxy.shown);
        mesh(0, 15, 0, "next");
        // the first one's wave goes on
        assertFalse(VoxyHold.holds(SQUARE, first));
        VoxyHold.blow(SQUARE, first, (x, z, chunks) -> true, (x, z, chunks) -> true, null, Runnable::run);
        VoxyHold.blow(SQUARE, first, null, Runnable::run);
        assertTrue(VoxyHold.pass(SQUARE, first, (x, z, chunks) -> true, null, Runnable::run), "the first has nothing more to do here");
        assertEquals(List.of("near", "far"), voxy.shown, "the second strike keeps its own back");
        VoxyHold.blow(SQUARE, number, null, Runnable::run);
        assertEquals(List.of("near", "far", "next"), voxy.shown);
    }

    @Test
    void firstFallsByLevel() {
        FirstFalls falls = new FirstFalls();
        falls.add(-31, -1, 3);
        falls.add(-29, -1, 2);
        assertEquals(3, falls.first(0, -32, -2));
        assertEquals(Double.POSITIVE_INFINITY, falls.first(0, -32, -32));
        assertEquals(2, falls.first(1, -32, -4));
        assertEquals(2, falls.first(4, -32, -32));
        assertEquals(3, falls.last());
    }

    /** A section that lost an eighth loses all under it, a tower's top too: it is told only when its last house has changed. */
    @Test
    void aLostEighthWaitsForTheLastHouse() {
        voxy.submitChildChange(new WorldSection(null, WorldEngine.at(1, 0, 0)));
        assertEquals(List.of(), voxy.told);
        VoxyHold.blow(SQUARE, number, (x, z, chunks) -> true, (x, z, chunks) -> false, null, Runnable::run);
        voxy.submitChildChange(new WorldSection(null, WorldEngine.at(1, 0, 0)));
        assertEquals(List.of(), voxy.told, "the first house has changed, a tower beside it has not");
        VoxyHold.blow(SQUARE, number, (x, z, chunks) -> true, (x, z, chunks) -> true, null, Runnable::run);
        voxy.submitChildChange(new WorldSection(null, WorldEngine.at(1, 0, 0)));
        assertEquals(1, voxy.told.size());
    }

    @Test
    void firstAndLastOfASection() {
        FirstFalls falls = new FirstFalls();
        falls.add(0, 0, 1);
        falls.add(3, 0, 2);
        assertEquals(1, falls.first(1, 0, 0));
        assertEquals(2, falls.last(1, 0, 0));
        assertEquals(1, falls.last(0, 0, 0));
        assertEquals(Double.POSITIVE_INFINITY, falls.last(0, 8, 8));
    }
}
