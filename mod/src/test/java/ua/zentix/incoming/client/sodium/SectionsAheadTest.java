package ua.zentix.incoming.client.sodium;

import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildOutput;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.executor.ChunkJobResult;
import org.junit.jupiter.api.Test;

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
}
