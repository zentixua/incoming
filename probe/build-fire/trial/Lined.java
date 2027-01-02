package ua.zentix.fire.law;
/** F3, F4: a room of 3 x 4, so high, a door 1 x 2, a burner in the corner: walls, ceiling. Full: 600 C under the ceiling. args: step, high, burner kW (0: a heap of wood instead). */
final class Lined {
    public static void main(String[] a) {
        double dt = Double.parseDouble(a[0]); int high = Integer.parseInt(a[1]); double kw = Double.parseDouble(a[2]), fast = 0;
        for (Stuff[] w : new Stuff[][]{{Stuff.BOARDS, Stuff.STONE}, {Stuff.BOARDS, Stuff.BOARDS}, {Stuff.STONE, Stuff.BOARDS}, {Stuff.STONE, Stuff.STONE}}) {
            Lot l = new Lot().box(3, high, 4, w[0], w[1], Stuff.STONE);
            l.put(1, 1, -1, Stuff.AIR).put(1, 2, -1, Stuff.AIR);
            if (kw == 0) { l.put(1, 1, 2, Stuff.BOARDS); }
            Burning f = l.start(5, 1);
            double full = -1, most = 0; StringBuilder b = new StringBuilder();
            if (kw > 0) f.burner(0, 1, 3, 1e3 * kw); else f.light(1, 1, 2, 0);
            for (l.t = 0; l.t < 1200; l.t += dt) {
                if (kw > 0 && l.t >= 600) f.burner(0, 1, 3, 3e3 * kw);
                f.step(dt);
                double k = l.top(); most = Math.max(most, k);
                if (full < 0 && k > 600) full = l.t;
                if (Math.abs(l.t % 120 - 60) < dt / 2 && l.t < 1000) b.append(String.format(" %.0f:%.0f/%d", l.t, k, l.burning()));
            }
            System.out.printf("walls %s, ceiling %s: full after %.0f s, warmest %.0f C; s:C/blocks%s%n", w[0], w[1], full, most, b);
        }
    }
}
