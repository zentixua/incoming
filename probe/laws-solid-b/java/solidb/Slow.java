package solidb;
import static ua.zentix.base.api.Material.*;
/** Where the time of a fall goes: a house of brick at a quarter of its strength, its foot cut from one side. */
final class Slow { public static void main(String[] a) { Site.strength = Double.parseDouble(a[0]);
  for (int k = 0; k < 2; k++) for (int x : new int[]{3, 5}) { Site s = Homes.house(BRICK, CONCRETE).found(); int p = s.s.newtons; Solid.trace = a.length > 1 && k == 1 && x == 5; s.take(0, 0, 0, x, 2, 10).fall();
    System.out.printf("x to %d: proof %.0f ms in %d steps; fall %.0f ms, %d rounds, %d steps, lost %d, stuck %d%n", x, s.msProve, p, s.msFall, s.s.rounds, s.s.newtons - p, s.lost(), s.s.stuck); } } }
