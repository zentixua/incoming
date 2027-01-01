package ua.zentix.destruction.law;

import java.util.*;

/** Where the proof "as found" runs out of its 200 rounds, and what a great spare lets hang. */
final class Long {
    static void say(String what, Site w, int... b) {
        long z = System.nanoTime();
        Stand s = w.stand();
        double ms = (System.nanoTime() - z) / 1e6;
        String p = Why2.proven(s);
        int c = 0;
        if (b.length > 0) { for (int i = 0; i < s.n; i++) if (s.x[i] >= b[0] && s.y[i] >= b[1] && s.z[i] >= b[2] && s.x[i] <= b[3] && s.y[i] <= b[4] && s.z[i] <= b[5]) s.here[i] = false; c = s.lost(); }
        String t = Why2.steps(s);
        System.out.printf(Locale.ROOT, "%-64s %5d, %5.0f ms: %s; %s%s%n", what, s.n, ms, p, b.length == 0 ? "untouched:" : c + " taken:", t.length() > 90 ? t.substring(0, 90) + "..." : t);
    }
    public static void main(String[] a) {
        Stuff S = Site.S, B = Site.B, L = Site.L, C = Site.C, K = Site.K, R = Site.R;
        for (Stuff q : new Stuff[]{S, B, K, L, C}) for (int n : new int[]{60, 120, 200, 300, 600}) say("straight walk 1 wide of " + q.name() + ", one foot, long " + n, new Site().set(0, 0, 0, q).box(0, 1, 0, n, 1, 0, q));
        for (int n : new int[]{200, 300, 600}) say("sky rail 3 wide of stone, from a hill, long " + n, new Site().box(0, 0, 0, 2, 20, 2, S).box(0, 21, 0, n, 21, 2, S));
        for (int n : new int[]{200, 400, 600}) say("the same held at both ends " + n, new Site().box(0, 0, 0, 2, 20, 2, S).box(n - 2, 0, 0, n, 20, 2, S).box(0, 21, 0, n, 21, 2, S));
        for (int n : new int[]{60, 200}) say("stone chain hung " + n + " long from a beam", new Site().box(0, 0, 0, 0, n + 1, 0, C).box(0, n + 2, 0, 2, n + 2, 0, C).box(2, 1, 0, 2, n + 1, 0, S));
        for (int n : new int[]{40, 120}) say("dirt pillar " + n, new Site().box(0, 0, 0, 0, n, 0, Site.E));
        // glass walk: spiral ramp of one block steps round a shaft, 1 wide, 60 high, no post
        int x = 0, z = 0, y = 0; Site s = new Site().set(0, 0, 0, S); int[][] d = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};
        for (int k = 0; k < 40; k++) for (int q = 0; q < 8; q++) { x += d[k % 4][0]; z += d[k % 4][1]; y += q % 2; s.set(x, y, z, S); }
        say("free spiral ramp 1 wide, 9x9, 160 high, on its first block", s);
        // spare: a stone hall roof over a thin post; then the post is asked to hold more
        for (int r : new int[]{4, 8, 16}) { s = new Site().set(0, 1, 0, Site.T).set(0, 0, 0, S).box(-r, 2, -r, r, 2, r, S); say("stone plate of radius " + r + " on one torch", s);
            say("  a stone tower of 5x5x30 beside on feet, they mined, hangs on it", new Site().set(0, 1, 0, Site.T).set(0, 0, 0, S).box(-r, 2, -r, r, 2, r, S).box(-2, 3, -2, 2, 33, 2, S).box(-2, 0, -2, -2, 1, 2, S).box(2, 0, -2, 2, 1, 2, S), -2, 0, -2, -1, 1, 2); }
    }
}
