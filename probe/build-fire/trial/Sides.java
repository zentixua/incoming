package ua.zentix.fire.law;
/** A shut room: which sides burn, by 30 s. */
final class Sides { public static void main(String[] a) { Lot l = new Lot().box(5, 3, 5, Stuff.BOARDS, Stuff.BOARDS, Stuff.STONE); l.put(1, 1, 4, Stuff.BOARDS).put(2, 1, 4, Stuff.BOARDS).put(1, 2, 4, Stuff.BOARDS); Burning f = l.start(3, 1); f.light(1, 1, 4, 0); f.light(2, 1, 4, 0); java.util.Set<Long> seen = new java.util.HashSet<>();
  for (l.t = 0; l.t < 400; l.t += .5) { f.step(.5); for (Cell c : f.cells()) if (c.outer > 0 && seen.add(Place.key(c.x, c.y, c.z)) && seen.size() < 14) System.out.printf("%.0f s: outside %d %d %d, cover %.2f fuel %.3f free %d within %d warmth %.0f heat %.2f%n", l.t, c.x, c.y, c.z, c.cover, c.fuel, c.free, c.within, c.warmth, c.heat);
    if (l.t % 60 == 0) { int in = 0, out = 0; for (Cell c : f.cells()) { if (c.stage() != Cell.Stage.BURNS) continue; if (c.cover > 0) in++; if (c.outer > 0) out++; } System.out.println(l.state() + " in " + in + " out " + out); } } } }
