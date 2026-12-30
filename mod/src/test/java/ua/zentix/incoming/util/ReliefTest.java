package ua.zentix.incoming.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ReliefTest {
    @Test
    void resolvesEachChunkOnceHoweverTheCorridorCrossesThem() {
        int[] views = {0};
        Relief survey = new Relief.Survey((cx, cz) -> {
            views[0]++;
            return (x, z) -> 100 * cx + cz + (x & 15);
        });
        for (int pass = 0; pass < 3; pass++) {
            for (int x = -20; x < 20; x++) for (int z = -20; z < 20; z++) assertEquals(100 * (x >> 4) + (z >> 4) + (x & 15), survey.at(x, z));
        }
        assertEquals(16, views[0]);
    }
}
