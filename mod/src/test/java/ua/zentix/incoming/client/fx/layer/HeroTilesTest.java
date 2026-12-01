package ua.zentix.incoming.client.fx.layer;

import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.smoke.HeroShape;
import ua.zentix.incoming.client.nuclear.MushroomField;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Screen tile lists of the hero volumes: nearest first, a box reaching behind the eye lists only what its front part covers,
 * and a cloud's column and ground disc list only the tiles each covers.
 */
class HeroTilesTest {
    private static final int BASE = MushroomField.HERO_ROW * MushroomField.WIDTH * 4;

    private static void cloud(float[] table, int k, float x0, float y0, float z0, float x1, float y1, float z1) {
        int at = BASE + k * HeroShape.TEXELS * 4;
        table[at + 7 * 4 + 3] = 1;
        table[at + 40] = x0; table[at + 41] = y0; table[at + 42] = z0;
        table[at + 44] = x1; table[at + 45] = y1; table[at + 46] = z1;
        // one column filling the box, no low parts
        table[at + 60] = (x0 + x1) / 2; table[at + 61] = y0; table[at + 62] = (z0 + z1) / 2; table[at + 63] = Math.max(x1 - x0, z1 - z0) / 2;
    }

    private static int listed(float[] table) {
        int n = 0;
        for (int t = 0; t < HeroTiles.TILES_X * HeroTiles.TILES_Y; t++) n += HeroTiles.count(table, t);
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
            for (int tx = 0; tx < HeroTiles.TILES_X / 2; tx++) assertEquals(0, HeroTiles.count(table, ty * HeroTiles.TILES_X + tx), "tile " + tx + "," + ty);
        // the eye inside a box: every tile; and the nearer box first
        java.util.Arrays.fill(table, 0f);
        cloud(table, 0, -500, -50, -900, 500, 300, -600);
        cloud(table, 1, -30, -30, -30, 30, 30, 30);
        HeroTiles.bin(table, 2, vp);
        int centre = HeroTiles.TILES_Y / 2 * HeroTiles.TILES_X + HeroTiles.TILES_X / 2;
        assertEquals(2, HeroTiles.entry(table, centre, 0), 0, "inside box first");
        assertEquals(1, HeroTiles.entry(table, centre, 1), 0, "far box second");
        assertEquals(2, HeroTiles.entry(table, 0, 0), 0, "corner tile lists the box around the eye (cloud 1, id 2)");
    }

    @Test
    void columnAndGroundDiscBinApart() {
        Matrix4f vp = new Matrix4f().perspective((float) Math.toRadians(70), 16 / 9f, 0.05f, 4000f).lookAt(0, 20, 0, 0, 20, -1, 0, 1, 0);
        float[] table = new float[MushroomField.WIDTH * MushroomField.ROWS * 4];
        // 400 m ahead, ground 20 m below the eye: a 30 m-wide column to 120 m and a 140 m ground disc 3 m high
        cloud(table, 0, -70, 0, -470, 70, 120, -330);
        int at = BASE;
        table[at + 60] = 0; table[at + 61] = 3; table[at + 62] = -400; table[at + 63] = 15;
        HeroTiles.bin(table, 1, vp);
        int n = listed(table);
        // the union box's rect: every tile from the disc's width up to the column's top
        float[] one = new float[table.length];
        cloud(one, 0, -70, 0, -470, 70, 120, -330);
        HeroTiles.bin(one, 1, vp);
        int union = listed(one);
        assertTrue(n > 0 && n < 0.6 * union, "tiles " + n + " of the union's " + union);
        // the column's tiles over the screen's centre line list the cloud once
        for (int i = 0; i < HeroTiles.TILES_X * HeroTiles.TILES_Y; i++) assertTrue(HeroTiles.count(table, i) <= 1, "tile " + i + " twice");
    }

    @Test
    void matterRowCapsulesBinApart() {
        Matrix4f vp = new Matrix4f().perspective((float) Math.toRadians(70), 16 / 9f, 0.05f, 4000f);
        float[] table = new float[MushroomField.WIDTH * MushroomField.ROWS * 4];
        // an L-shaped plume 300 m ahead: a capsule rising at the left, one lying along the top to the right
        int at = BASE;
        table[at + 28 + 3] = 1;
        table[at + 40] = -60; table[at + 41] = -30; table[at + 42] = -310; table[at + 43] = 1;
        table[at + 44] = 120; table[at + 45] = 120; table[at + 46] = -290;
        table[at + 60] = 30; table[at + 61] = -30; table[at + 62] = -300; table[at + 63] = 90;
        table[at] = -50; table[at + 1] = 40; table[at + 2] = -300; table[at + 3] = 3; table[at + 4] = 0; table[at + 5] = 60; table[at + 6] = 0; table[at + 7] = 1;
        table[at + 8] = 40; table[at + 9] = 110; table[at + 10] = -300; table[at + 11] = 3; table[at + 12] = 70; table[at + 13] = 0; table[at + 14] = 0; table[at + 15] = 1;
        HeroTiles.bin(table, 1, vp);
        int n = listed(table);
        // the union box would list the whole rectangle; the two capsules leave its lower right empty
        float[] one = new float[table.length];
        cloud(one, 0, -60, -30, -310, 120, 120, -290);
        HeroTiles.bin(one, 1, vp);
        assertTrue(n > 0 && n < 0.75 * listed(one), "tiles " + n + " of the union's " + listed(one));
    }

    @Test
    void pastThePoolEveryTileKeepsItsNearest() {
        // 512 boxes around the eye, each covering the whole frame: 295 000 entries asked of a pool of 95 000
        Matrix4f vp = new Matrix4f().perspective((float) Math.toRadians(70), 16 / 9f, 0.05f, 4000f);
        float[] table = new float[MushroomField.WIDTH * MushroomField.ROWS * 4];
        int clouds = MushroomField.HERO_ROWS * MushroomField.WIDTH / HeroShape.TEXELS;
        for (int k = 0; k < clouds; k++) {
            float r = 10 + k;
            cloud(table, k, -r, -r, -r, r, r, r);
        }
        HeroTiles.bin(table, clouds, vp);
        int tiles = HeroTiles.TILES_X * HeroTiles.TILES_Y, most = HeroTiles.POOL / tiles;
        assertTrue(HeroTiles.dropped() > 0, "the pool is full");
        for (int t = 0; t < tiles; t++) {
            // the same most in every tile (no tile empty, no seam between tiles), its nearest boxes in order
            assertEquals(most, HeroTiles.count(table, t), "tile " + t);
            for (int i = 0; i < most; i++) assertEquals(i + 1, HeroTiles.entry(table, t, i), 0, "tile " + t + " entry " + i);
        }
        assertTrue(HeroTiles.rowsUsed() <= MushroomField.HERO_LIST_ROWS, "rows " + HeroTiles.rowsUsed());
    }
}
