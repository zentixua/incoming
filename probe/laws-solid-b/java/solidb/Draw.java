package solidb;
import static ua.zentix.base.api.Material.*;
final class Draw { public static void main(String[] a) {
  Site s = Homes.house(BRICK, CONCRETE).found().blow(4.5, 1.5, 5.5, 5).fall(); System.out.println("brick 5 kg, z 0, 5, 10\n" + s.slice('z', 0) + "\n" + s.slice('z', 5) + "\n" + s.slice('z', 10));
  s = Homes.house(BRICK, CONCRETE).found().blow(4.5, 1.5, 5.5, 16).fall(); System.out.println("brick 16 kg, z 0, 5, 10\n" + s.slice('z', 0) + "\n" + s.slice('z', 5) + "\n" + s.slice('z', 10));
  s = Homes.tower().found().take(0, 0, 0, 3, 2, 6).fall(); System.out.println("tower, half its foot, z 0 3 6, x 0\n" + s.slice('z', 0) + "\n" + s.slice('z', 3) + "\n" + s.slice('x', 0));
  s = Homes.bridge().found().take(17, 0, 0, 18, 10, 6).fall(); System.out.println("bridge\n" + s.slice('z', 3));
  s = Homes.posts().found().shake(.6, 0).fall(); System.out.println("posts .6 g\n" + s.slice('z', 0));
} }
