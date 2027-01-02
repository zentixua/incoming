package ua.zentix.fire.law;
import java.util.*;
/** G2 outside the game: n x n wooden houses 20 apart, each lit; what a step costs by either law (-Dzentix.fire=new). args: n, seconds. */
final class Town { public static void main(String[] a) { int n = Integer.parseInt(a[0]); double end = Double.parseDouble(a[1]), dt = a.length > 2 ? Double.parseDouble(a[2]) : .5;
  for (int warm = 0; warm < 2; warm++) { Yard y = new Yard(); int m = warm == 0 ? 2 : n; for (int i = 0; i < m; i++) for (int k = 0; k < m; k++) y.house(i * 20, k * 20);
    AnyFire f = y.start(7); for (int i = 0; i < m; i++) for (int k = 0; k < m; k++) { f.light(i * 20 + 11, 0, k * 20 + 5, 0); f.light(i * 20 + 11, 0, k * 20 + 6, 0); }
    List<Double> ms = new ArrayList<>(); double sum = 0; StringBuilder b = new StringBuilder(); double part = 0; int every = (int) (60 / dt), s = 0;
    for (double t = 0; t < (warm == 0 ? 300 : end); t += dt) { long t0 = System.nanoTime(); f.step(dt); double d = (System.nanoTime() - t0) / 1e6; ms.add(d); sum += d; part += d; if (++s % every == 0) { b.append(String.format(" %.0f:%.1f/%d", t, part / every, y.burning())); part = 0; } }
    Collections.sort(ms); if (warm == 1) System.out.printf("%s: %d houses, %d blocks; a step of " + dt + " s: %.2f ms a second of the fire, mean %.1f ms, 95%% %.1f, worst %.1f; by minute ms/burning%s; left %d%n", f.getClass().getSimpleName(), m * m, y.blocks.size(), sum / end, sum / ms.size(), ms.get(ms.size() * 95 / 100), ms.get(ms.size() - 1), b, y.fuel()); } } }
