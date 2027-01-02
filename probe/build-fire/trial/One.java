package ua.zentix.fire.law;
/** One block lit: of so many places those where the fire takes hold (4 more burn): a wall's corner room as in the game's test, a wall, a floor, a row of logs. By either law. */
final class One { public static void main(String[] a) { int n = Integer.parseInt(a[0]); String[] what = {"room", "wall", "floor", "row of logs", "wall of logs"}; for (int w = 0; w < what.length; w++) { int hold = 0; double sum = 0; for (int s = 0; s < n; s++) { Yard y = new Yard(); int o = s * 7;
  if (w == 0) for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) for (int h = 0; h < 5; h++) { if (x % 4 == 0 || z % 4 == 0 || h == 4) y.put(o + x, h, z, h == 2 ? Stuff.GLASS : Stuff.BOARDS); }
  if (w == 1 || w == 4) for (int x = 0; x < 7; x++) for (int h = 0; h < 4; h++) y.put(o + x, h, 2, w == 1 ? Stuff.BOARDS : Stuff.LOG);
  if (w == 2) for (int x = 0; x < 7; x++) for (int z = 0; z < 7; z++) y.put(o + x, 0, z, Stuff.BOARDS); if (w == 3) for (int x = 0; x < 7; x++) y.put(o + x, 0, 2, Stuff.LOG);
  AnyFire f = y.start(s * 7919L); f.light(o + (w == 0 ? 0 : 3), w == 0 ? 1 : 0, 2, 0); double t = 0; for (; t < 900 && y.burning() > 0 && y.burning() < 5; t += .5) f.step(.5); if (y.burning() >= 5) { hold++; sum += t; } } System.out.printf("%s: %d of %d, after %.0f s in the mean%n", what[w], hold, n, sum / Math.max(1, hold)); } } }
