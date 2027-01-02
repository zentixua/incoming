package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/** The smallest buildings that show what a miss of {@link Exam} shows. Made after its first run: they explain, they are no exam. */
final class Small {
    static final Stuff B = Stuffs.BOARDS, L = Stuffs.LOG, K = Stuffs.BRICK, S = Stuffs.MASONRY, C = Stuffs.CONCRETE, O = Stuff.AIR;

    static String lose(Town t, Real.Event e, int[]... of) {
        List<int[]> at = Real.blocks(t);
        Set<Long> g = Exam.lost(t, at, e);
        StringBuilder s = new StringBuilder(g.size() + " of " + at.size());
        for (int[] b : of) s.append(", ").append(at.stream().filter(p -> Real.in(b, p) && g.contains(Town.key(p[0], p[1], p[2]))).count()).append(" of ").append(at.stream().filter(p -> Real.in(b, p)).count());
        return s.toString();
    }

    /** The longest span that stands, when what is under it is taken out of a wall {@code deep} high. */
    static int longest(Stuff s, int deep) {
        int n = 1;
        for (; n < 70; n++) { int k = n + 1; if (Exam.lost(new Town().box(0, 0, 0, k + 1, 2 + deep, 0, s), Real.blocks(new Town().box(0, 0, 0, k + 1, 2 + deep, 0, s)), new Real.Take(Real.box(1, 0, 0, k, 2, 0))).size() > k / 2) return n; }
        return n;
    }

    /** A floor of {@code stuff}, 3 wide, over {@code span} between two end walls, and on its middle a brick wall {@code high}; the wall that stood under that is taken. */
    static Town loaded(Stuff floor, int span, int high) {
        int m = (span + 1) / 2;
        return new Town().box(0, 0, 0, 0, 2, 2, K).box(span + 1, 0, 0, span + 1, 2, 2, K).box(m, 0, 0, m, 2, 2, K).box(0, 3, 0, span + 1, 3, 2, floor).box(m, 4, 0, m, 3 + high, 2, K);
    }

    public static void main(String[] a) {
        System.out.println("-- the longest beam that stands, by how deep it is: 1, 2, 4, 8 high");
        for (Stuff s : List.of(K, S, C, B, L)) System.out.println("   " + s.name() + " " + IntStream.of(1, 2, 4, 8).mapToObj(d -> String.valueOf(longest(s, d))).collect(Collectors.joining(", ")));
        System.out.println("-- the longest that stands of a wall 4 high: all brick; its lowest row concrete; its highest row concrete; of one row of concrete alone");
        System.out.println("   " + IntStream.range(0, 4).mapToObj(m -> { int k = 2; for (; k < 70; k++) { Town t = new Town().box(0, 0, 0, k + 1, 2, 0, K); if (m < 3) t.box(0, 3, 0, k + 1, 6, 0, K); if (m == 1 || m == 3) t.box(0, 3, 0, k + 1, 3, 0, C); if (m == 2) t.box(0, 6, 0, k + 1, 6, 0, C); if (Exam.lost(t, Real.blocks(t), new Real.Take(Real.box(1, 0, 0, k, 2, 0))).size() > k / 2) break; } return String.valueOf(k - 1); }).collect(Collectors.joining(", ")));
        System.out.println("-- a brick wall on the middle of a floor, what was under it taken: lost, by its height 1, 4, 10, 30");
        for (Stuff s : List.of(B, L, C)) for (int span : new int[]{3, 5, 7}) { int m = (span + 1) / 2; System.out.println("   " + s.name() + " over " + span + ": " + IntStream.of(1, 4, 10, 30).mapToObj(h -> lose(loaded(s, span, h), new Real.Take(Real.box(m, 0, 0, m, 2, 2)))).collect(Collectors.joining("; "))); }
        System.out.println("-- a stone deck on two end walls, 5 high and 5 wide, loses its middle post: all, deck, end walls; by its length");
        for (int n : new int[]{5, 7, 9, 11, 13, 15}) { int m = n / 2; Town t = new Town().box(0, 0, 0, 0, 4, 4, S).box(n - 1, 0, 0, n - 1, 4, 4, S).box(m, 0, 2, m, 4, 2, S).box(0, 5, 0, n - 1, 5, 4, S); System.out.println("   " + n + ": " + lose(t, new Real.Take(Real.box(m, 0, 2, m, 4, 2)), Real.box(1, 5, 0, n - 2, 5, 4), Real.box(0, 0, 0, 0, 4, 4), Real.box(n - 1, 0, 0, n - 1, 4, 4))); }
        System.out.println("-- a bracket of stone n long on a block of stone 3 x 3 x 3: its prop taken; all, block");
        for (int n = 2; n < 8; n++) { Town t = new Town().box(0, 0, 0, 2, 2, 2, S).box(3, 2, 0, 2 + n, 2, 2, S).box(2 + n, 0, 0, 2 + n, 1, 2, S); System.out.println("   " + n + ": " + lose(t, new Real.Take(Real.box(2 + n, 0, 0, 2 + n, 1, 2)), Real.box(0, 0, 0, 2, 2, 2))); }
        System.out.println("-- half the ring on its block 3 x 6 x 3, as if the crown went: all, block");
        { Town r = Real.ring(); System.out.println("   " + lose(r, new Real.Take(Real.box(8, 10, 0, 18, 13, 2), Real.box(10, 0, 0, 18, 9, 2)), Real.box(0, 0, 0, 2, 5, 2))); }
        System.out.println("-- Tadcaster's newer body alone, the same pier taken: all, its two arches");
        { Town t = Real.arches(); t.box(0, 0, 4, 71, 8, 7, O); System.out.println("   " + lose(t, new Real.Take(Real.box(30, 0, 0, 31, 7, 3)), Real.box(22, 0, 0, 39, 8, 3))); }
        System.out.println("-- two rooms of brick side by side, 60 kPa for 0.2 s in one: all, the wall between, the other room");
        { Town t = new Town().box(0, 0, 0, 12, 3, 6, K).box(1, 0, 1, 5, 2, 5, O).box(7, 0, 1, 11, 2, 5, O).box(0, 3, 0, 12, 3, 6, B);
          for (double pa : new double[]{13e3, 30e3, 60e3, 120e3, 240e3}) System.out.println("   " + pa / 1e3 + " kPa: " + lose(t, new Real.Air(new int[][]{Real.box(1, 0, 1, 5, 2, 5)}, new double[]{pa}, .2), Real.box(6, 0, 1, 6, 2, 5), Real.box(7, 0, 0, 12, 3, 6))); }
        System.out.println("-- a brick wall 5 long and 3 high between floors, pressed for 0.2 s: the least kPa that breaks its middle; of boards; of stone");
        for (Stuff s : List.of(K, B, S)) { Town t = new Town().box(0, 0, 0, 6, 3, 6, s).box(1, 0, 1, 5, 2, 5, O); double p = 500; while (p < 1e6 && !Break.breaks(Break.press(t, 3, 1, 0, p, p * .1, 5))) p *= 1.02; System.out.printf(Locale.ROOT, "   %s %.1f%n", s.name(), p / 1e3); }
        System.out.println("-- posts by thickness 1, 2, 3, 4, 6: log 20 high, m/s; stone 12 high, g");
        System.out.println("   " + IntStream.of(1, 2, 3, 4, 6).mapToObj(n -> String.format(Locale.ROOT, "%.1f", Exam.limit(Real.post(L, n, 20), true, null))).collect(Collectors.joining(", ")) + "; " + IntStream.of(1, 2, 3, 4, 6).mapToObj(n -> String.format(Locale.ROOT, "%.3f", Exam.limit(Real.post(S, n, 12), false, null))).collect(Collectors.joining(", ")));
        System.out.println("-- what wind and what shake half a house goes in: m/s, g");
        for (Object[] h : new Object[][]{{"hut of boards 7 x 7", Real.hut(7, 7, B)}, {"cottage", Buildings.cottage()}, {"judges' wood", Cases.wood()}, {"judges' brick, concrete floors", Cases.brick()}, {"judges' stone", Cases.stone()}, {"brick 13 x 9, board floors", Twenty.village(K, B)}, {"brick 13 x 9, concrete floors", Twenty.village(K, C)}, {"stone 6 x 5 of the table", Real.stone(6, 5)}, {"stone 9 x 8", Real.stone(9, 8)}}) System.out.printf(Locale.ROOT, "   %s: %.0f m/s, %.2f g%n", h[0], Exam.limit((Town) h[1], true, null), Exam.limit((Town) h[1], false, null));
    }
}
