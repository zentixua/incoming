package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.strike.WeaponType;

import java.util.Locale;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The raid's haze ({@link HazeField}) draws the clouds' own matter: what a cloud's volume shape holds, at the share no volume
 * draws; no life of its own (a cloud's haze ends with its model's visible life); every cloud of a 300-strike raid is in it.
 */
class HazeFieldTest {
    static final float[] DUST = {0.45f, 0.40f, 0.33f};
    static final WeaponType[] WEAPONS = {WeaponType.DRONE, WeaponType.ROCKET, WeaponType.MISSILE};

    /** The extinction a shape holds (m²): cap, stem, skirt and ground dust, by the shape's own profile volumes. */
    static double shapeMatter(float[] s) {
        double cap = s[6] > 0 ? s[6] * HeroShape.capVolume(s[5]) * s[3] * s[3] * s[4] : 0;
        double len = Math.sqrt(sq(s[16] - s[12]) + sq(s[17] - s[13]) + sq(s[18] - s[14])), stem = s[19] * len;
        double skirt = s[25] * HeroShape.SKIRT_VOLUME * s[23] * s[23] * s[24], ground = s[57] * HeroShape.SKIRT_VOLUME * s[55] * s[55] * s[56];
        return cap + stem + skirt + ground;
    }

    /** The extinction the written grid holds (m²): Σ column × cell area over every cell and layer. */
    static double gridMatter(float[] row, float[] cells) {
        double cell = row[2], sum = 0;
        for (int c = 0; c < HazeField.N * HazeField.N; c++)
            for (int l = 0; l < 3; l++) sum += cells[(c * HazeField.TEXELS_PER_CELL + l) * 4] * cell * cell;
        return sum;
    }

    static CloudModel cloud(int i) {
        return new CloudModel(BlastSource.of(WEAPONS[i % 3], false), CloudModel.Air.STANDARD, false, 0, GroundDust.Ground.uniform(0, 1));
    }

    @Test
    void hazeHoldsTheCloudsMatterAtItsShare() {
        CloudModel m = cloud(0);
        float[] s = new float[HeroShape.TEXELS * 4], row = new float[HeroShape.TEXELS * 4], cells = new float[HazeField.ROWS * 256 * 4];
        for (double t : new double[]{5, 30, 90, 200}) {
            if (!HeroShape.write(m, t, DUST, DUST, DUST, 1, true, HeroShape.SKIRT_FINE, s, 0)) continue;
            double whole = shapeMatter(s);
            for (double w : new double[]{1, 0.3}) {
                HazeField h = new HazeField();
                h.begin();
                h.add(s, 0, w, 0, -20, 150);
                assertTrue(h.write(row, 0, cells, 0));
                double grid = gridMatter(row, cells);
                // the drawn field too: its extinction integrated over the grid's volume
                double cell = row[2], step = cell / 2, drawn = 0;
                for (double x = row[0]; x < row[0] + HazeField.N * cell; x += step)
                    for (double z = row[1]; z < row[1] + HazeField.N * cell; z += step)
                        for (double y = row[41]; y < row[45]; y += 1) drawn += HazeField.extinction(row, 0, cells, 0, x + step / 2, y, z + step / 2) * step * step;
                System.out.printf(Locale.ROOT, "Shahed-136 t %.0f s w %.1f: shape %.1f m², grid %.1f, drawn %.1f (cell %.0f m)%n", t, w, w * whole, grid, drawn, cell);
                assertEquals(w * whole, grid, 1e-3 * w * whole, "grid holds the cloud's matter at its share, t " + t);
                assertEquals(w * whole, drawn, 0.05 * w * whole, "the drawn field holds it, t " + t);
            }
        }
    }

    /** No life of its own: the haze takes a cloud's matter only while its model draws it, thinning toward its end. */
    @Test
    void hazeEndsWithTheCloud() {
        CloudModel m = cloud(0);
        float[] s = new float[HeroShape.TEXELS * 4];
        assertFalse(HeroShape.write(m, m.life + 0.1, DUST, DUST, DUST, 1, true, HeroShape.SKIRT_FINE, s, 0), "nothing past the cloud's life");
        double late = HeroShape.write(m, 0.98 * m.life, DUST, DUST, DUST, 1, true, HeroShape.SKIRT_FINE, s, 0) ? shapeMatter(s) : 0;
        double mid = HeroShape.write(m, 0.5 * m.life, DUST, DUST, DUST, 1, true, HeroShape.SKIRT_FINE, s, 0) ? shapeMatter(s) : 0;
        assertTrue(late < mid, "thinner near the end (" + late + " against " + mid + ")");
    }

    /** 300 clouds at once over a 1.5 km field: every one's matter is in the haze, none dropped. */
    @Test
    void threeHundredCloudsAllDrawn() {
        Random r = new Random(300);
        HazeField h = new HazeField();
        h.begin();
        float[] s = new float[HeroShape.TEXELS * 4], row = new float[HeroShape.TEXELS * 4], cells = new float[HazeField.ROWS * 256 * 4];
        double total = 0;
        int clouds = 0;
        long from = System.nanoTime();
        for (int i = 0; i < 300; i++) {
            CloudModel m = cloud(i);
            double t = 5 + 150 * r.nextDouble();
            if (!HeroShape.write(m, t, DUST, DUST, DUST, i, true, HeroShape.SKIRT_FINE, s, 0)) continue;
            total += shapeMatter(s);
            h.add(s, 0, 1, -750 + 1500 * r.nextDouble(), -30, 100 + 1500 * r.nextDouble());
            clouds++;
        }
        assertTrue(h.write(row, 0, cells, 0));
        double grid = gridMatter(row, cells);
        System.out.printf(Locale.ROOT, "%d clouds: matter %.0f m², grid %.0f m², cell %.0f m, %d parts, %.2f ms%n", clouds, total, grid, row[2], h.parts(),
                (System.nanoTime() - from) * 1e-6);
        assertTrue(clouds > 250, "most clouds alive");
        assertEquals(total, grid, 1e-3 * total, "every cloud's matter is in the haze");
    }

    /** The grid's cell changes with hysteresis: a shrinking raid keeps its cell until it fills under a quarter of the grid. */
    @Test
    void cellHasHysteresis() {
        HazeField h = new HazeField();
        float[] s = new float[HeroShape.TEXELS * 4], row = new float[HeroShape.TEXELS * 4], cells = new float[HazeField.ROWS * 256 * 4];
        HeroShape.write(cloud(0), 30, DUST, DUST, DUST, 1, true, HeroShape.SKIRT_FINE, s, 0);
        h.begin();
        h.add(s, 0, 1, -1000, 0, 0);
        h.add(s, 0, 1, 1000, 0, 0);
        h.write(row, 0, cells, 0);
        double wide = h.cell();
        h.begin();
        h.add(s, 0, 1, -600, 0, 0);
        h.add(s, 0, 1, 600, 0, 0);
        h.write(row, 0, cells, 0);
        assertEquals(wide, h.cell(), 1e-9, "a raid 60 % as wide keeps the cell");
    }

    /** The grid sits on world cells: the eye moving by a fraction of a cell leaves every cell's matter where it was. */
    @Test
    void gridDoesNotSwimWithTheEye() {
        float[] s = new float[HeroShape.TEXELS * 4];
        HeroShape.write(cloud(0), 30, DUST, DUST, DUST, 1, true, HeroShape.SKIRT_FINE, s, 0);
        float[] rowA = new float[HeroShape.TEXELS * 4], rowB = new float[HeroShape.TEXELS * 4];
        float[] a = new float[HazeField.ROWS * 256 * 4], b = new float[HazeField.ROWS * 256 * 4];
        HazeField h = new HazeField();
        double ex = 1000.37, ez = -2000.81, dx = 1.3, dz = 0.7;
        h.begin(ex, ez);
        h.add(s, 0, 1, 500, -10, 300);
        h.write(rowA, 0, a, 0);
        h.begin(ex + dx, ez + dz);
        h.add(s, 0, 1, 500 - dx, -10, 300 - dz);
        h.write(rowB, 0, b, 0);
        assertEquals(rowA[0] + ex, rowB[0] + ex + dx, 1e-3, "the grid's world corner x");
        assertEquals(rowA[1] + ez, rowB[1] + ez + dz, 1e-3, "the grid's world corner z");
        for (int i = 0; i < a.length; i += 4) assertEquals(a[i], b[i], 1e-6 * (1 + Math.abs(a[i])), "cell column " + i);
    }

    static double sq(double v) {
        return v * v;
    }
}
