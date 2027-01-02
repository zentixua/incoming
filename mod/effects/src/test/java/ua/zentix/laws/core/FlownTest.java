package ua.zentix.laws.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.destruction.run.Collapse;
import ua.zentix.destruction.run.Physics;
import ua.zentix.laws.plain.PlainFacts;

/** What the engine lets go and today's pieces fly, joined as in the game ({@link Flown}). */
class FlownTest {
    @BeforeAll
    static void physics() {
        assertTrue(Physics.load(Path.of(System.getProperty("jolt"))), () -> "" + Physics.why());
    }

    /** Six charges in three seconds in and between two houses: no part of them is without a way to the ground for more than two ticks, and when all is at rest nothing is. */
    @ParameterizedTest
    @ValueSource(longs = {12, 16, 24})
    void nothingHangsInARaid(long seed) {
        Flown f = new Flown(Fell.scene("huts", seed), seed, 0);
        try {
            while (!f.over()) {
                assertTrue(f.g.engine.world() < 600, () -> "no end: " + f.run.waits() + f.waits());
                f.tick();
                do { while (f.g.engine.work()) { } } while (f.g.serve());
                f.looks();
            }
            assertTrue(f.hung <= 2, "hung for " + f.hung + " ticks");
            assertEquals(Map.of(), f.hanging());
            assertTrue(f.g.history.keySet().stream().filter(k -> k.endsWith("TAKE")).count() > 100, "something has fallen");
        } finally {
            f.free();
        }
    }

    /**
     * Five storeys of brick and concrete over a storey that has gone but for one wall: they move in the first tick, and do not come down in one piece nor stand on loose bricks, but break where they are caught.
     */
    @Test
    void storeysThatAreCaughtOnOneSideBreak() {
        PlainFacts facts = new PlainFacts();
        Scene s = new Scene("storeys");
        Fell.flats(s, 0, 0, 17, 13, 6);
        Cells all = (x, y, z) -> y < 0 ? facts.stuff(PlainFacts.SOIL) : facts.stuff((int) (s.blocks.getOrDefault(At.of(x, y, z), 0L) & 0xFFFF));
        // of the lowest storey a wall is left
        Collapse run = new Collapse((x, y, z) -> y < 3 && y >= 0 && x > 1 ? Stuff.AIR : all.at(x, y, z), 8, 0, 6, 48, 3000, 1);
        run.falls = false;
        run.guests = true;
        try {
            IntArrayList falls = new IntArrayList();
            for (long at : s.blocks.keySet().stream().sorted().toList()) if (At.y(at) >= 3 && all.at(At.x(at), At.y(at), At.z(at)).form() != Stuff.Form.VOID) falls.add(run.guest(At.x(at), At.y(at), At.z(at), all.at(At.x(at), At.y(at), At.z(at))));
            run.falls(falls.toIntArray());
            int whole = Flown.sizes(run).getFirst();
            float high = run.pieces.getFirst().at.y;
            assertTrue(whole > 1500, "one piece of " + whole);
            for (int k = 0; k < 9; k++) run.step();
            assertTrue(run.pieces.stream().max(java.util.Comparator.comparingInt(ua.zentix.destruction.run.Piece::size)).orElseThrow().at.y < high - .1, "it falls at once");
            int ticks = 3, half = 0;
            for (; ticks < 400 && !run.pieces.isEmpty(); ticks++) {
                run.taken();
                for (int k = 0; k < 3; k++) run.step();
                if (half == 0 && (run.pieces.isEmpty() || Flown.sizes(run).getFirst() < whole / 2)) half = ticks;
            }
            assertTrue(half > 10 && half < 80, "half of it in one piece for " + half + " ticks");
            assertTrue(run.pieces.isEmpty(), () -> "still in the air: " + Flown.sizes(run));
        } finally {
            run.free();
        }
    }
}
