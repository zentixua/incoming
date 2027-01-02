package ua.zentix.fire.law;
/** F4 to F6. args: ceiling | vent | shut */
final class Rooms2 { 
  static void heap(Lot l, Burning f, int x, int z) { }
  public static void main(String[] a) { double dt = .5;
    if (a[0].equals("ceiling")) for (Stuff c : new Stuff[]{Stuff.BOARDS, Stuff.STONE}) { Lot l = new Lot().box(8, 3, 8, Stuff.BOARDS, c, Stuff.STONE); for (int y = 1; y < 3; y++) l.put(3, y, -1, Stuff.AIR).put(4, y, -1, Stuff.AIR); l.put(1, 2, 8, Stuff.AIR).put(6, 2, 8, Stuff.AIR);
      for (int x = 3; x < 5; x++) for (int z = 3; z < 5; z++) for (int y = 1; y < 3; y++) l.put(x, y, z, Stuff.BOARDS); Burning f = l.start(3, 1); for (int x = 3; x < 5; x++) for (int z = 3; z < 5; z++) f.light(x, 1, z, 0);
      double full = -1; for (l.t = 0; l.t < 1500; l.t += dt) { f.step(dt); if (full < 0 && l.top() > 600) full = l.t; if (l.t % 120 == 0) System.out.println(l.state()); } System.out.println("ceiling " + c + ": full after " + full); }
    if (a[0].equals("vent")) for (int[] w : new int[][]{{1, 2}, {2, 2}, {1, 1}, {3, 2}}) { Lot l = new Lot().box(5, 3, 5, Stuff.BOARDS, Stuff.BOARDS, Stuff.STONE); int lo = w[1] == 1 ? 2 : 1; for (int x = 0; x < w[0]; x++) for (int y = 0; y < w[1]; y++) l.put(1 + x, lo + y, -1, Stuff.AIR);
      l.put(1, 1, 4, Stuff.BOARDS).put(2, 1, 4, Stuff.BOARDS).put(1, 2, 4, Stuff.BOARDS); Burning f = l.start(3, 1); f.light(1, 1, 4, 0); f.light(2, 1, 4, 0); double ro = w[0] * w[1] * Math.sqrt(w[1]), sum = 0, top = 0, chokes = 0; int n = 0;
      for (l.t = 0; l.t < 900; l.t += dt) { f.step(dt); if (Boolean.getBoolean("trace") && l.t % 60 == 0) System.out.println(l.state()); if (l.t > 420 && l.gone == 0) { n++; for (Halls.Hall h : f.halls().all) sum += h.watts; top += l.top(); } }
      System.out.printf("opening %dx%d: %.2f MW inside, %.2f MW by 1.35 A rt H (%.2f), %.0f C under the ceiling, O2 %.1f, gone %d, fuel gas out %.3f kg/s%n", w[0], w[1], sum / n / 1e6, 1.35 * ro, sum / n / 1.35e6 / ro, top / n, l.oxygen(), l.gone, f.halls().all.isEmpty() ? 0 : f.halls().all.get(0).air.out[Draft.FUEL] / 900); }
    if (a[0].equals("shut")) for (double wait : new double[]{600, 3600}) { Lot l = new Lot().box(5, 3, 5, Stuff.BOARDS, Stuff.BOARDS, Stuff.STONE); l.put(1, 1, 4, Stuff.BOARDS).put(2, 1, 4, Stuff.BOARDS).put(1, 2, 4, Stuff.BOARDS); Burning f = l.start(3, 1); f.light(1, 1, 4, 0); f.light(2, 1, 4, 0);
      double most = 0, least = 99, full = -1; for (l.t = 0; l.t < wait; l.t += dt) { f.step(dt); double w = 0; for (Halls.Hall h : f.halls().all) w += h.watts; most = Math.max(most, w); least = Math.min(least, l.oxygen()); if (l.t % (wait / 10) == 0) System.out.println(l.state()); }
      System.out.printf("shut %.0f s: height %.2f MW, least O2 %.1f %%, gone %d; now opened%n", wait, most / 1e6, least, l.gone); l.put(1, 1, -1, Stuff.AIR).put(1, 2, -1, Stuff.AIR);
      for (double t = 0; t < 700; t += dt) { f.step(dt); l.t += dt; if (full < 0 && l.top() > 600) full = t; if (t % 60 == 0 && t < 400) System.out.println(l.state()); } System.out.println("full again after " + full + " s"); } } }
