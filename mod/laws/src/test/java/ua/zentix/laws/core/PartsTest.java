package ua.zentix.laws.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** In which order dear questions are worked. */
class PartsTest {
    private final Parts line = new Parts();
    private final List<String> done = new ArrayList<>();

    private void ask(int chunk, double weight, String name) {
        line.add(new Step(null, 1, Set.of(At.chunk(chunk, 0)), List.of()), List.<Runnable>of(() -> done.add(name)), new double[]{weight}, () -> null);
    }

    /** Takes them by so many workers, each of whom ends when all have one. */
    private List<String> order(int workers) {
        for (boolean any = true; any; ) {
            List<Parts.Part> busy = new ArrayList<>();
            for (Parts.Part p; busy.size() < workers && (p = line.next()) != null; ) { p.run.run(); busy.add(p); }
            for (Parts.Part p : busy) line.done(p);
            any = !busy.isEmpty();
        }
        assertNull(line.next());
        return done;
    }

    /** A group of houses far off, a question of twelve seconds, took one of two workers from the houses a player stood before. */
    @Test
    void whoLooksOnIsAnsweredBeforeAnyLongQuestionFurtherOff() {
        line.eyes = new int[]{8, 8};
        ask(40, 12_000, "far and long");
        ask(6, 9_000, "in sight");
        for (int k = 0; k < 4; k++) ask(k, 200 + k, "near " + k);
        assertEquals(List.of("in sight", "far and long"), order(2).subList(4, 6));
    }

    @Test
    void amongTheNearTheLongestIsNotLeftToTheEnd() {
        line.eyes = new int[]{8, 8};
        ask(0, 100, "short");
        ask(1, 5_000, "long");
        ask(2, 110, "short too");
        // the first worker cannot know yet that there will be another
        assertEquals(1, order(2).indexOf("long"));
    }
}
