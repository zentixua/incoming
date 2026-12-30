package ua.zentix.incoming.work;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What stays back while the server's thread waits for a chunk, and that all of it goes on afterwards. */
class GiveWayTest {
    private final List<String> run = new ArrayList<>();
    private final GiveWay way = new GiveWay();

    /** True: the step waits, and is told of in {@link #run} once it may go on. */
    private boolean holds(long chunk, String name) {
        CompletableFuture<Void> over = way.hold(chunk);
        if (over != null) over.thenRun(() -> run.add(name));
        return over != null;
    }

    @Test
    void nothingIsHeldWhenNobodyWaits() {
        assertFalse(holds(1, "a"));
        assertFalse(way.waiting());
    }

    @Test
    void onlyTheAwaitedChunkGoesOn() {
        way.begin(7);
        assertTrue(way.waiting());
        assertFalse(holds(7, "awaited"));
        assertTrue(holds(1, "a"));
        assertTrue(holds(2, "b"));
        assertEquals(List.of(), run);
        way.end();
        assertEquals(List.of("a", "b"), run, "in the order they came");
        assertFalse(way.waiting());
        assertFalse(holds(1, "a"));
    }

    /** A wait runs the world's own tasks, and one of them may ask for a chunk held back by the first wait: without its release the server would stand for ever. */
    @Test
    void aWaitInsideAWaitReleasesItsOwnChunk() {
        way.begin(7);
        assertTrue(holds(1, "a"));
        assertTrue(holds(2, "b"));
        way.begin(1);
        assertEquals(List.of("a"), run);
        assertFalse(holds(1, "a"));
        assertFalse(holds(7, "outer"), "the outer wait's chunk still goes on");
        way.end();
        assertTrue(way.waiting());
        assertEquals(List.of("a"), run, "the outer wait goes on");
        assertTrue(holds(3, "c"));
        way.end();
        assertEquals(List.of("a", "b", "c"), run);
    }

    /** Two waits for one chunk: the inner end leaves the outer one its chunk. */
    @Test
    void theSameChunkTwice() {
        way.begin(7);
        way.begin(7);
        way.end();
        assertFalse(holds(7, "awaited"));
        assertTrue(holds(1, "a"));
        way.end();
        assertEquals(List.of("a"), run);
    }

    /** A step ends on another thread just as the wait does: it is either held and then run, or never held. None is lost. */
    @Test
    void noneIsLostAtTheEndOfAWait() throws InterruptedException {
        List<Integer> done = java.util.Collections.synchronizedList(new ArrayList<>());
        int all = 200_000;
        Thread steps = new Thread(() -> {
            for (int i = 0; i < all; i++) {
                int step = i;
                CompletableFuture<Void> over = way.hold(i + 10L);
                if (over == null) done.add(i);
                else over.thenRun(() -> done.add(step));
            }
        });
        steps.start();
        while (steps.isAlive()) {
            way.begin(1);
            way.end();
        }
        steps.join();
        assertEquals(all, done.size());
    }
}
