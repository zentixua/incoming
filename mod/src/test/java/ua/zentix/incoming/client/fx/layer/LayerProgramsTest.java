package ua.zentix.incoming.client.fx.layer;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.far.SmokeTubes;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The layer's quads go to the card in their order, each once, and a smoke tube only to the program that knows tubes. */
class LayerProgramsTest {
    @Test
    void everyQuadIsDrawnOnceInOrderByAProgramThatKnowsIt() {
        Random random = new Random(7);
        FxQuads quads = new FxQuads();
        for (int frame = 0; frame < 300; frame++) {
            quads.begin(new Vector3f(-1, 0, 0), new Vector3f(0, 1, 0));
            int n = random.nextInt(12);
            double share = random.nextDouble();
            for (int i = 0; i < n; i++) {
                float far = 1 + random.nextInt(8);
                if (random.nextDouble() < share) quads.tube(far, i, new SmokeTubes.Node(), new SmokeTubes.Node(), new double[12]);
                else quads.billboard(0, 0, -far, far, 1, 0, FxAtlas.disc(), 1, 1, 1, 1, 0, 1, 0, 0);
            }
            int[] order = quads.order();
            int from = n == 0 ? 0 : random.nextInt(n), to = from + random.nextInt(n - from + 1);
            int[] at = {from, 0};
            quads.inOrder(from, to, (tubes, a, b) -> {
                assertEquals(at[0], a);
                assertTrue(b > a);
                for (int k = a; k < b; k++) assertTrue(tubes || quads.partOf(order[k]) != FxQuads.Part.TRAILS, "a tube at " + k);
                at[0] = b;
                at[1]++;
            });
            assertEquals(to, at[0]);
            assertTrue(at[1] <= 3);
        }
    }
}
