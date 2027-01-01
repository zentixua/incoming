package solidb;
final class Gas { public static void main(String[] a) {
  for (Site s : new Site[]{Homes.cabin(), Homes.house(ua.zentix.base.api.Material.BRICK, ua.zentix.base.api.Material.CONCRETE)}) { s.found(); double[] g = s.gas(4, 1, 3, 1); System.out.println("gas " + g[0] + " Pa " + g[1] + " Pa s, room " + s.roomSize()); } } }
