package ua.zentix.matter;

import org.junit.jupiter.api.Test;
import ua.zentix.matter.source.Dust;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WavesTest {
    /** More kinds of ground than the shader's table holds: the nearest one of the same behaviour stands in. */
    @Test
    void aFullTableOfGroundKindsTakesTheNearest() {
        List<Dust> met = new ArrayList<>(); for (int i = 0; i < 11; i++) { assertEquals(i, Waves.place(met, Dust.SAND)); met.add(Dust.of("grey " + i, .1 * i, .1 * i, .1 * i)); }
        met.add(Dust.WATER);
        assertEquals(7, Waves.place(met, Dust.of("another grey", .71, .71, .71)));
        assertEquals(11, Waves.place(met, new Dust("sea", .5f, .5f, true, false, 1)));
    }
}
