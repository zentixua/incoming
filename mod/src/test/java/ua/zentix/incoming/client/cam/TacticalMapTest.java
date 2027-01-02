package ua.zentix.incoming.client.cam;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TacticalMapTest {
    /** Wherever the player stands by the target, "you" and the distance at the target are two lines one can read. */
    @Test
    void youAndTheDistanceNeverLieOnEachOther() {
        int you = 18, distance = 34, tx = 300, ty = 60;
        for (int x = tx - 60; x <= tx + 60; x++) {
            for (int y = ty - 60; y <= ty + 60; y++) {
                int at = TacticalMap.beside(new int[]{x, y}, you, tx, ty + 13, distance);
                boolean across = Math.abs(x - tx) < (you + distance) / 2;
                assertTrue(!across || Math.abs(at - (ty + 13)) >= 10, "player at " + (x - tx) + ", " + (y - ty));
            }
        }
        assertEquals(107, TacticalMap.beside(new int[]{500, 100}, you, tx, ty + 13, distance), "far from it: under the mark, as on the map");
    }
}
