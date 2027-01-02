package ua.zentix.fire.law;
/** The tests' wooden house: day (1, 72), step, seconds, how often told. */
final class House {
    public static void main(String[] a) {
        double day = Double.parseDouble(a[0]), dt = Double.parseDouble(a[1]), end = Double.parseDouble(a[2]), every = Double.parseDouble(a[3]);
        Lot l = new Lot();
        for (var e : new Yard().house(0, 0).blocks.entrySet()) l.blocks.put(e.getKey(), e.getValue());
        Burning f = l.start(7, day);
        f.light(11, 0, 5, 0); f.light(11, 0, 6, 0);
        long t0 = System.nanoTime(); double next = every; double out = 0;
        while (l.t < end && l.burning() > 0) { f.step(dt); l.t += dt; if (l.burning() > 0) out = l.t; if (l.t >= next) { java.util.Map<Stuff, int[]> m = new java.util.TreeMap<>(); for (Cell c : f.cells()) if (c.stage() == Cell.Stage.BURNS) { int[] v = m.computeIfAbsent(c.stuff, k -> new int[6]); v[0]++; v[1] += (int) (100 * c.fuel); v[2] += (int) (100 * c.air); v[3] += c.free; v[4] += (int) (c.on / 100); v[5] += (int) (100 * c.cover); }
            StringBuilder b = new StringBuilder(); m.forEach((k, v) -> b.append(String.format(" %s %d: fuel %.2f air %.2f faces %.1f on %.1f cover %.2f;", k, v[0], v[1] / 100. / v[0], v[2] / 100. / v[0], v[3] / 1. / v[0], v[4] / 10. / v[0], v[5] / 100. / v[0])));
            System.out.println(l.state() + b); next += every; } }
        long st = 0, ro = 0; for (Halls.Hall h : f.halls().all) { st += h.air.steps; ro += h.air.rounds; } java.util.TreeMap<Integer, long[]> by = new java.util.TreeMap<>(); System.out.printf("air steps %d rounds %d; ", Draft.STEPS, Draft.ROUND); System.out.printf("out %.0f s, fuel %d, first gone %.0f s; burnt %.1f GJ, rooms %.1f, day %.1f; %.0f ms%n", out, l.fuel(), l.firstGone, f.burnt / 1e9, f.indoors / 1e9, f.byDay / 1e9, (System.nanoTime() - t0) / 1e6);
    }
}
