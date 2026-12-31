package ua.zentix.fire.law;

import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import ua.zentix.blast.law.Room;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Removals;

/** What the laws of the libraries as they are answer in the trial's cave, and in one a fifth its size: walls' gas ({@link Room}) and a fire's smoke ({@link Rooms}). */
public final class Today {
    public static void main(String[] a) {
        java.util.Locale.setDefault(java.util.Locale.ROOT);
        for (int side : new int[]{30, 13}) {
            Cells rock = (x, y, z) -> solid(side, x, y, z) ? ua.zentix.destruction.law.Stuffs.ROCK : ua.zentix.destruction.law.Stuff.AIR;
            Room r = new Room();
            double best = 1e9;
            for (int k = 0; k < 30; k++) {
                long t = System.nanoTime();
                r.run(rock, side / 2 + .5, 3.5, side / 2 + .5, 200, new Removals(), new Long2DoubleOpenHashMap(), (x, y, z, s, u, v, w) -> {});
                best = Math.min(best, (System.nanoTime() - t) / 1e6);
            }
            System.out.printf("walls' gas, %d x 10 x %d = %d m3 and a side room of 320: share %.2f, first space %.0f m3, %.0f kPa, %.2f s; the energy at rest gives %.0f kPa; %.2f ms%n", side, side, side * side * 10, r.share, r.volume, r.pressure / 1000, r.seconds,
                    .4 * 200 * 15e6 / (side * side * 10 + 320) / 1000, best);
            Yard y = new Yard();
            for (int x = -12; x < side + 2; x++) for (int h = 0; h < 24; h++) for (int z = -3; z < side + 3; z++) if (solid(side, x, h, z)) y.put(x, h, z, Stuff.STONE);
            for (int x = 3; x < 11; x++) for (int z = 3; z < 11; z++) for (int h = 0; h < 3; h++) y.put(x, h, z, Stuff.BOARDS);
            Fire f = y.start(1);
            for (int x = 3; x < 11; x++) f.light(x, 2, 3, 0);
            double worst = 0;
            boolean smoke = false;
            for (int k = 0; k < 200; k++) {
                long t = System.nanoTime();
                f.step(.7);
                worst = Math.max(worst, (System.nanoTime() - t) / 1e6);
                smoke |= f.smoke(side / 2 + .5, 9.5, side / 2 + 3.5) > 0;
            }
            System.out.printf("a fire's smoke in the same: %s under the roof in 140 s with %d blocks burning at the end%n", smoke ? "some" : "none", y.burning());
        }
    }

    static boolean solid(int side, int x, int y, int z) {
        if (x >= side + 2) return y < 0;
        if (in(x, 0, side - 1) && in(y, 0, 9) && in(z, 0, side - 1)) return false;
        if (in(x, side, side + 1) && (y == 4 && z == 2 || in(y, 0, 2) && in(z, 8, 10))) return false;
        if (x == -1 && z == 5 && in(y, 0, 1)) return false;
        return !(in(x, -9, -2) && in(y, 0, 4) && in(z, 2, 9));
    }

    static boolean in(int v, int a, int b) {
        return v >= a && v <= b;
    }
}
