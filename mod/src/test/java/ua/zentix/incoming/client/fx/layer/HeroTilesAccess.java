package ua.zentix.incoming.client.fx.layer;

import org.joml.Matrix4f;

/** Test access to HeroTiles' package-private lists and the grid's slicing. */
public final class HeroTilesAccess {
    private HeroTilesAccess() {}

    public static void bin(float[] table, int count, Matrix4f vp, boolean grid) {
        HeroTiles.bin(table, count, vp, grid);
    }

    public static int count(float[] table, int tile) {
        return HeroTiles.count(table, tile);
    }

    public static float entry(float[] table, int tile, int i) {
        return HeroTiles.entry(table, tile, i);
    }

    public static int gridCount(float[] table, int c) {
        return HeroTiles.gridCount(table, c);
    }

    public static float gridEntry(float[] table, int c, int i) {
        return HeroTiles.gridEntry(table, c, i);
    }

    public static int gridDropped() {
        return HeroTiles.gridDropped;
    }

    public static long gridDemand() {
        return HeroTiles.gridDemand;
    }

    public static float gridFar() {
        return HeroTiles.gridFar;
    }

    public static int slice(float w, float far) {
        return HeroTiles.slice(w, far);
    }

    public static float packed(int id, int first, int last) {
        return HeroTiles.packed(id, first, last);
    }

    public static float farBoundary(float far) {
        return HeroTiles.farBoundary(far);
    }
}
