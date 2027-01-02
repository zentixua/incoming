package ua.zentix.destruction.law;
import java.util.*;
/** Alone on one thread: what a cut costs this law and today's ({@link Fall}), with the rest before it; memory of a building. */
final class Clock {
    static long used() { for (int i = 0; i < 4; i++) System.gc(); return Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory(); }
    public static void main(String[] a) {
        Object[][] o = {{"cabin, its front", Scenes.cabin(Stuffs.BOARDS, Stuffs.LOG, Stuffs.BOARDS), new int[]{1, 0, 0, 7, 3, 0}}, {"brick house, a room's front", Scenes.home(1), new int[]{1, 0, 0, 7, 3, 0}}, {"stone tower, half its foot", Buildings.tower(), new int[]{0, 0, 0, 6, 1, 4}}, {"bridge, a pier", Buildings.bridge(), new int[]{17, 0, 0, 18, 10, 6}},
            {"five storeys, one post", Scenes.storeys(), new int[]{0, 0, 0, 0, 3, 0}}, {"flats of nine storeys, one block", Buildings.flats(), new int[]{3, 0, 0, 3, 0, 0}}, {"flats of nine storeys, 12 m of their foot", Buildings.flats(), new int[]{0, 0, 0, 12, 2, 11}}};
        for (int warm = 0; warm < 2; warm++) for (Object[] x : o) {
            Town t = (Town) x[1]; List<int[]> at = Look.blocks(t); int[] c = (int[]) x[2];
            if (warm == 0 && at.size() > 5000) continue;
            long m = used(), z = System.nanoTime(); Bear b = new Bear(t, at); long z1 = System.nanoTime(); long mem = warm == 1 ? used() - m : 0; long z2 = System.nanoTime(); b.mine(c); b.run(.5, 60); long z3 = System.nanoTime();
            Removals r = new Removals(); for (int[] p : at) if (p[0] >= c[0] && p[0] <= c[3] && p[1] >= c[1] && p[1] <= c[4] && p[2] >= c[2] && p[2] <= c[5]) r.add(p[0], p[1], p[2], 0, 0, 0, false, false);
            double best = 1e9; int f = 0; for (int i = 0; i < 20; i++) { long q = System.nanoTime(); f = Fall.after(t, r, 48).fell.size(); best = Math.min(best, (System.nanoTime() - q) / 1e6); }
            if (warm == 1) System.out.printf(Locale.ROOT, "%-42s %5d blocks: at rest once %4.0f ms, then %6.0f ms for %4.1f s of play, %4d fall, %4.1f MB | today's law %6.1f ms, %4d fall%n", x[0], at.size(), (z1 - z) / 1e6, (z3 - z2) / 1e6, b.time, b.fell.size(), mem / 1e6, best, f);
        }
    }
}
