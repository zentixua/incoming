package ua.zentix.incoming.client.fx.probe;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SweepGridTest {
    @Test
    void basisIsOrthonormalWithWTowardTheLight() {
        double[][] dirs = {{0.6, 0.8, 0}, {0, 1, 0}, {-0.3, 0.05, 0}, {0.2, 0.9, -0.4}};
        for (double[] d : dirs) {
            float[] b = new float[9];
            SweepGrid.basis(d[0], d[1], d[2], b);
            double n = Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]);
            for (int k = 0; k < 3; k++) assertEquals(d[k] / n, b[6 + k], 1e-6);
            for (int i = 0; i < 3; i++)
                for (int j = 0; j < 3; j++) {
                    double dot = b[3 * i] * b[3 * j] + b[3 * i + 1] * b[3 * j + 1] + b[3 * i + 2] * b[3 * j + 2];
                    assertEquals(i == j ? 1 : 0, dot, 1e-6);
                }
        }
    }

    @Test
    void boundsHoldEveryCornerOfTheBox() {
        double[] box = {-40, 2, -10, 60, 120, 30};
        float[] b = new float[9], lo = new float[3], size = new float[3];
        SweepGrid.basis(0.5, 0.7, 0.1, b);
        SweepGrid.bounds(box, b, lo, size);
        for (int c = 0; c < 8; c++) {
            double x = box[(c & 1) == 0 ? 0 : 3], y = box[(c & 2) == 0 ? 1 : 4], z = box[(c & 4) == 0 ? 2 : 5];
            for (int a = 0; a < 3; a++) {
                double d = x * b[3 * a] + y * b[3 * a + 1] + z * b[3 * a + 2];
                assertTrue(d >= lo[a] && d <= lo[a] + size[a], "corner " + c + " axis " + a);
            }
        }
    }

    @Test
    void levelFollowsTheGridCell() {
        assertEquals(0, SweepGrid.level(new float[] {16, 16, 24}, 64, 96));
        assertEquals(4, SweepGrid.level(new float[] {512, 512, 300}, 64, 96));
        assertEquals(Bricks.TOP, SweepGrid.level(new float[] {1e6f, 1e6f, 1e6f}, 64, 96));
    }

    @Test
    void biasReachesPastTheReadLevelsSmear() {
        // one cloud's box and a box over several strikes (read level's cell 16 m: the smear a cap's lit face sat in)
        for (float[] size : new float[][] {{120, 120, 288}, {1000, 1000, 300}}) {
            double cell = Math.max(Bricks.cell(SweepGrid.level(size, 64, 96)), size[2] / 96.0);
            assertEquals(cell / size[2], SweepGrid.bias(size, 64, 96), 1e-6);
            assertTrue(SweepGrid.bias(size, 64, 96) * size[2] >= size[2] / 96.0 - 1e-4);
        }
        assertTrue(SweepGrid.bias(new float[] {1e6f, 1e6f, 1}, 64, 96) <= 1);
    }
}
