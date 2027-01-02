package ua.zentix.scene.light;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** How white a finished picture shows white matter ({@link PackWhite}), on skies made here. */
class PackWhiteTest {
    /** What white shows by our light at noon and in a late evening. */
    private static final double[] NOON = {1.02, 1.02, 1.02}, EVENING = {1.15, .98, .74};

    /** A sky seen {@code yaw} degrees round from east: an even low air, and clouds on a third of it. */
    private static void look(PackWhite white, double yaw, double sunUp, float[] air, float[] cloud, double open, int frames) {
        for (int i = 0; i < frames; i++) {
            white.begin(Math.sqrt(1 - sunUp * sunUp), sunUp, 0);
            for (double up = -10; up < 40; up += 1) for (double h = yaw - 35; h < yaw + 35; h += 1) {
                double a = Math.toRadians(h), e = Math.toRadians(up); float[] c = cloud != null && ((int) (h + 400) + (int) (up + 40)) % 3 == 0 ? cloud : air;
                white.add(Math.cos(e) * Math.cos(a), Math.sin(e), Math.cos(e) * Math.sin(a), c[0] * (float) open, c[1] * (float) open, c[2] * (float) open);
            }
            white.end(open, .1);
        }
    }

    /** An orange evening: spray is no brighter than the clouds' light and takes its colour; what was seven tenths as blue as red is so no more. */
    @Test
    void theEveningsColourIsTheClouds() {
        PackWhite white = new PackWhite(); float[] cloud = {.41f, .235f, .133f}; look(white, 90, .09, new float[]{.35f, .14f, .04f}, cloud, 1, 30);
        float[] s = white.of(1, EVENING); double r = s[0] * EVENING[0], g = s[1] * EVENING[1], b = s[2] * EVENING[2];
        assertTrue(r < .8, "red " + r); assertEquals(cloud[1] / cloud[0], g / r, .02); assertEquals(cloud[2] / cloud[0], b / r, .02);
    }

    /** A pack whose clouds are as white as our spray changes nothing. */
    @Test
    void aWhiteNoonStaysOurs() {
        PackWhite white = new PackWhite(); look(white, 90, .98, new float[]{.45f, .47f, .5f}, new float[]{.75f, .74f, .73f}, 1, 30);
        assertArrayEquals(new float[]{1, 1, 1}, white.of(1, NOON), 1e-6f);
    }

    @Test
    void nothingIsToldBeforeASkyIsSeen() {
        PackWhite white = new PackWhite(); assertNull(white.of(1, NOON));
        white.begin(0, 1, 0); for (int i = 0; i < 99; i++) { white.add(Double.NaN, Double.NaN, Double.NaN, 1, 1, 1); white.add(0, -1, 0, 1, 1, 1); } white.end(1, .1); assertNull(white.of(1, NOON));
    }

    /** Turning to the dim side of an evening's sky goes over slowly and not by a step, and the evening of an hour ago says nothing of the night. */
    @Test
    void turnsWithoutAStepAndForgetsAnotherHour() {
        PackWhite white = new PackWhite(); float[] bright = {.4f, .25f, .15f}, dim = {.2f, .15f, .12f}; look(white, 0, .1, bright, null, 1, 60); float was = white.of(1, EVENING)[0], first = was;
        for (int i = 0; i < 200; i++) { look(white, 180, .1, dim, null, 1, 1); float is = white.of(1, EVENING)[0]; assertTrue(Math.abs(is - was) < .03, i + ": " + was + " to " + is); was = is; }
        assertTrue(was < first && was > .5 * first);
        look(white, 180, -.5, new float[]{.01f, .01f, .02f}, null, 1, 30); assertTrue(white.of(1, EVENING)[0] < was);
    }

    /** The eye looks down at the spray while the sun sets: what was read stays, and the sky seen again goes over without a step. */
    @Test
    void anEyeTurnedFromTheSkyKeepsIt() {
        PackWhite white = new PackWhite(); look(white, 90, .15, new float[]{.4f, .25f, .15f}, null, 1, 60); float was = white.of(1, EVENING)[0]; double open = 1;
        for (int i = 0; i < 400; i++) { white.begin(1, .15 - i * .0005, 0); white.end(open *= .996, .1); float is = white.of(open, new double[]{EVENING[0] * open, EVENING[1] * open, EVENING[2] * open})[0]; assertEquals(was, is, .03, "at " + i); was = is; }
        for (int i = 0; i < 60; i++) { look(white, 90, -.05, new float[]{.2f, .1f, .1f}, null, open, 1); float is = white.of(open, new double[]{EVENING[0] * open, EVENING[1] * open, EVENING[2] * open})[0]; assertEquals(was, is, .04, "seen again " + i); was = is; }
    }

    /** Grey dust keeps our light and shows half of what white does: in no pack's dark is spray darker than it. */
    @Test
    void whiteIsNeverDarkerThanGrey() {
        PackWhite white = new PackWhite(); look(white, 90, .05, new float[]{.02f, .01f, .004f}, null, 1, 30); float[] s = white.of(1, EVENING);
        assertTrue(FarAir.luma(s[0] * EVENING[0], s[1] * EVENING[1], s[2] * EVENING[2]) > .45 * FarAir.luma(EVENING[0], EVENING[1], EVENING[2]));
    }
}
