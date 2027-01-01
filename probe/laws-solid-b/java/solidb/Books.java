package solidb;

import static ua.zentix.base.api.Material.*;
import ua.zentix.base.api.Material;

/** The law against sums by hand: an arm, a beam, a plate, a hanging chain, a wall in a wind; the load at which the first block lets go. */
final class Books {
    interface Case { Site make(double load); }

    static double limit(Case c) {
        double lo = 0, hi = 1;
        while (c.make(hi).fall().lost() == 0 && hi < 1e6) { lo = hi; hi *= 2; }
        for (int i = 0; i < 14; i++) { double at = (lo + hi) / 2; if (c.make(at).fall().lost() == 0) lo = at; else hi = at; }
        return (lo + hi) / 2;
    }

    /** Blocks held at the edge of a sheet, a steady push on all others. */
    static Site sheet(int w, int h, boolean sides, Material m, double kPa) {
        Site t = new Site().box(0, 0, 0, w + 1, h + 1, 0, m).found();
        for (int i = 0; i < t.s.n; i++) {
            boolean rim = t.s.y[i] == 0 || t.s.y[i] == h + 1 || sides && (t.s.x[i] == 0 || t.s.x[i] == w + 1);
            if (!sides && (t.s.x[i] == 0 || t.s.x[i] == w + 1)) t.s.here[i] = false;
            t.s.held[i] = rim;
            if (!rim) t.s.push[3 * i + 2] = kPa;
        }
        return t;
    }

    public static void main(String[] a) {
        double M = Site.turnsAt(BRICK);
        say("brick wall held at foot and head, 3 blocks free, kPa", limit(q -> sheet(8, 3, false, BRICK, q)), 16 * M / 9);
        say("the same, 6 free", limit(q -> sheet(8, 6, false, BRICK, q)), 16 * M / 36);
        // a square plate held all round: 42.85 M / L2 (Fox 1974), yield lines give up to 48 without corner fans
        say("brick plate 5 x 5 held all round", limit(q -> sheet(5, 5, true, BRICK, q)), 42.85 * M / 25);
        say("brick plate 9 x 9 held all round", limit(q -> sheet(9, 9, true, BRICK, q)), 42.85 * M / 81);
        say("free wall of brick 4 high, wind across", limit(q -> new Site().box(0, 0, 0, 10, 3, 0, BRICK).found().wind(0, 1, q * 1000)), 2 * M / 16);
        double plain = limit(q -> Homes.barn(false).found().wind(1, 0, q * 1000)), braced = limit(q -> Homes.barn(true).found().wind(1, 0, q * 1000));
        say("barn in a wind along its rows, kPa: braced against plain", braced, plain);
        say("the same in g of a shake", limit(q -> Homes.barn(true).found().shake(q, 0)), limit(q -> Homes.barn(false).found().shake(q, 0)));
        say("heavy roof on log posts, shake in g: braced against plain", limit(q -> Homes.frame(true).found().shake(q, 0)), limit(q -> Homes.frame(false).found().shake(q, 0)));
        say("the same shaken across the braces", limit(q -> Homes.frame(true).found().shake(0, q)), limit(q -> Homes.frame(false).found().shake(0, q)));
        say("free wall, kPa: along against across", limit(q -> Homes.wall(false).found().wind(1, 0, q * 1000)), limit(q -> Homes.wall(false).found().wind(0, 1, q * 1000)));
        say("free wall across, kPa: ribs against none", limit(q -> Homes.wall(true).found().wind(0, 1, q * 1000)), limit(q -> Homes.wall(false).found().wind(0, 1, q * 1000)));
        for (Material m : new Material[]{BOARDS, BRICK, MASONRY, CONCRETE, ROCK}) {
            int far = 0;
            for (int n = 1; n < 20; n++) { Site t = new Site().box(0, 0, 0, 0, 3, 4, FIRM).box(1, 3, 0, n, 3, 4, m).found(); if (!t.proved) break; far = n; }
            say("longest arm of " + m.name() + ", blocks", far, Math.floor(Math.sqrt(2 * Site.turnsAt(m) / (m.mass() * .00981))));
        }
    }

    static void say(String what, double got, double book) { System.out.println(String.format(java.util.Locale.ROOT, "%-58s law %7.2f  by hand %7.2f", what, got, book)); }
}
