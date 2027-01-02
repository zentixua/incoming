package ua.zentix.fire.law;
/** What each layer of a room 5 x 3 x 5 of boards with a door 1 x 2 holds. args: seconds */
final class Layers {
  public static void main(String[] a) { Lot l = new Lot().box(5, 3, 5, Stuff.BOARDS, Stuff.BOARDS, Stuff.STONE); l.put(1, 1, -1, Stuff.AIR).put(1, 2, -1, Stuff.AIR); l.put(1, 1, 4, Stuff.BOARDS).put(2, 1, 4, Stuff.BOARDS).put(1, 2, 4, Stuff.BOARDS);
    Burning f = l.start(3, 1); f.light(1, 1, 4, 0); f.light(2, 1, 4, 0); double end = Double.parseDouble(a[0]);
    for (l.t = 0; l.t < end; l.t += .5) { f.step(.5); if (l.t % 120 == 0) for (Halls.Hall h : f.halls().all) { System.out.println(l.state());
      for (int p = 0; p < h.n; p++) { double on = 0, skin = 0, deep = 0, air = 0; int k = 0; for (int i = 0; i < h.face.size(); i++) if (h.of.getInt(i) == p && h.cell[i] != null && h.cell[i].stage() == Cell.Stage.BURNS) { Cell c = h.cell[i]; on += c.on; deep += c.deep; air += c.air; k++; }
        System.out.printf("   %d: %.0f C, O2 %.1f %%, %d faces, on %.1f kW, deep %.0f, air %.2f", p, h.air.warmth(p) - 273, h.air.share(Draft.O2, p) * 90.3, k, on / k / 1e3, deep / k, air / k); for (int i = 0; i < h.air.links; i++) if (h.air.from[i] == p) System.out.printf(" | to %d %.2f back %.2f", h.air.to[i], h.air.there[i], h.air.back[i]); System.out.println(); } } } } }
