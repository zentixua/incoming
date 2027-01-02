package ua.zentix.fire.law;
import java.util.*;
/** Smoke under the roof of a shut hall by its side: near, half way and in the corner; and its warmth. args: seconds, shift of the hall against the grid. */
final class Hall { public static void main(String[] a) { double end = Double.parseDouble(a[0]); int sh = Integer.parseInt(a[1]);
  for (int side = 14; side <= 66; side += 13) { int w = side; Set<Long> logs = new HashSet<>(); for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) for (int y = 0; y < 2; y++) logs.add(Place.key(sh + w / 2 - 2 + x, y, sh + w / 2 - 2 + z));
    Burning f = new Burning((x, y, z) -> logs.contains(Place.key(x, y, z)) ? Stuff.LOG : x >= sh && x < sh + w && z >= sh && z < sh + w && y >= 0 && y < 10 ? Stuff.AIR : Stuff.STONE, c -> logs.remove(Place.key(c.x, c.y, c.z)), 1);
    for (long k : logs) f.light(Place.x(k), Place.y(k), Place.z(k), 0);
    long t0 = System.nanoTime(); for (double t = 0; t < end; t += .7) f.step(.7);
    double m = w / 2.; System.out.printf("%d: middle %.2f, half %.2f, corner %.2f, low in the corner %.2f; burnt %.0f MJ, pieces %d, %.0f ms, steps %d rounds %.1f inner %.1f%n", side, f.smoke(sh + m, 9.9, sh + m), f.smoke(sh + m / 2, 9.9, sh + m / 2), f.smoke(sh + 1.5, 9.9, sh + 1.5), f.smoke(sh + 1.5, .5, sh + 1.5), f.burnt / 1e6, f.halls().all.get(0).n, (System.nanoTime() - t0) / 1e6, f.halls().all.get(0).air.steps, f.halls().all.get(0).air.rounds / (double) f.halls().all.get(0).air.steps, f.halls().all.get(0).air.inner / (double) f.halls().all.get(0).air.rounds); } } }
