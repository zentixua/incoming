package ua.zentix.incoming.client.fx;

import java.util.function.BiPredicate;

/**
 * Whether every chunk column a straight line crosses is loaded (without Minecraft, covered by a unit test). A client
 * clip reads a chunk it does not hold as air, so a line through unloaded chunks proves nothing about walls.
 */
final class ChunkLine {
    private ChunkLine() {}

    /**
     * Every chunk column from ({@code ax}, {@code az}) to ({@code bx}, {@code bz}) passes {@code loaded} (chunk x, z):
     * a grid walk (Amanatides and Woo 1987) visits each column the line enters, a grazed corner included.
     */
    static boolean loaded(double ax, double az, double bx, double bz, BiPredicate<Integer, Integer> loaded) {
        double x = ax / 16, z = az / 16, dx = (bx - ax) / 16, dz = (bz - az) / 16;
        int cx = (int) Math.floor(x), cz = (int) Math.floor(z);
        int ex = (int) Math.floor(bx / 16), ez = (int) Math.floor(bz / 16);
        int sx = dx > 0 ? 1 : -1, sz = dz > 0 ? 1 : -1;
        // line parameter (0..1) at the next column border on each axis, and its step per column
        double tx = dx == 0 ? Double.POSITIVE_INFINITY : ((dx > 0 ? cx + 1 : cx) - x) / dx;
        double tz = dz == 0 ? Double.POSITIVE_INFINITY : ((dz > 0 ? cz + 1 : cz) - z) / dz;
        double ux = dx == 0 ? Double.POSITIVE_INFINITY : Math.abs(1 / dx), uz = dz == 0 ? Double.POSITIVE_INFINITY : Math.abs(1 / dz);
        // one step per column border crossed: |ex − cx| + |ez − cz| of them
        for (int n = Math.abs(ex - cx) + Math.abs(ez - cz); ; n--) {
            if (!loaded.test(cx, cz)) return false;
            if (n == 0) return true;
            if (tx < tz) {
                cx += sx;
                tx += ux;
            } else {
                cz += sz;
                tz += uz;
            }
        }
    }
}
