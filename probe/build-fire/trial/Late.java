package ua.zentix.fire.law;
/** What still burns in the house at a second: args: day, second, how many lines. */
final class Late {
    public static void main(String[] a) {
        Lot l = new Lot(); for (var e : new Yard().house(0, 0).blocks.entrySet()) l.blocks.put(e.getKey(), e.getValue());
        Burning f = l.start(7, Double.parseDouble(a[0])); f.light(11, 0, 5, 0); f.light(11, 0, 6, 0);
        double end = Double.parseDouble(a[1]); int lit = 0; java.util.Map<String, Integer> when = new java.util.TreeMap<>();
        java.util.Set<Long> been = new java.util.HashSet<>();
        for (; l.t < end; l.t += .7) { f.step(.7); for (Cell c : f.alight()) if (been.add(Place.key(c.x, c.y, c.z))) when.merge(String.format("%4d", (int) (l.t / 30) * 30), 1, Integer::sum); }
        System.out.println("newly lit by 30 s: " + when);
        int n = 0; double pace = 0; java.util.Map<Integer, Integer> tenths = new java.util.TreeMap<>();
        for (Cell c : f.cells()) if (c.stage() == Cell.Stage.BURNS && true) { n++; double p = f.pace(c); pace += p; tenths.merge((int) (c.fuel * 10), 1, Integer::sum);
            if (n % Math.max(1, Integer.parseInt(a[2])) == 0) System.out.printf(c.stuff + " %d %d %d fuel %.2f cover %.2f air %.2f free %d within %d on %.1f pace %.0f wet %.2f%n", c.x, c.y, c.z, c.fuel, c.cover, c.air, c.free, c.within, c.on / 1e3, p, c.wet); }
        System.out.println(n + " boards, mean pace " + pace / n + ", by tenth of fuel " + tenths);
    }
}
