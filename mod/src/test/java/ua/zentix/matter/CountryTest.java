package ua.zentix.matter;

import org.junit.jupiter.api.Test;

import java.util.function.DoubleBinaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CountryTest {
    private static final int SIDE = 128; private static final float CELL = 25;

    /** Level and ground of the middle of a country, by a crest of 20 m. */
    private static float[] middle(DoubleBinaryOperator land) {
        Country c = new Country(SIDE, CELL, 20); for (int j = 0; j < SIDE; j++) for (int i = 0; i < SIDE; i++) c.floor[j * SIDE + i] = (float) land.applyAsDouble((i - 60) * CELL, (j - 60) * CELL); return c.of(56, 56, 32, 64);
    }
    private static float at(float[] of, int i, int j, int what) { return of[2 * (j * 32 + i) + what]; }

    @Test
    void levelLandAndALongSlopeAreTheirOwnLevel() {
        float[] flat = middle((x, z) -> 70), slope = middle((x, z) -> 70 + .2 * x - .1 * z);
        for (int j = 0; j < 32; j++) for (int i = 0; i < 32; i++) for (int k = 0; k < 2; k++) { assertEquals(70, at(flat, i, j, k), 1e-3); assertEquals(70 + .2 * (i - 4) * CELL - .1 * (j - 4) * CELL, at(slope, i, j, k), .02); }
    }

    /** Hills of 60 m: the level is nearly even, some metres over the valleys' floor, and the summits stand high over the layer. */
    @Test
    void hillsStandOutOfALevelLayer() {
        float[] of = middle((x, z) -> 100 + 30 * Math.sin(2 * Math.PI * x / 300) * Math.cos(2 * Math.PI * z / 350)); float least = 1e9f, most = -1e9f;
        for (int j = 0; j < 32; j++) for (int i = 0; i < 32; i++) { least = Math.min(least, at(of, i, j, 0)); most = Math.max(most, at(of, i, j, 0)); }
        assertTrue(most - least < 6, "it copies the hills: " + least + " to " + most); assertTrue(least > 70 && most < 95, least + " to " + most);
    }

    /** Low land with ridges of 40 to 80 m that run right across, each 50 m a number, as a player had it from the burst to the eye: the wall leapt up and down by them. The level goes by the low land, and the ridges stand out of the layer. */
    @Test
    void ridgesDoNotLiftTheLevel() {
        double[] h = {47, 61, 63, 64, 67, 60, 67, 59, 66, 63, 63, 66, 66, 66, 63, 65, 63, 68, 71, 77, 70, 70, 68, 62, 63, 71, 62, 65, 62, 63, 64, 63, 62, 65, 59, 62, 62, 63, 66, 69, 64, 68, 63, 62, 62, 63, 71, 79, 71, 66, 65, 69, 79, 85, 75, 65, 62, 62, 74, 119, 146, 137, 76, 79, 71, 68, 67, 64, 62, 63, 71, 104, 124, 109, 86, 79, 70, 67, 62, 69, 65, 79, 68, 62, 63, 71};
        float cell = 27; int side = 160; Country c = new Country(side, cell, 21); for (int j = 0; j < side; j++) for (int i = 0; i < side; i++) { double at = i * cell / 50; int k = (int) at; c.floor[j * side + i] = (float) (k >= h.length - 1 ? h[h.length - 1] : h[k] + (h[k + 1] - h[k]) * (at - k)); }
        float[] of = c.of(20, 0, 120, 64); float was = Float.NaN;
        for (int i = 0; i < 120; i++) { float level = of[2 * (80 * 120 + i)]; assertTrue(level > 58 && level < 76, "level " + level + " at " + (20 + i) * cell); if (i > 0) assertTrue(Math.abs(level - was) < .04 * cell, "steep at " + (20 + i) * cell); was = level; }
    }

    /** Gentle land far from a burst, where its crest is low: rises of 6 to 14 m are covered by half a crest and more. A hill beside them is not climbed: its foot has the level of the low land. */
    @Test
    void smallRisesAreCoveredAndHillsAreNot() {
        DoubleBinaryOperator land = (x, z) -> 66 + 7 * Math.sin(2 * Math.PI * x / 220) * Math.cos(2 * Math.PI * z / 260); double crest = 9; Country c = new Country(SIDE, CELL, 20, r -> crest);
        for (int j = 0; j < SIDE; j++) for (int i = 0; i < SIDE; i++) c.floor[j * SIDE + i] = (float) land.applyAsDouble((i - 60) * CELL, (j - 60) * CELL); float[] of = c.of(56, 56, 32, 64);
        for (int j = 0; j < 32; j++) for (int i = 0; i < 32; i++) assertTrue(at(of, i, j, 0) + crest - at(of, i, j, 1) > .45 * crest, "bare at " + i + ", " + j);
        assertEquals(0, Country.lifted(12, 60, 9)); assertEquals(0, Country.lifted(3, 10, 9)); assertEquals(7.5, Country.lifted(12, 14, 9), 1e-9); assertEquals(0, Country.lifted(0, 0, 20));
    }

    /** A pit or a lone hill hardly moves the level round it. */
    @Test
    void whatStandsAloneHasNoSay() {
        float[] pit = middle((x, z) -> x == 0 && z == 0 ? 0 : 70), hill = middle((x, z) -> Math.hypot(x, z) < 60 ? 130 : 70);
        assertEquals(70, at(pit, 4, 4, 0), 5); assertEquals(70, at(hill, 4, 4, 0), 60 / 8., "an eighth of its height at most"); assertTrue(at(hill, 4, 4, 1) > 110);
    }

    /** What is not read yet has no say, and nothing read is the burst's own height. */
    @Test
    void unreadGroundIsLeftOut() {
        Country c = new Country(SIDE, CELL, 20); for (float f : c.of(0, 0, 8, 64)) assertEquals(64, f);
        for (int j = 0; j < SIDE; j++) for (int i = 0; i < 64; i++) c.floor[j * SIDE + i] = 90; float[] of = c.of(56, 56, 16, 64); assertEquals(90, of[2 * (8 * 16 + 7)], 1e-3); assertEquals(90, of[2 * (8 * 16 + 7) + 1], 1e-3); assertEquals(64, of[2 * (8 * 16 + 12) + 1]);
    }
}
