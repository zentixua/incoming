package ua.zentix.destruction.law;
import java.util.*;
/** S26: a world whose houses are engineered. Nothing as found is proof; what wind or shake a mast and a frame bear by thickness, foot and braces, and what cannot stand at all. */
final class Judged {
    static Stand of(Town t, boolean judged) { List<int[]> l = new ArrayList<>(); for (int x = -4; x < 40; x++) for (int y = 0; y < 40; y++) for (int z = -4; z < 30; z++) if (t.at(x, y, z) != Stuff.AIR) l.add(new int[]{x, y, z}); int[][] b = Run.columns(l); Stand s = new Stand(t, b[0], b[1], b[2]); if (judged) s.judge(); return s; }
    /** m/s (or g) at which half of it is gone. */
    static double wind(Town t, boolean j) { for (double v = 2; v < 300; v *= 1.02) { Stand s = of(t, j); s.wind(.6 * v * v, 0); if (2 * s.lost() > s.n) return v; } return 300; }
    static double shake(Town t, boolean j) { for (double g = .01; g < 9; g *= 1.02) { Stand s = of(t, j); s.shake(g, 0); if (2 * s.lost() > s.n) return g; } return 9; }
    static Town mast(int thick, int foot, Stuff w) { Town t = new Town().box(0, 0, 0, thick - 1, 19, thick - 1, w); if (foot > 0) t.box(-foot, 0, -foot, thick - 1 + foot, 1, thick - 1 + foot, Stuffs.MASONRY); return t; }
    static Town frame(boolean braces) { Town t = new Town(); for (int s = 0; s < 3; s++) { for (int x = 0; x < 13; x += 4) for (int z = 0; z < 9; z += 4) t.box(x, 5 * s, z, x, 5 * s + 3, z, Stuffs.LOG); t.box(0, 5 * s + 4, 0, 12, 5 * s + 4, 8, Stuffs.BOARDS); if (braces) for (int z : new int[]{0, 8}) for (int k = 0; k < 4; k++) t.set(k, 5 * s + k, z, Stuffs.LOG).set(12 - k, 5 * s + k, z, Stuffs.LOG); } return t; }
    public static void main(String[] a) {
        for (boolean j : new boolean[]{false, true}) {
            System.out.println(j ? "nothing as found is proof" : "what stands has stood in 20 m/s");
            StringBuilder s = new StringBuilder("  log mast 20 high, 1 2 3 4 6 thick: ");
            for (int k : new int[]{1, 2, 3, 4, 6}) s.append(String.format(Locale.ROOT, " %.1f", wind(mast(k, 0, Stuffs.LOG), j)));
            System.out.println(s + " m/s");
            System.out.printf(Locale.ROOT, "  two thick on a footing of stone 1 and 2 wider: %.1f, %.1f m/s%n", wind(mast(2, 1, Stuffs.LOG), j), wind(mast(2, 2, Stuffs.LOG), j));
            System.out.printf(Locale.ROOT, "  frame of three storeys: bare %.2f g and %.0f m/s, with braces %.2f g and %.0f m/s%n", shake(frame(false), j), wind(frame(false), j), shake(frame(true), j), wind(frame(true), j));
            for (int n : new int[]{9, 21, 33}) { Town t = new Town().box(0, 0, 0, 0, 4, 2, Stuffs.LOG).box(n, 0, 0, n, 4, 2, Stuffs.LOG).box(0, 5, 0, n, 5, 2, Stuffs.LOG); Stand b = of(t, j); b.settle(); System.out.println("  a log deck over " + (n - 1) + ": " + b.lost() + " of " + b.n + " cannot stand"); }
        }
    }
}
