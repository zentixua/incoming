package ua.zentix.incoming.client.fx.smoke;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.nuclear.MushroomField;

/**
 * The low dust's ground grid as the volume ray reads it: {@code hero_list.glsl}'s GROUND_* constants are {@link LowGround}'s and
 * {@link MushroomField}'s, every cloud the hero rows hold has its grid's texels, and a Java copy of {@code hero.glsl} heroGround
 * over the table {@link LowGround#write} fills reads the grid's own stand and floor.
 */
class LowGroundLayoutTest {
    private static final Path LIST = Path.of("src/main/resources/assets/incoming/shaders/include/hero_list.glsl");

    /** The integer constants of hero_list.glsl, each a literal or a sum of earlier ones and literals. */
    private static Map<String, Integer> constants() throws Exception {
        Map<String, Integer> c = new HashMap<>();
        Matcher m = Pattern.compile("const int (\\w+) = ([^;]+);").matcher(Files.readString(LIST));
        while (m.find()) {
            int v = 0;
            for (String term : m.group(2).split("\\+")) {
                String t = term.trim();
                v += t.matches("\\d+") ? Integer.parseInt(t) : c.get(t);
            }
            c.put(m.group(1), v);
        }
        return c;
    }

    @Test
    void shaderLayoutIsTheJavaOne() throws Exception {
        Map<String, Integer> c = constants();
        assertEquals(LowGround.N, c.get("GROUND_N"));
        assertEquals(LowGround.TEXELS, c.get("GROUND_TEXELS"));
        assertEquals(LowGround.PER_ROW, c.get("GROUND_PER_ROW"));
        assertEquals(MushroomField.HERO_ROW, c.get("HERO_ROW"));
        assertEquals(MushroomField.GRID_ROW, c.get("GRID_ROW"));
        assertEquals(MushroomField.GROUND_ROW, c.get("GROUND_ROW"));
        // a row holds its grids, the nodes fit their texels, and every cloud of the hero rows has a grid
        assertTrue(LowGround.PER_ROW * LowGround.TEXELS <= MushroomField.WIDTH);
        assertTrue(4 * (LowGround.TEXELS - 1) >= 2 * LowGround.N * LowGround.N);
        int clouds = MushroomField.HERO_ROWS * MushroomField.WIDTH / HeroShape.TEXELS;
        assertTrue(MushroomField.GROUND_ROWS * LowGround.PER_ROW >= clouds, "grids " + MushroomField.GROUND_ROWS * LowGround.PER_ROW + " for " + clouds);
    }

    /** {@code hero.glsl} heroGroundNode and heroGround over the table: (stand, floor) at eye-relative x, z of grid k. */
    private static double[] heroGround(float[] table, int k, double x, double z) {
        int row = k / LowGround.PER_ROW, col = (k % LowGround.PER_ROW) * LowGround.TEXELS;
        int at = (row * MushroomField.WIDTH + col) * 4;
        double hx = table[at], hz = table[at + 2], hw = table[at + 3];
        int n = LowGround.N;
        double u = Math.clamp(((x - hx) / hw * 0.5 + 0.5), 0, 1) * (n - 1), v = Math.clamp(((z - hz) / hw * 0.5 + 0.5), 0, 1) * (n - 1);
        int i = Math.min((int) u, n - 2), j = Math.min((int) v, n - 2);
        double fu = u - i, fv = v - j;
        double[] out = new double[2];
        for (int s = 0; s < 2; s++) {
            double a = node(table, at, i, j, s) + (node(table, at, i + 1, j, s) - node(table, at, i, j, s)) * fu;
            double b = node(table, at, i, j + 1, s) + (node(table, at, i + 1, j + 1, s) - node(table, at, i, j + 1, s)) * fu;
            out[s] = a + (b - a) * fv;
        }
        return out;
    }

    private static double node(float[] table, int at, int i, int j, int s) {
        int k = j * LowGround.N + i, texel = at + 4 * (1 + k / 2);
        // mix(t.xy, t.zw, odd)
        return table[texel + 2 * (k % 2) + s];
    }

    @Test
    void theRayReadsTheGridsOwnGround() {
        Random r = new Random(7);
        float[] table = new float[MushroomField.WIDTH * 4 * 3];
        LowGround[] grids = new LowGround[5];
        double ox = 1003.5, oy = 70.25, oz = -2001.75;
        for (int k = 0; k < grids.length; k++) {
            double bx = 1000 + 40 * k, bz = -2000 - 25 * k, w = 10 + 30 * k;
            LowGround g = new LowGround();
            g.build((x, z) -> 64 + 6 * Math.sin(0.11 * x) + 4 * Math.cos(0.07 * z) + ((x ^ z) & 3), bx - w, bz - w, bx + w, bz + w, 64, 0);
            int row = k / LowGround.PER_ROW, col = (k % LowGround.PER_ROW) * LowGround.TEXELS;
            g.write(table, (row * MushroomField.WIDTH + col) * 4, ox, oy, oz);
            grids[k] = g;
        }
        for (int k = 0; k < grids.length; k++)
            for (int t = 0; t < 400; t++) {
                double x = 900 + 300 * r.nextDouble(), z = -2200 + 300 * r.nextDouble();
                double[] read = heroGround(table, k, x - ox, z - oz);
                assertEquals(grids[k].at(x, z), read[0] + oy, 1e-3, "stand of grid " + k + " at " + x + ", " + z);
                assertEquals(grids[k].floorAt(x, z), read[1] + oy, 1e-3, "floor of grid " + k + " at " + x + ", " + z);
            }
    }
}
