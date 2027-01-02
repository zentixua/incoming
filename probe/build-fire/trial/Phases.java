package ua.zentix.fire.law;
import java.util.*;
/** Where a step's time goes by its phases and by the minute, nine houses. */
final class Phases { public static void main(String[] a) throws Exception { for (int r = 0; r < 2; r++) { Yard y = new Yard(); for (int i = 0; i < 9; i++) y.house(i % 3 * 20, i / 3 * 20); Burning f = (Burning) AnyFire.of(y::get, new Fire.Told() { @Override public void gone(Cell c) { y.blocks.remove(Place.key(c.x, c.y, c.z)); } }, 7); y.fire = f; f.day = 72;
  for (int i = 0; i < 9; i++) { f.light(i % 3 * 20 + 11, 0, i / 3 * 20 + 5, 0); f.light(i % 3 * 20 + 11, 0, i / 3 * 20 + 6, 0); }
  var w = Burning.class.getDeclaredField("work"); w.setAccessible(true); Map<String, Double> ms = new LinkedHashMap<>(); long st = Draft.STEPS, ro = Draft.ROUND;
  for (int s = 1; s <= 800; s++) { f.begin(.5); while (true) { String k = w.get(f).toString(); long t = System.nanoTime(); boolean d = f.work(); ms.merge(k, (System.nanoTime() - t) / 1e6, Double::sum); if (d) break; }
    if (s % 80 == 0 && r == 1) { int p = 0, n = 0; for (Halls.Hall h : f.halls().all) { p += h.n; n++; } System.out.printf("%d s: burn %d halls %d pieces %d air steps %.1f rounds %.1f |", s / 2, f.alight().size(), n, p, (Draft.STEPS - st) / 80., (Draft.ROUND - ro) / 80.); st = Draft.STEPS; ro = Draft.ROUND; ms.forEach((k, v) -> System.out.printf(" %s %.2f", k, v / 80)); System.out.println(); ms.clear(); } } } } }
