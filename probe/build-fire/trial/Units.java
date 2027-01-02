package ua.zentix.fire.law;
import java.util.*;
/** How long whoever needs the law waits for it: the longest units of a fire's steps, by phase, in a hall so wide and high under one roof. args: side, high, seconds. */
final class Units { public static void main(String[] a) throws Exception { int w = Integer.parseInt(a[0]), high = Integer.parseInt(a[1]); double end = Double.parseDouble(a[2]);
  var work = Fire.class.getDeclaredField("work"); work.setAccessible(true);
  for (int r = 0; r < 3; r++) { Set<Long> logs = new HashSet<>(); for (int x = 0; x < 9; x++) for (int z = 0; z < 9; z++) for (int y = 0; y < 3; y++) logs.add(Place.key(w / 2 - 4 + x, y, w / 2 - 4 + z));
    Fire f = new Fire((x, y, z) -> logs.contains(Place.key(x, y, z)) ? Stuff.BOARDS : x >= 0 && x < w && z >= 0 && z < w && y >= 0 && y < high ? Stuff.AIR : Stuff.STONE, c -> logs.remove(Place.key(c.x, c.y, c.z)), 1);
    f.day = 72; for (long k : logs) f.light(Place.x(k), Place.y(k), Place.z(k), 0);
    Map<String, double[]> by = new TreeMap<>(); double worst = 0;
    for (double t = 0; t < end; t++) { f.begin(1); double sum = 0; while (true) { String k = work.get(f).toString(); long t0 = System.nanoTime(); boolean d = f.work(); double ms = (System.nanoTime() - t0) / 1e6; sum += ms; double[] v = by.computeIfAbsent(k, x -> new double[3]); v[0] = Math.max(v[0], ms); v[1] += ms; v[2]++; if (d) break; } worst = Math.max(worst, sum); }
    if (r == 2) { System.out.printf("%d x %d x %d, %d places, %d pieces; worst step %.0f ms%n", w, high, w, f.kept(), f.halls().all.stream().mapToInt(h -> h.n).sum(), worst); for (Halls.Hall h : f.halls().all) System.out.printf("  air: %d pieces, %d links, parts %d, rounds %d, inner %d%n", h.n, h.air.links, h.air.steps, h.air.rounds, h.air.inner); by.forEach((k, v) -> System.out.printf("  %-7s longest %6.2f ms, all %7.0f ms in %.0f units%n", k, v[0], v[1], v[2])); } } } }
