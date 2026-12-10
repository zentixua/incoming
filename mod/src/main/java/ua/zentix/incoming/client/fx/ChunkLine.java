package ua.zentix.incoming.client.fx;

import java.util.function.BiPredicate;

/**
 * Whether every chunk column a straight line crosses is loaded (without Minecraft, covered by a unit test). A client
 * clip reads a chunk it does not hold as air, so a line through unloaded chunks proves nothing about walls.
 */
final class ChunkLine {
    private ChunkLine() {}

    /** Every chunk column from ({@code ax}, {@code az}) to ({@code bx}, {@code bz}) passes {@code loaded} (chunk x, z). */
    static boolean loaded(double ax, double az, double bx, double bz, BiPredicate<Integer, Integer> loaded) {
        double len = Math.hypot(bx - ax, bz - az);
        // steps of 4 blocks cannot skip a 16-block column the line crosses by more than a corner it only grazes
        int steps = (int) Math.ceil(len / 4);
        for (int s = 0; s <= steps; s++) {
            double f = steps == 0 ? 0 : s / (double) steps;
            int cx = (int) Math.floor(ax + (bx - ax) * f) >> 4, cz = (int) Math.floor(az + (bz - az) * f) >> 4;
            if (!loaded.test(cx, cz)) return false;
        }
        return true;
    }
}
