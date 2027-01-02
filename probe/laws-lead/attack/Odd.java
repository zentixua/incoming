package ua.zentix.destruction.law;

import java.util.*;

/** Hand-made cases, one line each. */
final class Odd {
    static final Stuff B = Site.B, L = Site.L, K = Site.K, S = Site.S, C = Site.C, G = Site.G, F = Site.F, T = Site.T, E = Site.E, M = Site.M, V = Site.V, W = Site.W, X = Stuffs.FIRM;

    static int say(String what, Site w, int[]... take) { return say(what, w, false, take); }
    /** Takes the boxes one by one; {@code anew}: the building is looked at afresh before each. */
    static int say(String what, Site w, boolean anew, int[]... take) {
        Stand s = w.stand();
        int n = s.n, taken = 0, fell = 0;
        StringBuilder b = new StringBuilder();
        for (int[] k : take) {
            int was = s.lost();
            int c = 0;
            for (int i = 0; i < s.n; i++) if (s.here[i] && s.x[i] >= k[0] && s.y[i] >= k[1] && s.z[i] >= k[2] && s.x[i] <= k[3] && s.y[i] <= k[4] && s.z[i] <= k[5]) { s.here[i] = false; c++; }
            s.settle();
            int l = s.lost() - was - c;
            taken += c; fell += l;
            b.append(" -").append(c).append(l > 0 ? " falls " + l : " ok");
            if (anew) { Site q = new Site(); for (int y = -12; y < 0; y++) for (int x = -12; x < 60; x++) for (int z = -12; z < 60; z++) if (w.t.at(x, y, z).form() == Stuff.Form.VOID) q.t.set(x, y, z, Stuff.AIR); for (int i = 0; i < s.n; i++) if (s.here[i]) q.set(s.x[i], s.y[i], s.z[i], s.stuff[i]); else if (s.y[i] < 0) q.t.set(s.x[i], s.y[i], s.z[i], Stuff.AIR); w = q; s = w.stand(); }
        }
        double kg = 0; int left = 0;
        for (int i = 0; i < s.n; i++) if (s.here[i]) { left++; kg += s.stuff[i].mass(); }
        float[] sp = new float[1];
        System.out.printf(Locale.ROOT, "%-66s %5d blocks, %d taken, %d fell, %d left (%.0f t)  [%s ]%n", what, n, taken, fell, left, kg / 1000, b.length() > 160 ? b.substring(0, 160) : b);
        return fell;
    }
    static int[] b(int... v) { return v; }

    /** Every block but what is in the box: what goes. */
    public static void main(String[] a) {
        int[] far = b(50, 50, 50, 50, 50, 50);
        System.out.println("-- iron and obsidian (Form.FIRM, bend 0: a joint pulled bears 0)");
        for (Stuff q : new Stuff[]{M, X}) {
            Site w = new Site().box(0, 0, 0, 8, 4, 8, K).box(1, 0, 1, 7, 4, 7, Site.O).box(0, 5, 0, 8, 5, 8, B).box(4, 4, 4, 4, 4, 4, q);
            say("room, one " + q.name() + " block under its ceiling, nothing touched", w, far);
            say("  the same, a far torch mined", new Site().box(0, 0, 0, 8, 4, 8, K).box(1, 0, 1, 7, 4, 7, Site.O).box(0, 5, 0, 8, 5, 8, B).box(4, 4, 4, 4, 4, 4, q).set(7, 0, 7, T), b(7, 0, 7, 7, 0, 7));
            say("two rooms on, " + q.name() + " 2 under a stone ceiling", new Site().box(0, 0, 0, 16, 4, 8, K).box(1, 0, 1, 7, 4, 7, Site.O).box(9, 0, 1, 15, 4, 7, Site.O).box(0, 5, 0, 16, 5, 8, S).box(4, 3, 4, 4, 4, 4, q), far);
        }
        System.out.println("-- floating things");
        Site w = Site.all().get("islands-even");
        say("two even islands, bridge; one grass block dug at the rim", w, b(0, 32, 0, 0, 32, 0));
        say("  islands, the smaller: one dug", Site.all().get("islands"), b(23, 32, 0, 23, 32, 0));
        say("  islands, bridge cut", Site.all().get("islands"), b(12, 32, 3, 12, 32, 4));
        say("sky base 9x9 and 8x9 of stone, walk cut by one", Site.all().get("skybase"), b(12, 30, 4, 12, 30, 4));
        say("  one bridge block nearer", Site.all().get("skybase"), b(9, 30, 4, 9, 30, 4));
        say("floating island, a tower of 30 t on a plank that sticks out 3", new Site().box(0, 30, 0, 8, 33, 8, E).box(9, 33, 4, 11, 33, 4, B).box(11, 34, 4, 11, 80, 4, S), far);
        System.out.println("-- heavy on little: what stood on its own feet is left on a beam");
        for (int h : new int[]{5, 15, 40}) for (Stuff q : new Stuff[]{B, L, S}) {
            w = new Site().box(0, 0, 0, 0, 8, 2, K).box(-4, 0, 0, 0, 0, 2, K).box(1, 8, 1, 2, 8, 1, q).box(3, 0, 1, 3, 8 + h, 1, S);
            say("stone post of " + h + " beside a brick wall, joined by 2 " + q.name() + "; its foot mined", w, b(3, 0, 1, 3, 7, 1));
        }
        w = new Site().box(0, 0, 0, 4, 8, 4, S).box(5, 8, 2, 6, 8, 2, B).box(7, 0, 0, 11, 12, 4, S);
        say("two stone towers full 5x5, a plank between; the second's foot mined", w, b(7, 0, 0, 11, 6, 4));
        w = new Site().box(0, 0, 0, 4, 8, 4, S).box(5, 8, 2, 6, 8, 2, L).box(7, 0, 0, 11, 9, 4, S);
        say("the same with a log, second tower less high", w, b(7, 0, 0, 11, 6, 4));
        w = new Site().box(0, 0, 0, 2, 0, 20, S).box(0, 1, 0, 2, 6, 20, S);
        say("rampart 21 long, its foot mined but for 1 block at one end", w, b(0, 0, 1, 2, 0, 20));
        say("rampart 21 long, its foot mined but for the first 3 rows", w, b(0, 0, 3, 2, 0, 20));
        say("rampart 21 long, its foot mined but for 1 block at each end", w, b(0, 0, 1, 2, 0, 19));
        w = new Site().box(0, 0, 0, 10, 0, 10, T).box(0, 1, 0, 10, 1, 10, S);
        say("a stone floor on 121 torches, all but one taken", w, b(0, 0, 0, 10, 0, 9), b(0, 0, 10, 9, 0, 10));
        w = new Site().box(0, 0, 0, 0, 0, 0, T).box(0, 1, 0, 0, 30, 0, S).box(1, 0, 0, 1, 30, 0, S);
        say("a stone post 30 high on a torch, beside one on ground that is mined", w, b(1, 0, 0, 1, 30, 0));
        w = new Site().box(0, 0, 0, 0, 0, 0, G).box(0, 1, 0, 0, 30, 0, S).box(1, 0, 0, 1, 30, 0, S);
        say("the same on glass", w, b(1, 0, 0, 1, 30, 0));
        System.out.println("-- one by one, the building looked at afresh each time, against all at once");
        List<int[]> col = new ArrayList<>();
        w = new Site().box(0, 0, 0, 6, 12, 6, S).box(1, 0, 1, 5, 12, 5, Site.O);
        for (int x = 0; x <= 6; x++) for (int z = 0; z <= 6; z++) if ((x % 6 == 0 || z % 6 == 0) && !(x == 0 && z == 0)) col.add(b(x, 0, z, x, 0, z));
        col.sort(Comparator.comparingInt(p -> -p[0] * p[0] - p[2] * p[2]));
        int[][] one = col.toArray(new int[0][]);
        say("stone tower 7x7x13, foot mined but one corner: one by one afresh", w, true, one);
        say("  one by one, one look", w, false, one);
        say("  but one corner, at once", w, b(1, 0, 0, 6, 0, 6), b(0, 0, 1, 0, 0, 6));
        List<int[]> row = new ArrayList<>();
        for (int x = 19; x >= 1; x--) row.add(b(x, 0, 0, x, 3, 0));
        w = new Site().box(0, 0, 0, 20, 4, 0, B);
        say("board wall 21 long with a top beam, undermined from its end, afresh", new Site().box(0, 0, 0, 19, 4, 0, B), true, row.toArray(new int[0][]));
        say("  one look", new Site().box(0, 0, 0, 19, 4, 0, B), false, row.toArray(new int[0][]));
        System.out.println("-- edges only, and nothing in between");
        w = new Site(); for (int y = 0; y < 12; y++) w.set(y % 2, y, 0, S);
        say("a zigzag post touching along edges; its foot mined", w, b(0, 0, 0, 0, 0, 0));
        w = new Site().box(0, 0, 0, 6, 0, 6, S); for (int x = 0; x < 7; x++) for (int y = 1; y < 8; y++) for (int z = 0; z < 7; z++) if ((x + y + z) % 2 == 0) w.set(x, y, z, S);
        say("3D chequerboard on a floor, one of the middle mined", w, b(3, 3, 2, 3, 3, 2));
        w = new Site().box(0, 0, 0, 0, 5, 0, L).box(1, 6, 0, 8, 6, 0, B);
        say("beam that touches its post by an edge, post's foot mined", w, b(0, 0, 0, 0, 0, 0));
        w = new Site().box(0, 0, 0, 3, 3, 3, L).box(4, 4, 4, 7, 7, 7, S);
        say("stone cube that touches another by a corner; the lower one mined away", w, b(0, 0, 0, 3, 3, 3));
    }
}
