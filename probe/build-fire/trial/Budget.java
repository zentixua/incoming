package ua.zentix.fire.law;
/** Where the heat of a full room goes, MW in the mean of a minute: a wooden room 5 x 3 x 5 with an opening so wide and high. args: wide, high, seconds. */
final class Budget { public static void main(String[] a) { int w = Integer.parseInt(a[0]), high = Integer.parseInt(a[1]); double end = Double.parseDouble(a[2]), dt = .5;
  Lot l = new Lot().box(5, 3, 5, Stuff.BOARDS, Stuff.BOARDS, Stuff.STONE); int lo = high == 1 ? 2 : 1; for (int x = 0; x < w; x++) for (int y = 0; y < high; y++) l.put(1 + x, lo + y, -1, Stuff.AIR);
  l.put(1, 1, 4, Stuff.BOARDS).put(2, 1, 4, Stuff.BOARDS).put(1, 2, 4, Stuff.BOARDS); Fire f = l.start(3, 1); f.light(1, 1, 4, 0); f.light(2, 1, 4, 0);
  double in = 0, walls = 0, inert = 0, out = 0; Draft was = null; double o = 0;
  for (l.t = 0; l.t < end; l.t += dt) { f.step(dt); Draft d = f.halls().all.get(0).air; if (d == was) out += d.outJ - o; was = d; o = d.outJ;
    if ((l.t + dt) % 60 == 0) { Halls.Hall h = f.halls().all.get(0); double[] on = new double[3], skin = new double[3]; int[] n = new int[3]; StringBuilder b = new StringBuilder(); double k = 0, air = 0, deep = 0, meets = 0; int m = 0; for (Cell c : f.burning()) { m++; k += c.skin; air += c.air; deep += c.deep; meets += c.meets; }
      for (int p = h.n - 1; p >= 0; p--) b.append(String.format(" %.0f C %.1f%%", h.air.warmth(p) - 273, 100 * h.air.share(Draft.O2, p) * 28.9 / 32));
      System.out.printf("%4.0f s: burnt %.2f, taken by all round %.2f (stone %.2f), out with the air %.2f; %d burn: face %.0f K, behind %.0f, comes %.0f kW, air %.2f; top to floor%s; streams in %.2f kg/s%n", l.t + dt, (f.indoors - in) / 60e6, (f.toWalls - walls) / 60e6, h.inert[0] * 38 * h.wall[0] / 1e6, out / 60e6, m, k / m, deep / m + 293, meets / m / 1e3, air / m, b, in(h)); in = f.indoors; walls = f.toWalls; out = 0; } } }
  static double in(Halls.Hall h) { double s = 0; for (int l = 0; l < h.air.links; l++) if (h.air.to[l] < 0) s += h.air.in(l); return s; } }
