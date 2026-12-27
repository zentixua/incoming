package ua.zentix.incoming.client.map;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class SectionGridTest {
    /** Columns a whole grid apart share a slot: whatever comes and goes, the grid answers as the map does. */
    @Test
    void gridAnswersAsTheMap() {
        SectionGrid g = new SectionGrid();
        Random r = new Random(7);
        for (int i = 0; i < 20_000; i++) {
            int level = r.nextInt(TerrainTiles.MAX_LEVEL + 1), x = r.nextInt(-3, 3) + SectionGrid.SIDE * r.nextInt(-2, 2), z = r.nextInt(-3, 3) + SectionGrid.SIDE * r.nextInt(-2, 2);
            long key = VoxyTerrain.key(level, x, z);
            if (r.nextBoolean()) g.put(key, new VoxyTerrain.Section(new int[0], i, true)); else g.remove(key);
            int l = r.nextInt(TerrainTiles.MAX_LEVEL + 1), u = r.nextInt(-3, 3) + SectionGrid.SIDE * r.nextInt(-2, 2), v = r.nextInt(-3, 3);
            assertSame(g.get(VoxyTerrain.key(l, u, v)), g.at(l, u, v));
        }
        assertNull(g.at(0, 100, 100));
    }
}
