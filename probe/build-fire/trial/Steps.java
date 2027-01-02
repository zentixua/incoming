package ua.zentix.fire.law;
/** Heat given in the rooms of the house step by step, MW, and its swing: the mean change from one step to the next over the mean. args: step, from, seconds. */
final class Steps { public static void main(String[] a) { double dt = Double.parseDouble(a[0]), from = Double.parseDouble(a[1]), end = Double.parseDouble(a[2]); Lot l = new Lot(); for (var e : new Yard().house(0, 0).blocks.entrySet()) l.blocks.put(e.getKey(), e.getValue());
  Fire f = l.start(7, 1); f.light(11, 0, 5, 0); f.light(11, 0, 6, 0); double was = 0, sum = 0, swing = 0; int n = 0; StringBuilder b = new StringBuilder();
  for (l.t = 0; l.t < end; l.t += dt) { f.step(dt); double w = 0; for (Halls.Hall h : f.halls().all) w += h.watts; if (l.t > from) { sum += w; swing += Math.abs(w - was); if (n++ < 30) { b.append(String.format(" %.0f(", w / 1e6)); for (Halls.Hall h : f.halls().all) b.append(String.format("%.0f ", h.watts / 1e6)); b.append(")"); } } was = w; }
  System.out.printf("mean %.1f MW, swing %.2f;%s%n", sum / n / 1e6, swing / sum, b); } }
