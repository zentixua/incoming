package ua.zentix.base.inside;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.PriorityBlockingQueue;
import org.junit.jupiter.api.Test;

class TurnsTest {
    private final Turns turns = new Turns();
    private final PriorityBlockingQueue<Runnable> line = Turns.line();
    private final List<String> done = new ArrayList<>();

    private void ask(String kind, String name) {
        line.add(turns.of(kind, () -> done.add(name)));
    }

    private void go(int n) {
        for (int i = 0; i < n; i++) line.remove().run();
    }

    /** A pile that asks for hundreds of blasts at once lets the fall beside it go on after one of them, tick after tick. */
    @Test
    void aFallWaitsForOneBlastOfAPile() {
        for (int i = 0; i < 300; i++) ask("blast", "blast");
        for (int tick = 1; tick <= 20; tick++) {
            ask("fall", "fall " + tick);
            go(2);
            assertEquals("fall " + tick, done.getLast());
        }
    }

    /** Nor do many falls keep a single blast waiting. */
    @Test
    void aBlastWaitsForOneFallOfMany() {
        for (int i = 0; i < 30; i++) ask("fall", "fall");
        go(10);
        ask("blast", "blast");
        go(2);
        assertEquals("blast", done.getLast());
    }

    /** Of one kind the first comes first, and one that asked for nothing for a while has saved nothing up. */
    @Test
    void ofOneKindTheFirstComesFirst() {
        for (int i = 0; i < 50; i++) ask("fall", "" + i);
        go(50);
        for (int i = 0; i < 50; i++) assertEquals("" + i, done.get(i));
        for (int i = 0; i < 4; i++) ask("fall", "fall");
        for (int i = 0; i < 4; i++) ask("blast", "blast");
        go(8);
        assertEquals(List.of("fall", "blast", "fall", "blast", "fall", "blast", "fall", "blast"), done.subList(50, 58));
    }
}
