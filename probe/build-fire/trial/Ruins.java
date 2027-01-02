package ua.zentix.fire.law;
/** For a profile: one house at 270 s, its halls read anew many times. */
final class Ruins { public static void main(String[] a) { Lot l = new Lot(); for (var e : new Yard().house(0, 0).blocks.entrySet()) l.blocks.put(e.getKey(), e.getValue()); Fire f = l.start(7, 72); f.light(11, 0, 5, 0); f.light(11, 0, 6, 0); for (int i = 0; i < 540; i++) f.step(.5);
  System.out.println(l.state()); Halls h = f.halls(); for (Halls.Hall x : h.all) System.out.print(x.cells.size() + "/" + x.n + "/" + x.face.size() + "/" + x.mouth.size() + "/" + x.air.links + " "); System.out.println();
  long t = 0; int n = Integer.parseInt(a[0]); for (int i = 0; i < n; i++) { if (i == n / 2) t = System.nanoTime(); for (Halls.Hall x : h.all) { x.lost = true; x.found = -1e9; } h.begin(); while (!h.find()) {} h.sweep(); } System.out.printf("%.3f ms for all of them%n", (System.nanoTime() - t) / 1e6 / (n / 2)); } }
