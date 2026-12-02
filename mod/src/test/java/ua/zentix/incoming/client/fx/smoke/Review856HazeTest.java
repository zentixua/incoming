package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.strike.WeaponType;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Review of A4 (Review856HazeReachProbe): (1) every land cloud handed itself to the haze at 0.5–0.6 of its life and the haze
 * dropped matter past 2048 m, so a Shahed-136 seen from 3 km vanished at ~166 s of its 276 s; (2) the grid's cell followed its
 * farthest contributor, so a far cloud joining took a near cloud's column ×0.38 in one frame. The haze's grid is now fixed
 * (HazeField.CELL around the eye) and a cloud hands over only where it covers it (HazeField.coverage); what neither its volume
 * nor the haze draws is matter rows (FarBlasts.shares), never nothing.
 */
class Review856HazeTest {
    static final float[] DUST = {0.85f, 0.78f, 0.70f};

    static float[] shape(CloudModel m, double t) {
        float[] s = new float[HeroShape.TEXELS * 4];
        assertTrue(HeroShape.write(m, t, DUST, DUST, DUST, 1, true, HeroShape.SKIRT_FINE, s, 0));
        return s;
    }

    static double column(float[] row, float[] cells, double x, double z) {
        double tau = 0;
        for (double y = -50; y < 1500; y += 0.5) tau += HazeField.extinction(row, 0, cells, 0, x, y, z) * 0.5;
        return tau;
    }

    /** (1) A cloud 3 km away at 0.65 of its life: the haze does not cover it, so it keeps its volume (or its matter rows). */
    @Test
    void oldCloudBeyondTheHazeStaysDrawn() {
        double cover = HazeField.coverage(3000, 0);
        assertEquals(0, cover, 0, "the haze does not cover a cloud 3 km away");
        double handed = ua.zentix.incoming.client.far.FarBlastsAccess.handedOver(276, 0.65 * 276);
        assertTrue(handed > 0.99, "an old cloud");
        double[] slotted = ua.zentix.incoming.client.far.FarBlastsAccess.shares(1, handed, cover, true);
        assertEquals(1, slotted[0], 1e-9, "with a slot: its volume, whole");
        double[] none = ua.zentix.incoming.client.far.FarBlastsAccess.shares(0, handed, cover, true);
        assertEquals(1, none[2], 1e-9, "without one: its matter rows, whole");
        // inside the grid the same cloud is the haze, and the shares always sum to its whole matter
        for (double slot : new double[]{0, 0.4, 1})
            for (double c : new double[]{0, 0.3, 1})
                for (boolean ok : new boolean[]{false, true}) {
                    double[] s = ua.zentix.incoming.client.far.FarBlastsAccess.shares(slot, handed, c, ok);
                    assertEquals(1, s[0] + s[1] + s[2], 1e-9, "matter whole");
                }
        System.out.printf(Locale.ROOT, "old cloud 3 km away: volume %.2f, rows without a slot %.2f%n", slotted[0], none[2]);
    }

    /** (2) A near cloud's haze is the same alone and with a far cloud in the grid. */
    @Test
    void nearCloudKeepsItsShapeWhenAFarOneJoins() {
        CloudModel m = new CloudModel(BlastSource.of(WeaponType.DRONE, false), CloudModel.Air.STANDARD);
        float[] s = shape(m, 0.65 * m.capLife);
        float[] row = new float[HeroShape.TEXELS * 4], cells = new float[HazeField.ROWS * 256 * 4];
        HazeField alone = new HazeField();
        alone.begin();
        alone.add(s, 0, 1, 100, -64, 0);
        alone.write(row, 0, cells, 0);
        double a = column(row, cells, 100 + s[0], s[2]);
        HazeField both = new HazeField();
        both.begin();
        both.add(s, 0, 1, 100, -64, 0);
        both.add(s, 0, 1, -400, -64, 0);
        float[] row2 = new float[HeroShape.TEXELS * 4], cells2 = new float[HazeField.ROWS * 256 * 4];
        both.write(row2, 0, cells2, 0);
        double b = column(row2, cells2, 100 + s[0], s[2]);
        System.out.printf(Locale.ROOT, "near cloud column: alone %.3f, with a far cloud %.3f (cell %.0f m)%n", a, b, both.cell());
        assertEquals(a, b, 0.02 * a, "the near cloud's column does not depend on the far one");
        assertEquals(HazeField.CELL, both.cell(), 0, "the cell is fixed");
    }
}
