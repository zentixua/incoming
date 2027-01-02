package ua.zentix.destruction.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.SectionPos;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** A piece and its hole are drawn in one frame: what falls stands until the sections it left are drawn without it. */
class DrawnTest {
    private static final float FRAME = 1 / 60f;

    /** A renderer whose builds end when the test says so. */
    private static final class Slow implements Drawn.Sections {
        final Map<Long, int[]> sections = new HashMap<>();

        int[] of(long s) {
            return sections.computeIfAbsent(s, k -> new int[]{7, 7});
        }

        @Override
        public int asked(long s, int looks) {
            return of(s)[0];
        }

        @Override
        public int begun(long s) {
            return of(s)[0];
        }

        @Override
        public int shown(long s) {
            return of(s)[1];
        }
    }

    private final Slow renderer = new Slow();
    private long nanos = 5_000_000_000L;
    private final Clock clock = new Clock(() -> nanos);
    private final Drawn drawn = new Drawn(renderer, clock);

    @AfterEach
    void over() {
        drawn.clear();
    }

    private void frame() {
        drawn.look();
        next(FRAME);
    }

    private void next(float s) {
        nanos += (long) (s * 1e9);
        clock.frame(false);
        drawn.go();
    }

    @Test
    void whatFallsStandsUntilItsSectionIsDrawnAnew() {
        renderer.of(1)[0] = Drawn.WAITS;
        Drawn.Hold h = drawn.changed(1);
        for (int i = 0; i < 4; i++) {
            frame();
            assertEquals(0, h.share(), "the old wall is drawn, no build has begun");
        }
        renderer.of(1)[0] = 8;
        for (int i = 0; i < 4; i++) {
            frame();
            assertEquals(0, h.share(), "the build is not on the card");
        }
        renderer.of(1)[1] = 8;
        drawn.look();
        assertFalse(h.stands());
        assertTrue(h.share() < .01f, "it goes from where it stood, without a jump");
        float last = 0;
        for (int i = 0; i < 9; i++) {
            next(FRAME);
            assertTrue(h.share() >= last && h.share() - last < .25f, "steps of " + (h.share() - last));
            last = h.share();
        }
        assertEquals(1, last, 1e-4f, "as long on the way as it waited");
        assertFalse(drawn.busy());
    }

    /** At an ordinary frame rate the wait is a frame or two: nothing is late by more than that. */
    @Test
    void aShortWaitAddsNothing() {
        renderer.of(1)[0] = 8;
        Drawn.Hold h = drawn.changed(1);
        frame();
        renderer.of(1)[1] = 8;
        drawn.look();
        assertEquals(1, h.share());
    }

    /** A build that had begun before the blocks went still has them. */
    @Test
    void anOlderBuildDoesNotCount() {
        renderer.of(1)[0] = Drawn.WAITS;
        Drawn.Hold h = drawn.changed(1);
        frame();
        renderer.of(1)[1] = 8;
        frame();
        assertTrue(h.stands());
        renderer.of(1)[0] = 9;
        frame();
        assertTrue(h.stands());
        renderer.of(1)[1] = 9;
        frame();
        assertFalse(h.stands());
    }

    /** The game calls a build off when the section changes again: it begins, and the picture stays the old one. */
    @Test
    void aBuildCalledOffIsNotDrawn() {
        GameSections.Builds b = new GameSections.Builds();
        Object old = new Object(), third = new Object(), fourth = new Object();
        b.begins(old);
        assertEquals(0, b.shown(old));
        b.begins(old);
        b.begins(old);
        assertEquals(0, b.shown(old), "two were called off, the old wall is still there");
        assertEquals(3, b.shown(third));
        b.begins(third);
        assertEquals(3, b.shown(third));
        b.begins(third);
        assertEquals(3, b.shown(third), "the fourth was called off");
        assertEquals(5, b.shown(fourth));
    }

    /** Blocks that go tick after tick: each waits for a build after its own going, not for the last of all. */
    @Test
    void laterChangesDoNotHoldEarlierOnes() {
        renderer.of(1)[0] = 8;
        Drawn.Hold first = drawn.changed(1);
        assertEquals(first, drawn.changed(1), "one frame, one change");
        frame();
        renderer.of(1)[0] = Drawn.WAITS;
        Drawn.Hold second = drawn.changed(1);
        renderer.of(1)[1] = 8;
        frame();
        assertFalse(first.stands());
        assertTrue(second.stands());
    }

    /** Two halves of one tower over two sections: neither starts before the other. */
    @Test
    void whatLetsGoTogetherGoesTogether() {
        renderer.of(1)[0] = 8;
        renderer.of(2)[0] = 8;
        Drawn.Together t = drawn.changed(LongSet.of(1, 2));
        frame();
        renderer.of(1)[1] = 8;
        for (int i = 0; i < 5; i++) frame();
        assertEquals(0, t.share(), "one half has its hole, the other not yet");
        renderer.of(2)[1] = 8;
        frame();
        assertTrue(t.share() > 0);
        for (int i = 0; i < 7; i++) frame();
        assertEquals(1, t.share());
    }

    /** A tower lets go: until its pieces can be drawn its sections are not built, whoever asks, or the wall would be gone before them. Who asked is not forgotten. */
    @Test
    void aWallThatIsNotReadyToGoStaysOnTheScreen() {
        renderer.of(1);
        renderer.of(2);
        Drawn.Together t = drawn.later(LongSet.of(SectionPos.asLong(1, 2, 3), SectionPos.asLong(1, 3, 3)));
        for (int i = 0; i < 4; i++) {
            assertTrue(Drawn.held(1, 2, 3), "a torch beside it went out");
            frame();
            assertEquals(0, t.share());
        }
        assertFalse(Drawn.held(5, 2, 3), "another's section");
        assertTrue(t.bare.isEmpty());
        assertEquals(4 * FRAME, t.waited(), 1e-4f);
        assertEquals(LongSet.of(SectionPos.asLong(1, 2, 3)), drawn.released(t), "what was asked for is built now");
        assertFalse(Drawn.held(1, 2, 3));
        drawn.begins(t, LongSet.of(SectionPos.asLong(1, 2, 3)));
        assertTrue(t.begun());
    }

    /** Two falls in one section: the first that is ready does not take the wall away from under the other. */
    @Test
    void aSectionIsHeldByAllThatLeftIt() {
        long s = SectionPos.asLong(1, 2, 3);
        Drawn.Together a = drawn.later(LongSet.of(s)), b = drawn.later(LongSet.of(s));
        assertTrue(Drawn.held(1, 2, 3));
        assertTrue(drawn.released(a).isEmpty());
        drawn.begins(a, LongSet.of(s));
        assertTrue(Drawn.held(1, 2, 3));
        assertEquals(LongSet.of(s), drawn.released(b));
    }

    /** A build that began before, or a renderer that cannot hold one back: the section is drawn without its blocks, so they are drawn by the piece. */
    @Test
    void aSectionDrawnAnewAllTheSameIsToldOf() {
        renderer.of(1)[0] = 8;
        Drawn.Together t = drawn.later(LongSet.of(1));
        renderer.of(1)[1] = 8;
        frame();
        assertTrue(t.bare.isEmpty(), "that build had them still");
        renderer.of(1)[1] = 9;
        frame();
        assertEquals(LongSet.of(1), t.bare);
    }

    @Test
    void aSectionNeverDrawnHoldsNothingForLong() {
        renderer.of(1)[0] = Drawn.WAITS;
        Drawn.Hold h = drawn.changed(1);
        for (float t = 0; t <= Drawn.Hold.MOST + FRAME; t += FRAME) frame();
        assertFalse(h.stands());
    }

    @Test
    void whatIsOutOfSightIsNotWaitedFor() {
        renderer.of(1)[0] = Drawn.NOTHING;
        Drawn.Hold h = drawn.changed(1);
        frame();
        assertFalse(h.stands());
    }

    /** On a machine with a frame and a half a second a wait of a second is a second, and the way back takes as long as the wait did: it was fifteen of each. */
    @Test
    void aWaitIsNoLongerOnASlowMachine() {
        float slow = .66f;
        renderer.of(1)[0] = Drawn.WAITS;
        Drawn.Together ready = drawn.later(LongSet.of(2));
        Drawn.Hold h = drawn.changed(1);
        drawn.look();
        next(slow);
        assertTrue(h.stands());
        drawn.look();
        next(slow);
        assertTrue(h.stands() && !ready.over(1), "one long frame more or less proves nothing");
        drawn.look();
        next(slow);
        assertEquals(3 * slow, ready.waited(), 1e-3f);
        assertTrue(ready.over(1));
        assertFalse(h.stands(), "longer than it may wait");
        assertEquals(0, h.share(), "it goes from where it stood");
        for (int i = 0; i < 3; i++) next(slow);
        assertEquals(1, h.share(), 1e-4f);
    }

    /** A frame of three seconds among quick ones: the picture had no frame to come in, so what falls stands on. */
    @Test
    void oneLongFrameIsNoWait() {
        renderer.of(1)[0] = 8;
        Drawn.Hold h = drawn.changed(1);
        frame();
        next(3);
        assertTrue(h.stands());
    }

    /** What lets go right after a long frame has not waited through it. */
    @Test
    void aLongFrameBeforeItIsNoWait() {
        renderer.of(1)[0] = 8;
        nanos += 3_000_000_000L;
        Drawn.Hold h = drawn.changed(1);
        Drawn.Together t = drawn.later(LongSet.of(2));
        clock.frame(false);
        drawn.go();
        drawn.look();
        assertTrue(h.stands());
        assertEquals(0, t.waited(), 1e-3f);
    }

    @Test
    void aPauseIsNoWait() {
        renderer.of(1)[0] = 8;
        Drawn.Hold h = drawn.changed(1);
        frame();
        for (int i = 0; i < 5; i++) {
            nanos += 1_000_000_000L;
            clock.frame(true);
            drawn.go();
        }
        frame();
        assertTrue(h.stands());
    }
}
