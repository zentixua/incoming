package solidb;
import ua.zentix.base.api.Material;
final class Gas { public static void main(String[] a) {
  Site s = Homes.cabin().found(); double[] g = s.gas(4, 0, 3, 1); System.out.println("gas " + g[0] + " " + g[1] + " room " + s.roomSize() + " needs " + Site.needs(g[0], g[1], Material.BOARDS.mass(), .2));
  Solid.trace = true; s.blow(4.5, .5, 3.5, 1); System.out.println(s.slice('z', 0) + s.slice('z', 6)+ s.slice('x', 0)); } }
