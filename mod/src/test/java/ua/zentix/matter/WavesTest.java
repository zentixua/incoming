package ua.zentix.matter;

import org.junit.jupiter.api.Test;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Front;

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

    /** A house 10 m wide in a cell of 36 m of grass gives the dust of its own ground, wherever in the cell it stands. */
    @Test
    void aHouseGivesTheDustOfItsOwnGround() {
        double[] r = {0, 100}, none = {0, 0}, one = {1, 1}, town = {9, 9}; double[][] nothing = {none, none};
        Front law = new Front(r, none, one, one, List.of(Dust.SAND, Dust.EARTH), new double[][]{none, town}, nothing, nothing, none, 1);
        for (float off : new float[]{0, 12}) {
            Waves.Patch p = Waves.patch(new MatterBlocks() {
                private boolean house(float x, float z) { return Math.abs(x - off) <= 5 && Math.abs(z) <= 5; }
                @Override public float height(float x, float z) { return house(x, z) ? 74 : 64; }
                @Override public Dust kind(float x, float z) { return house(x, z) ? Dust.EARTH : Dust.SAND; }
                @Override public boolean solid(int level, int bx, int by, int bz) { return false; }
                @Override public boolean fill(int level, int bx, int by, int bz, java.nio.ByteBuffer out) { return true; }
                @Override public boolean full(int x, int y, int z) { return false; }
            }, law, 0, 0, 36, 50);
            assertEquals(9. * 100 / (36 * 36), p.fine(), .4, "house " + off + " m off"); assertEquals(64.8, p.height(), .5); assertEquals(Dust.EARTH, p.kind());
        }
    }
}
