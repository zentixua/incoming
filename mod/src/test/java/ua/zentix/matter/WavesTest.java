package ua.zentix.matter;

import org.junit.jupiter.api.Test;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Front;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WavesTest {
    /** A nuclear front asks for the short steps until it has passed the eye, not while the ground it warmed gives its heat for a minute more. */
    @Test
    void aFrontAsksForShortStepsUntilItHasPassedTheEye() {
        double[] nothing = {0, 0, 0}, warm = {1, 1, 0};
        Front law = new Front(new double[]{100, 1100, 8100}, new double[]{0, 2, 22}, new double[]{.5, 1, 2}, nothing, List.of(), new double[0][], new double[0][], new double[0][], warm, 60);
        assertEquals(62, law.end(), 1e-9);
        assertEquals(.5, law.passes(0), 1e-9); assertEquals(1.75, law.passes(600), 1e-9); assertEquals(13.5, law.passes(4600), 1e-9); assertEquals(24, law.passes(20_000), 1e-9);
        assertTrue(Matter.early(5, true, law.passes(4600))); assertFalse(Matter.early(5, true, law.passes(600))); assertTrue(Matter.early(3, true, law.passes(600))); assertFalse(Matter.early(3, false, 0));
    }

    /** The bricks a throwing front asks for reach as high as the dust it is given in the shaders, or the ridges' tops are cut off. */
    @Test
    void roomReachesAsHighAsTheDust() throws Exception {
        String text;
        try (var in = MatterEngine.class.getResourceAsStream("/assets/matter/shaders/waves.glsl")) { text = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8); }
        assertTrue(text.contains("const float TALL = " + MatterEngine.TALL + ";"));
    }

    /** The rolls of all fronts at once keep to their share of the bricks: past it their cells grow, and what else is in the air keeps its own. One as wide as 15 kt has it 1.7 km out is in cells it can turn in. */
    @Test
    void rollsKeepToTheirShare() {
        float[] roll = new float[6 * 5], swift = new float[5]; double may = MatterEngine.ROLLS * MatterSettings.HIGH.bricks(); float angle = MatterSettings.HIGH.angle(), one = 0;
        for (int k = 0; k < 5; k++) { float[] a = {400 * k, 0, 1590, 1700, 96, 20}; System.arraycopy(a, 0, roll, 6 * k, 6); swift[k] = 206; }
        for (int many = 1; many <= 5; many++) {
            float wider = Waves.wider(roll, swift, many, angle, 0, -1900, may, false, 16); double n = 0; for (int k = 0; k < many; k++) n += Waves.needs(roll, swift, k, wider, angle, 0, -1900, false);
            assertTrue(n <= may, many + " rolls need " + n + " of " + may); if (many == 1) one = wider; else assertTrue(wider >= one);
        }
        assertTrue(one < 4, "cells of one roll " + one + " times wider");
        // by the eye too: as it comes, stands there and has passed
        for (int k = 0; k <= 20; k++) {
            roll[2] = 1690 + 20 * k; roll[3] = roll[2] + 110; float close = Waves.wider(roll, swift, 1, angle, 0, -1900, may / 2, true, 16);
            assertTrue(Waves.needs(roll, swift, 0, close, angle, 0, -1900, true) <= may / 2 && close < 2.5, "at " + roll[3] + " m " + close);
        }
    }

    /** The cloud over the rolls does not pay for them: as soon as bricks are short, and its cells would grow, they have fewer; but never none. */
    @Test
    void rollsGiveWayToTheCloud() {
        assertEquals(MatterEngine.ROLLS, MatterEngine.rolling(1), 1e-9); assertEquals(MatterEngine.ROLLS, MatterEngine.rolling(.5f), 1e-9); double last = MatterEngine.ROLLS;
        for (float tight = 1; tight <= 64; tight *= 1.2f) { double now = MatterEngine.rolling(tight); assertTrue(now <= last && now >= .1); last = now; }
        assertTrue(MatterEngine.rolling(4) <= MatterEngine.ROLLS / 2);
    }

    /** On a map of another scale and over wet ground a front throws the air as fast; one that only lifts dust throws none. */
    @Test
    void aFrontThrowsAsFastAtAnyScaleAndInRain() {
        double[] r = {0, 100}, none = {0, 0}, one = {1, 1}, fast = {50, 40}; double[][] row = {one};
        Front throwing = new Front(r, none, one, one, List.of(Dust.SAND), row, row, row, none, 1).thrown(fast, fast), still = new Front(r, none, one, one, List.of(Dust.SAND), row, row, row, none, 1);
        for (Front f : List.of(throwing, throwing.scaled(.1, at -> at), throwing.soaked())) { assertTrue(f.throwing()); assertEquals(50, f.ahead()[0]); assertEquals(40, f.up()[1]); }
        assertFalse(still.throwing()); assertFalse(still.scaled(.1, at -> at).throwing());
    }

    /** More kinds of ground than the shader's table holds: the nearest one of the same behaviour stands in. */
    @Test
    void aFullTableOfGroundKindsTakesTheNearest() {
        List<Dust> met = new ArrayList<>(); for (int i = 0; i < 15; i++) { assertEquals(i, Waves.place(met, Dust.SAND)); met.add(Dust.of("grey " + i, .07 * i, .07 * i, .07 * i)); }
        met.add(Dust.WATER);
        assertEquals(10, Waves.place(met, Dust.of("another grey", .71, .71, .71)));
        assertEquals(15, Waves.place(met, new Dust("sea", .5f, .5f, true, false, 1)));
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
            assertEquals(9. * 100 / (36 * 36), p.fine(), .4, "house " + off + " m off"); assertEquals(Dust.EARTH, p.kind());
            assertEquals(64 + 10. * 100 / (36 * 36), p.height(), 1); assertEquals(p.height(), p.low(), "a house is no tower");
        }
        assertEquals(Dust.GREY, law.of(List.of(Dust.SAND, Dust.GREY)).scaled(.5, at -> at).dust(Dust.EARTH)); assertEquals(Dust.SNOW, law.dust(Dust.SNOW));
    }

    /** At the foot of a tower the dust was born at the height of its cell's mean, tens of metres over a square left bare. */
    @Test
    void aTowerDoesNotRaiseTheGroundBesideIt() {
        double[] r = {0, 100}, none = {0, 0}, one = {1, 1}; double[][] nothing = {none}; Front law = new Front(r, none, one, one, List.of(Dust.SAND), new double[][]{one}, nothing, nothing, none, 1);
        for (float wide : new float[]{12, 30}) {
            Waves.Patch p = Waves.patch(new MatterBlocks() {
                @Override public float height(float x, float z) { return Math.abs(x) <= .5f * wide ? 164 : 64; }
                @Override public Dust kind(float x, float z) { return Dust.SAND; }
                @Override public boolean solid(int level, int bx, int by, int bz) { return false; }
                @Override public boolean fill(int level, int bx, int by, int bz, java.nio.ByteBuffer out) { return true; }
                @Override public boolean full(int x, int y, int z) { return false; }
            }, law, 0, 0, 40, 50);
            if (wide < 20) { assertTrue(p.height() < 64 + 12, "lifted to " + p.height()); assertEquals(p.height(), p.low(), 12); } else assertEquals(64, p.low(), "the square before a tower that fills the cell");
        }
    }

    @Test
    void whoStandsInThrownDustGetsFineCells() {
        assertTrue(MatterEngine.finest(28, 200, true) > 2, "lobes from afar");
        assertTrue(MatterEngine.finest(28, 5, true) < .5, "at the eye");
        assertEquals(MatterEngine.finest(1, 0, false), MatterEngine.finest(0, 0, false), "a veil without depth");
    }
}
