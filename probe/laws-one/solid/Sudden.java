package ua.zentix.destruction.law;
import java.util.*;
/** The examiner of the third round: a beam on posts at both ends and one in the middle; the middle post is lost at once. At rest, at the far end of the swing, in time. */
final class Sudden {
    static void one(String name, Town t, java.util.function.Predicate<int[]> cut) {
        List<int[]> at = Trial.blocks(t), take = at.stream().filter(cut).toList();
        Timed d = new Timed(t, at, 1 / 60.0, 1e-4); Solid s = new Solid(t, at, 1);
        System.arraycopy(d.s.q, 0, s.q, 0, s.q.length);
        for (int j = 0; j < 3; j++) System.arraycopy(d.s.proven[j], 0, s.proven[j], 0, s.faces);
        double before = s.worst();
        for (int[] b : take) s.take(s.at(b[0], b[1], b[2]));
        List<Integer> loose = new ArrayList<>(); s.release(loose); s.solve(1e-4);
        double worst = s.worst();
        double[] now = s.q.clone();
        for (int j = 0; j < now.length; j++) if (s.here[j / 6]) s.q[j] = 2 * now[j] - d.s.q[j];
        double swing = Math.max(worst, s.worst());
        for (int[] b : take) d.s.take(d.s.at(b[0], b[1], b[2]));
        d.run(1e-4, .4, 6);
        System.out.printf(Locale.ROOT, "%s: %d blocks, %d taken; at rest worst %.3f, swing %.3f, cut off %d; in time fell %d %s%n", name, at.size(), take.size(), worst, swing, loose.size(), d.fell.size(), swing <= 1 && loose.size() != d.fell.size() ? "SWING WRONG" : "");
    }
    public static void main(String[] a) {
  Timed.levels = true;
  double[][] c = {{28,1.01},{28,1.02},{28,1.035},{34,1.57},{34,1.6},{34,1.65},{34,1.72},{34,1.85},{44,2.75},{44,2.85},{44,3},{44,3.3},{24,.74},{24,.76}};
  for (double[] q : c) { int l = (int) q[0]; Solid.strength = q[1]; int m = l / 2;
    Town u = new Town().box(0, 0, 0, 1, 5, 2, Stuffs.BRICK).box(l, 0, 0, l + 1, 5, 2, Stuffs.BRICK).box(m, 0, 0, m, 5, 2, Stuffs.BRICK).box(0, 6, 0, l + 1, 7, 2, Stuffs.BRICK);
    one(String.format(Locale.ROOT, "strength %.3f brick deck, span %d", q[1], l), u, b -> b[0] == m && b[1] < 6); }
  // brick arm that hung from a prop at its tip, thick; and logs at full strength
  for (int l : new int[]{34, 35, 36}) { Solid.strength = 1; int m = l / 2;
    Town u = new Town().box(0, 0, 0, 1, 5, 2, Stuffs.BRICK).box(l, 0, 0, l + 1, 5, 2, Stuffs.BRICK).box(m, 0, 0, m, 5, 2, Stuffs.BRICK).box(0, 6, 0, l + 1, 6, 2, Stuffs.LOG);
    one("full strength, log deck, span " + l, u, b -> b[0] == m && b[1] < 6); }
  for (int l = 8; l <= 14; l++) { Solid.strength = 1; int L = l;
    Town u = new Town().box(0, 0, 0, 2, 9, 2, Stuffs.BRICK).box(3, 6, 0, l + 2, 7, 2, Stuffs.BRICK).box(l + 2, 0, 0, l + 2, 5, 2, Stuffs.BRICK);
    one("full strength, brick arm of " + l + ", its prop lost", u, b -> b[0] == L + 2 && b[1] < 6); }
}}
