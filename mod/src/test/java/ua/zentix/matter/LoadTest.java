package ua.zentix.matter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A window that was hidden for eight seconds came back with 3256 ms of the card in one frame, and the game stood until the server let the player go. */
class LoadTest {
    private static final long MS = 1_000_000;

    /** A card that does its work in order: a clock, and the time at which all it was given is done. */
    private static final class Slow implements Load.Card {
        long now = 1, free; int marks;
        void give(double ms) { free = Math.max(free, now) + (long) (ms * MS); }
        @Override public long mark() { marks++; return Math.max(free, now); }
        @Override public boolean done(long mark, long ns) { if (mark <= now) return true; now += Math.min(ns, mark - now); return mark <= now; }
        @Override public void drop(long mark) { marks--; }
    }

    /** Most of the card's time that one frame of up to {@code steps} steps holds, ms, when the card has just become so slow that each takes {@code ms}. */
    private static double worst(int steps, double ms) {
        Slow card = new Slow(); Load load = new Load(card, () -> card.now); double worst = 0;
        for (int frame = 0; frame < 20; frame++) {
            double given = 0; double each = frame < 10 ? 5 : ms;
            if (load.takes(true, 1 / 60.)) { long began = card.now; for (int k = 0; k < steps; k++) { card.give(each); given += each; if (!load.more(began)) break; } load.sent(); }
            worst = Math.max(worst, given); card.now += 16 * MS;
        }
        load.close(); assertEquals(0, card.marks, "marks left on the card"); return worst;
    }

    /** Ten steps of a joiner's past, thirty strides of a gap: whatever the card did a moment ago, a frame holds what it does in {@link Load#FULL} and one step. */
    @Test
    void noFrameHoldsMoreThanTheCardDoes() {
        for (int steps : new int[]{3, 6, 10, 30}) for (double ms : new double[]{5, 30, 110, 330}) assertTrue(worst(steps, ms) <= Load.FULL + ms, steps + " steps of " + ms + " ms: " + worst(steps, ms));
        assertTrue(worst(10, 5) >= 50, "a quick card takes them all");
    }

    /** Where no frame is drawn nothing waits for the card: rounds sent on top of each other were all to be done before the first frame drawn. */
    @Test
    void hiddenRoundsDoNotPileUp() {
        Slow card = new Slow(); Load load = new Load(card, () -> card.now); long most = 0;
        for (int round = 0; round < 40; round++) { if (load.takes(false, 1 / 60.)) { card.give(900); load.sent(); } most = Math.max(most, card.free - card.now); card.now += 250 * MS; }
        assertTrue(most <= 900 * MS, most / MS + " ms wait for the first frame");
    }

    /** Frames that queue behind each other in a slow game are no stall; one that is not done after a quarter of a second is. */
    @Test
    void aStalledCardGetsNoMore() {
        Slow card = new Slow(); Load load = new Load(card, () -> card.now); card.give(3000); load.sent();
        card.now += 200 * MS; assertTrue(load.takes(true, 1 / 60.)); assertFalse(load.takes(false, 1 / 60.)); card.now += 100 * MS; assertFalse(load.takes(true, 1 / 60.)); assertTrue(load.takes(true, .15), "three frames of a game at 6 a second"); card.now += 2700 * MS; assertTrue(load.takes(true, 1 / 60.)); assertEquals(0, card.marks);
    }

    /** After a stall the matter comes back once the game runs smoothly for long, later after the second, never after the third. */
    @Test
    void itComesBackWhenTheGameIsCalm() {
        MatterDraw.Rest first = MatterDraw.Rest.after(null); long now = 1;
        for (int i = 0; i < 1000; i++) assertFalse(first.over(now += 240 * MS), "a game of four frames a second is not calm");
        for (int i = 1; i < MatterDraw.Rest.CALM; i++) assertFalse(first.over(now += 10 * MS)); assertTrue(first.over(now += 10 * MS)); assertFalse(first.over(now += 10 * MS), "told once");
        MatterDraw.Rest second = MatterDraw.Rest.after(first); long from = now; while (!second.over(now += 10 * MS)) ; assertEquals(120, (now - from) / 1e9, 1);
        assertNull(MatterDraw.Rest.after(second));
    }

    /** What comes back is watched as at first, from the floor on. */
    @Test
    void theWatchGoesOnFromTheFloor() {
        GpuWatch w = new GpuWatch("NVIDIA GeForce RTX 4060 Laptop GPU/PCIe/SSE2"); assertEquals(GpuWatch.State.OFF, w.sample(3256)); w.back(); assertEquals(GpuWatch.State.FLOOR, w.state());
        for (int i = 1; i < 2 * GpuWatch.CALM; i++) assertNull(w.sample(8)); assertEquals(GpuWatch.State.WATCHING, w.sample(8)); assertEquals(GpuWatch.State.OFF, w.sample(1500));
    }
}
