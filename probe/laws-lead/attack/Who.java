package ua.zentix.destruction.law;

import java.util.*;

/** Of the turned cases that differ: is it the push or the law of standing. And the small checks left over. */
final class Who {
    public static void main(String[] a) {
        who("crane2", new int[]{1, 16, 2}, 18, 3, false, 10, 19, false);
        who("cabin", new int[]{6, 0, 1}, 5, 1, false, 4, 16, true);
        who("ship", new int[]{23, 1, 1}, 4, 1, false, 23, 2, true);
        Stuff K = Site.K, B = Site.B, O = Site.O;
        for (int hole = 0; hole < 2; hole++) {
            Site h = new Site().box(0, 0, 0, 8, 3, 8, K).box(1, 0, 1, 7, 3, 7, O).box(0, 4, 0, 8, 4, 8, B).box(4, 0, 0, 4, 1, 0, O);
            if (hole == 1) h.set(4, 4, 4, O);
            Air.say(hole == 1 ? "hut, one hole in the roof right over the charge" : "hut, whole roof", h, new int[]{4, 0, 4}, 1, 4);
            if (hole == 1) Air.say("  charge one block beside the hole", h, new int[]{5, 0, 4}, 1, 4);
        }
        for (int high : new int[]{6, 9}) for (int top = high - 6; top < high; top++) {
            Site s = new Site().box(0, 0, 0, 14, high - 1, 0, K);
            if (top > 0) for (int x : new int[]{1, 7, 13}) for (int k = 1; k <= top; k++) s.set(x, top - k, k, Site.L);
            System.out.printf("brick wall 15 x %d, log struts of 45 degrees meeting it at y %d: goes over at %.0f Pa, shake %.2f g%n", high, top, Push.wind(s, 4), Push.shake(s, 4));
        }
    }
    static void who(String n, int[] c, double kg, int turns, boolean mirror, int dx, int dz, boolean joined) {
        Site w = Site.all().get(n), m = w.moved(turns, mirror, dx, dz);
        int[] c2 = Site.move(c, turns, mirror, dx, dz);
        Stand s = w.stand(), t = m.stand();
        boolean[] b, d; Stand.Push[] p, q;
        if (joined) { Joined x = new Joined(w.t, s, c, kg, 1), y = new Joined(m.t, t, c2, kg, 1); b = x.broken; d = y.broken; p = new Stand.Push[]{x.px, x.pz}; q = new Stand.Push[]{y.px, y.pz}; }
        else { Blast x = new Blast(s, w.t, kg, c[0], c[1], c[2]), y = new Blast(t, m.t, kg, c2[0], c2[1], c2[2]); b = x.broken; d = y.broken; p = new Stand.Push[]{x.px, x.pz}; q = new Stand.Push[]{y.px, y.pz}; }
        int off = 0, push = 0; long most = 0; StringBuilder l = new StringBuilder();
        for (int i = 0; i < s.n; i++) {
            int[] v = Site.move(new int[]{s.x[i], s.y[i], s.z[i]}, turns, mirror, dx, dz);
            int j = t.at(v[0], v[1], v[2]);
            if (b[i] != d[j]) { off++; l.append(" ").append(s.stuff[i].name()).append(s.x[i]).append(",").append(s.y[i]).append(",").append(s.z[i]); }
            long one = Math.abs(p[0].blow[i]) + Math.abs(p[1].blow[i]), two = Math.abs(q[0].blow[j]) + Math.abs(q[1].blow[j]);
            if (one != two) { push++; most = Math.max(most, Math.abs(one - two)); }
        }
        s.blow(b, p); t.blow(d, q);
        System.out.printf("%s turned %d (%s): blocks broken by the push that differ %d, blocks pushed otherwise %d (most %d N s); lost %d and %d;%s%n", n, turns, joined ? "joined" : "stand-in", off, push, most, s.lost(), t.lost(), l);
    }
}
