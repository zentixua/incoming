package ua.zentix.fire.law;
/** What a ruin keeps warm: seconds after which it is asked. */
final class Cold { public static void main(String[] a) { Lot l = new Lot(); for (var e : new Yard().house(0, 0).blocks.entrySet()) l.blocks.put(e.getKey(), e.getValue());
  Burning f = l.start(7, 72); f.light(11, 0, 5, 0); f.light(11, 0, 6, 0); for (; l.t < Double.parseDouble(a[0]); l.t += .7) f.step(.7);
  System.out.println(l.state() + " active " + f.active().size() + " lives " + f.lives()); int n = 0;
  for (Halls.Hall h : f.halls().all) { System.out.printf("hall %d cells %d pieces, %.0f C, wall %.0f, soot %.1e; ", h.cells.size(), h.n, h.air.warmth(0) - 273, h.wall[0], h.air.share(Draft.SOOT, 0)); if (++n > 6) break; }
  n = 0; for (Cell c : f.active()) { System.out.printf("%n%s %s heat %.2f deep %.0f ember %.2f wet %.2f on %.0f got %.0f faced %b", c.stuff, c.stage(), c.heat, c.deep, c.ember, c.wet, c.on, c.got, c.within > 0); if (++n > 8) break; } System.out.println(); } }
