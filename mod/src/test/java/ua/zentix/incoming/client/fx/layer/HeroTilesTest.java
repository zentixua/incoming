package ua.zentix.incoming.client.fx.layer;

import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.smoke.HeroShape;
import ua.zentix.incoming.client.nuclear.MushroomField;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Screen tile lists of the hero volumes: nearest first, and a box reaching behind the eye lists only what its front part covers. */
class HeroTilesTest {
    private static final int BASE = MushroomField.HERO_ROW * MushroomField.WIDTH * 4,
            LISTS = (MushroomField.HERO_ROW + MushroomField.HERO_ROWS) * MushroomField.WIDTH * 4;

    private static void cloud(float[] table, int k, float x0, float y0, float z0, float x1, float y1, float z1) {
        int at = BASE + k * HeroShape.TEXELS * 4;
        table[at + 7 * 4 + 3] = 1;
        table[at + 40] = x0; table[at + 41] = y0; table[at + 42] = z0;
        table[at + 44] = x1; table[at + 45] = y1; table[at + 46] = z1;
    }

    private static int listed(float[] table) {
        int n = 0;
        for (int i = 0; i < HeroTiles.TILES_X * HeroTiles.TILES_Y * HeroTiles.LIST; i++) if (table[LISTS + i] > 0) n++;
        return n;
    }

    @Test
    void boxesBehindTheEyeListOnlyTheirFront() {
        // eye at the origin looking down −z, 70° vertical field, 16:9
        Matrix4f vp = new Matrix4f().perspective((float) Math.toRadians(70), 16 / 9f, 0.05f, 4000f);
        float[] table = new float[MushroomField.WIDTH * MushroomField.ROWS * 4];
        // a drifted cloud to the right, reaching from 300 m ahead to 40 m behind the eye
        cloud(table, 0, 40, -20, -300, 160, 60, 40);
        HeroTiles.bin(table, 1, vp);
        int n = listed(table);
        assertTrue(n > 0 && n < HeroTiles.TILES_X * HeroTiles.TILES_Y / 2, "tiles " + n);
        // its left edge is right of the screen's centre: no tile of the left half lists it
        for (int ty = 0; ty < HeroTiles.TILES_Y; ty++)
            for (int tx = 0; tx < HeroTiles.TILES_X / 2; tx++) assertEquals(0, table[LISTS + (ty * HeroTiles.TILES_X + tx) * HeroTiles.LIST], "tile " + tx + "," + ty);
        // the eye inside a box: every tile; and the nearer box first
        java.util.Arrays.fill(table, 0f);
        cloud(table, 0, -500, -50, -900, 500, 300, -600);
        cloud(table, 1, -30, -30, -30, 30, 30, 30);
        HeroTiles.bin(table, 2, vp);
        int centre = (HeroTiles.TILES_Y / 2 * HeroTiles.TILES_X + HeroTiles.TILES_X / 2) * HeroTiles.LIST;
        assertEquals(2, table[LISTS + centre], 0, "inside box first");
        assertEquals(1, table[LISTS + centre + 1], 0, "far box second");
        assertEquals(2, table[LISTS], 0, "corner tile lists the box around the eye (cloud 1, id 2)");
    }
}
