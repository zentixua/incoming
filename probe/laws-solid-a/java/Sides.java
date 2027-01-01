package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/** Does the side of a push count, against sums by hand. A push grows evenly over 20 s (masts: 12 s a block of height, for they go slowly) until something is lost; what it was then. */
final class Sides {
    interface Push { void at(Bear b, double k); }
    static double bears(Town t, double top, Push p) { return bears(t, top, p, 20); }
    static double bears(Town t, double top, Push p, double in) {
        Bear b = new Bear(t, Look.blocks(t));
        while (b.time < in) { p.at(b, top * b.time / in); b.turn(); if (!b.fell.isEmpty()) return top * b.time / in; }
        return Double.NaN;
    }
    static Push wind(int dx, int dz, java.util.function.IntPredicate... only) { return (b, k) -> { for (int i = 0; i < b.n; i++) { boolean face = b.at2(b.x[i] - dx, b.y[i], b.z[i] - dz) < 0; b.outer[3 * i] = face ? k * dx : 0; b.outer[3 * i + 2] = face ? k * dz : 0; } }; }
    static Town storeys(int how) {
        Town t = Scenes.storeys();
        for (int s = 0; s < 5; s++) for (int z : new int[]{0, 10}) for (int k = 1; k <= 4; k++) {
            int y = 5 * s;
            if (how == 1) { t.set(5 + k, y + k - 1, z, Stuffs.CONCRETE); if (k < 4) t.set(5 + k, y + k, z, Stuffs.CONCRETE); }
            if (how == 2) t.box(5 + k, y, z, 5 + k, y + 3, z, Stuffs.CONCRETE);
        }
        return t;
    }
    public static void main(String[] a) {
        List<Supplier2> jobs = new ArrayList<>();
        for (int h : new int[]{3, 6, 12, 24, 48}) jobs.add(() -> {
            Town t = new Town().box(0, 0, 0, 0, h - 1, 0, Stuffs.LOG);
            double mg = Stuffs.LOG.mass() * 9.81, m = Bear.strength(Stuffs.LOG) / 2, top = 4 * m / h / h, got = bears(t, top, wind(1, 0), 12 * h), hand = (m + h * mg * .5) * 2 / h / h;
            return String.format(Locale.ROOT, "mast of logs %2d high in the wind: %.0f Pa; by hand, strength and its weight on the edge: %.0f to %.0f", h, got, 2 * m / h / h, hand);
        });
        Town plain = new Town().box(0, 0, 0, 16, 5, 0, Stuffs.BRICK), ribs = new Town().box(0, 0, 0, 16, 5, 0, Stuffs.BRICK);
        for (int x = 0; x <= 16; x += 4) ribs.box(x, 0, 1, x, 3, 2, Stuffs.BRICK);
        for (Object[] o : new Object[][]{{"free wall 17 x 6, across", plain, 0, 1}, {"along", plain, 1, 0}, {"with ribs behind, from the front", ribs, 0, 1}, {"from behind", ribs, 0, -1}, {"along", ribs, 1, 0}}) jobs.add(() -> String.format(Locale.ROOT, "%s: %.0f Pa on every open face", o[0], bears((Town) o[1], (int) o[2] != 0 ? 150000 : 20000, wind((int) o[2], (int) o[3]))));
        for (int k = 0; k < 3; k++) { int how = k; jobs.add(() -> String.format(Locale.ROOT, "five storeys pushed by their own mass, %s: %.2f g", new String[]{"bare", "stairs of blocks as braces", "walls in one bay"}[how], bears(storeys(how), 3, (b, g) -> b.shakeX = g * 9.81))); }
        for (Stuff s : new Stuff[]{Stuffs.BRICK, Stuffs.CONCRETE, Stuffs.BOARDS, Stuffs.LOG}) jobs.add(() -> {
            // a deck out of a wall, propped at its end; the prop goes at once
            double m = Bear.strength(s) / 2, w = s.mass() * 9.81;
            int most = 0;
            for (int l = 2; l < 20; l++) {
                Town t = new Town().box(0, 0, 0, 2, 12, 2, Stuffs.FIRM).box(3, 9, 1, 2 + l, 9, 1, s).box(2 + l, 0, 1, 2 + l, 8, 1, s);
                Bear b = new Bear(t, Look.blocks(t));
                for (int i = 0; i < b.n; i++) if (b.x[i] == 2 + l && b.y[i] < 9) b.take(i);
                b.run(.5, 20);
                if (b.fell.isEmpty()) most = l; else break;
            }
            return String.format(Locale.ROOT, "arm of %s that lives through the loss of its prop: %d blocks; by hand at rest %.1f, if the load counts twice %.1f", s.name(), most, Math.sqrt(2 * m / w), Math.sqrt(m / w));
        });
        jobs.parallelStream().map(Supplier2::get).toList().forEach(System.out::println);
    }
    interface Supplier2 { String get(); }
}
