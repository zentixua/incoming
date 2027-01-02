package ua.zentix.fire.law;
import ua.zentix.destruction.law.*;
/** L2: a room 5 x 5 x 3 with a door 1 x 2, its walls take no heat, a steady fire in its middle, by the slow air and by the blast's. args: kW, seconds. */
final class Same { public static void main(String[] a) throws Exception { double kw = Double.parseDouble(a[0]), end = Double.parseDouble(a[1]);
  Draft d = new Draft(); int[] above = {1, 2, -1}; for (int i = 0; i < 3; i++) d.piece(25, i, i + 1); for (int i = 0; i < 2; i++) { d.floor(i, i + 1, 25, i + 1, true); d.side(i, -1, 1, i, i + 1); }
  for (double t = 0; t < end - 1e-9; t += .1) { int top = d.plume(0, 0, 1, kw * 1e3, above, .1); d.heat(top, kw * 100); d.on(.1); }
  double slow = d.outJ; 
  Gas.Land l = (x, y, z) -> { if (y < 0) return true; boolean in = x >= 0 && x < 5 && y < 3 && z >= 0 && z < 5, box = x >= -1 && x <= 5 && y <= 3 && z >= -1 && z <= 5; return box && !in && !(x == 5 && y < 2 && z == 2); };
  Air air = new Air(l, -5, -1, -5, 16, 9, 11); var f = Air.class.getDeclaredField("mass"); f.setAccessible(true); float[] mass = (float[]) f.get(air);
  long t0 = System.nanoTime(); for (double t = 0; t < end - 1e-9; t += .01) { if (a.length > 2) { double tall = Math.max(1, .235 * Math.pow(kw, .4) - 1.02); for (int y = 0; y < 3; y++) { double part = Math.clamp(tall - y, 0, 1) / Math.min(3, tall); if (part > 0) air.give(air.at(2, y, 2), kw * 10 * part, 0); } } else air.give(air.at(2, 0, 2), kw * 10, 0); air.on(.01); }
  double P0 = 101325, in = 0; double[] up = new double[3], m = new double[3];
  for (int x = 0; x < 5; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 5; z++) { int i = air.at(x, y, z); in += air.over(i) / .4; up[y] += (P0 + air.over(i)) / 287.05 / mass[i] / 25; m[y] += mass[i]; }
  double w0 = P0 / 287.05 / 1.2, yard = kw * 1e3 * end - in; 
  for (int y = 0; y < 3; y++) System.out.printf("%d m: slow %+.1f K, blast's %+.1f K%n", y, d.warmth(y) - d.world, up[y] - 288);
  System.out.printf("gone by the door: slow %.2f MJ, blast's %.2f MJ of %.2f; %.0f ms%n", slow / 1e6, yard / 1e6, kw * end / 1e3, (System.nanoTime() - t0) / 1e6); } }
