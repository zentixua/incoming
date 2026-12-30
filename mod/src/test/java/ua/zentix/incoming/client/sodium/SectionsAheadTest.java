package ua.zentix.incoming.client.sodium;

import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.executor.ChunkJobResult;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.BurntAhead;
import ua.zentix.incoming.client.RuinsAhead;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** A finished section holds memory outside the heap: each one is freed once, whenever its task ends. */
class SectionsAheadTest {
    private static final class Output extends ChunkBuildOutput {
        int freed;

        Output() {
            super(null, 0, null, null, Map.of());
        }

        @Override
        public void destroy() {
            freed++;
        }
    }

    @Test
    void sectionFinishedWhileTheRendererEndsIsFreed() {
        SectionsAhead store = new SectionsAhead();
        Output early = new Output(), late = new Output();
        var first = store.start(null);
        var second = store.start(null);
        first.accept(ChunkJobResult.successfully(early));
        // Sodium waits here for its threads, each ending the task it has
        store.end(() -> second.accept(ChunkJobResult.successfully(late)));
        assertEquals(1, early.freed);
        assertEquals(1, late.freed);
    }

    @Test
    void sectionFinishedAfterADropIsFreedByTheNextFrame() {
        SectionsAhead store = new SectionsAhead();
        Output late = new Output();
        var task = store.start(null);
        store.drop();
        task.accept(ChunkJobResult.successfully(late));
        store.collect();
        assertEquals(1, late.freed);
    }

    /** Built again with the flash's marks while the first build still runs: the clean one ends last and must not win. */
    @Test
    void buildBegunLaterIsKeptWhicheverEndsFirst() {
        SectionsAhead store = new SectionsAhead();
        Output clean = new Output(), marked = new Output(), bare = new Output();
        store.keep(5, marked, new RuinsAhead.Source(null, 0, 0, false, ua.zentix.incoming.nuclear.flash.FlashMarks.EMPTY, 2));
        store.keep(5, clean, new RuinsAhead.Source(null, 0, 0, false, null, 1));
        store.keep(5, bare, new RuinsAhead.Source(null, 0, 0, true, null, 3));
        assertEquals(1, clean.freed);
        assertEquals(0, marked.freed + bare.freed);
        store.forget(5);
        assertEquals(1, marked.freed);
        assertEquals(1, bare.freed);
    }

    /** The burnt land waits beside the ruins of the same section: one going out of date is no reason to build the other again. */
    @Test
    void burntLandAndRuinsAreKeptApart() {
        SectionsAhead store = new SectionsAhead();
        Output burnt = new Output(), again = new Output(), ruins = new Output();
        store.keep(5, burnt, new BurntAhead.Source(5, 0, 1));
        store.keep(5, ruins, new RuinsAhead.Source(null, 0, 0, false, null, 2));
        store.keep(5, again, new BurntAhead.Source(5, 0, 3));
        assertEquals(1, burnt.freed);
        store.forget(5);
        assertEquals(1, ruins.freed);
        assertEquals(0, again.freed);
        assertEquals(true, store.holdsBurnt(5));
        store.forgetBurnt(5);
        assertEquals(1, again.freed);
    }
}
