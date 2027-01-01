package ua.zentix.scene.light;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.LevelLightEngine;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.GameRegistries;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** The light of a great change is not the render thread's work, and nobody meets the engine at it. */
class LightAsideTest {
    @BeforeAll
    static void bootstrap() {
        GameRegistries.start();
    }

    /** As the game's with our mixin: what it does is written down, by whom. */
    private static final class Told extends LevelLightEngine implements LightAside.Engine {
        final List<String> did = new ArrayList<>();
        final Thread render = Thread.currentThread();
        int here, aside;
        @Nullable
        LightAside now;

        Told() {
            super(source(), false, false);
        }

        private static LightChunkGetter source() {
            LightChunkGetter s = mock(LightChunkGetter.class);
            when(s.getLevel()).thenReturn(mock(BlockGetter.class));
            return s;
        }

        @Override
        public void zentix$aside(@Nullable LightAside now) {
            this.now = now;
        }

        @Override
        public boolean zentix$own() {
            return true;
        }

        @Override
        public void checkBlock(BlockPos at) {
            if (now != null && now.waits(at)) return;
            if (Thread.currentThread() == render) here++;
            else aside++;
            if (did.isEmpty() || !did.getLast().equals("look")) did.add("look");
        }

        @Override
        public int runLightUpdates() {
            if (now != null && now.waits()) return 0;
            did.add("run");
            if (Thread.currentThread() != render) assertTrue(LightAside.takes(SectionPos.asLong(4, 5, 6)));
            return 0;
        }

        @Override
        public void updateSectionStatus(SectionPos at, boolean empty) {
            if (now == null || !now.waits(() -> updateSectionStatus(at, empty))) did.add("status");
        }
    }

    private final ArrayDeque<Runnable> work = new ArrayDeque<>();
    private final Executor other = work::add;

    private void works() throws InterruptedException {
        Thread t = new Thread(work.poll());
        t.start();
        t.join();
    }

    private static LongArrayList cells(int n) {
        LongArrayList out = new LongArrayList();
        for (int i = 0; i < n; i++) out.add(BlockPos.asLong(i & 255, i >> 8 & 255, i >> 16));
        return out;
    }

    @Test
    void aTowersLightIsWorkedOutAside() throws InterruptedException {
        Told engine = new Told();
        List<LongSet> lit = new ArrayList<>();
        LightAside.changed(engine, cells(167_000), lit::add, other);
        assertEquals(0, engine.here, "blocks the render thread looked at");
        // what the game wants of the engine meanwhile: frames, a torch, a chunk's section, another torch
        for (int i = 0; i < 5; i++) engine.runLightUpdates();
        engine.checkBlock(BlockPos.ZERO);
        engine.updateSectionStatus(SectionPos.of(0, 0, 0), true);
        engine.checkBlock(BlockPos.ZERO);
        engine.runLightUpdates();
        assertTrue(engine.did.isEmpty(), "nobody touches it now: " + engine.did);
        LightAside.frame();
        assertTrue(lit.isEmpty(), "not done yet");
        works();
        assertEquals(167_000, engine.aside);
        assertTrue(lit.isEmpty(), "it is told of on the render thread");
        LightAside.frame();
        assertEquals(List.of(LongSet.of(SectionPos.asLong(4, 5, 6))), lit);
        assertEquals(List.of("look", "run", "run", "look", "status", "look", "run"), engine.did, "all of it, in its order, the frames' runs as one");
        assertEquals(2, engine.here);
        assertFalse(LightAside.takes(0), "the game's own way again");
    }

    /** A second one while the first is at work waits for it, and is not done in a frame either. */
    @Test
    void twoTowers() throws InterruptedException {
        Told engine = new Told();
        List<Integer> lit = new ArrayList<>();
        LightAside.changed(engine, cells(20_000), m -> lit.add(1), other);
        LightAside.changed(engine, cells(30_000), m -> lit.add(2), other);
        engine.checkBlock(BlockPos.ZERO);
        works();
        LightAside.frame();
        assertEquals(List.of(1), lit);
        works();
        LightAside.frame();
        assertEquals(List.of(1, 2), lit);
        assertEquals(50_000, engine.aside);
        assertEquals(1, engine.here);
    }

    @Test
    void aFewBlocksAreLitWithinTheFrame() {
        Told engine = new Told();
        List<LongSet> lit = new ArrayList<>();
        LightAside.changed(engine, cells(LightAside.FEW), lit::add, other);
        assertEquals(LightAside.FEW, engine.here);
        assertEquals(1, lit.size());
        assertTrue(work.isEmpty());
    }
}
