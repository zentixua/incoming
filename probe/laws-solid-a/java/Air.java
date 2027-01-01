package ua.zentix.destruction.law;
import java.util.*;
/** Examiner: a build in the air cut into two equal halves; the same turned and mirrored. And a shift far over the world. */
final class Air { public static void main(String[] a) {
    Town t = new Town().box(0, 20, 0, 8, 20, 4, Stuffs.BRICK).box(0, 21, 0, 8, 23, 0, Stuffs.BRICK); List<int[]> at = Look.blocks(t);
    for (int k = 0; k < 8; k++) { Town u = new Town(); List<int[]> ut = new ArrayList<>(); for (int[] b : at) { int[] w = Sharp.turn(b, k); u.set(w[0], w[1], w[2], t.at(b[0], b[1], b[2])); ut.add(w); }
        Bear b = new Bear(u, ut); for (int[] p : at) if (p[0] == 4) { int[] w = Sharp.turn(p, k); b.take(b.at(w[0], w[1], w[2])); } b.run(.5, 20);
        int left = 0, right = 0; for (int i = 0; i < b.n; i++) if (!b.here[i]) for (int[] p : at) { int[] w = Sharp.turn(p, k); if (w[0] == b.x[i] && w[1] == b.y[i] && w[2] == b.z[i]) { if (p[0] < 4) left++; if (p[0] > 4) right++; } }
        System.out.println("turn " + k + ": of the half x<4 fall " + left + ", of the half x>4 fall " + right); }
    for (int[] d : new int[][]{{0, 0}, {300, 0}, {-3000, -3000}, {0, -5000}, {-5000, 0}, {10000000, 0}, {0, 2000000}}) { Town h = Scenes.home(1), u = new Town(); List<int[]> ut = new ArrayList<>(); for (int[] b : Look.blocks(h)) { u.set(b[0] + d[0], b[1], b[2] + d[1], h.at(b[0], b[1], b[2])); ut.add(new int[]{b[0] + d[0], b[1], b[2] + d[1]}); }
        try { Bear p = new Bear(u, ut); for (int i = 0; i < p.n; i++) if (p.x[i] - d[0] <= 8 && p.y[i] < 4) p.take(i); p.run(.5, 20); System.out.println("brick home moved by " + Arrays.toString(d) + ": joints " + p.m + ", left half of its foot gone: fall " + p.fell.size()); } catch (Throwable e) { System.out.println("moved by " + Arrays.toString(d) + ": " + e); } } } }
