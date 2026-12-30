package ua.zentix.incoming.client.fx.layer;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The layer's quads go to the card in their order, each once, a smoke tube only to the program that knows tubes, and the other one is taken only where it is worth it. */
class LayerProgramsTest {
    @Test
    void everyQuadIsDrawnOnceInOrderByAProgramThatKnowsIt() {
        Random random = new Random(7);
        for (int frame = 0; frame < 20_000; frame++) {
            int n = random.nextInt(14), worth = 1 + random.nextInt(12), from = n == 0 ? 0 : random.nextInt(n), to = from + random.nextInt(n - from + 1);
            double share = random.nextDouble();
            boolean[] tube = new boolean[n];
            int[] area = new int[n];
            for (int k = 0; k < n; k++) { tube[k] = random.nextDouble() < share; area[k] = random.nextInt(6); }
            int[] at = {from};
            int[] was = {-1};
            LayerPrograms.runs(from, to, k -> tube[k], k -> area[k], worth, (tubes, a, b) -> {
                assertEquals(at[0], a);
                assertTrue(b > a);
                assertTrue(was[0] != (tubes ? 1 : 0), "two runs of one program side by side");
                int covers = 0;
                boolean any = false;
                for (int k = a; k < b; k++) { covers += area[k]; any |= tube[k]; }
                assertEquals(tubes, any, "the program with tubes is for tubes alone");
                if (!tubes) assertTrue(covers >= worth || a == from && b == to, "a run without tubes covers " + covers);
                at[0] = b;
                was[0] = tubes ? 1 : 0;
            });
            assertEquals(to, at[0]);
        }
    }

    @Test
    void aWorthyStretchBetweenTubesGoesByItself() {
        StringBuilder runs = new StringBuilder();
        LayerPrograms.runs(0, 9, k -> k == 1 || k == 3 || k == 7, k -> 2, 6, (tubes, a, b) -> runs.append(tubes ? "T" : "p").append(a).append('-').append(b).append(' '));
        assertEquals("T0-4 p4-7 T7-9 ", runs.toString());
    }
}
