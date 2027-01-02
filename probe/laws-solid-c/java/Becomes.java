package ua.zentix.destruction.law;
import java.util.*;
import java.util.function.*;
/** Blocks of a building that stands get other numbers: so many times what they bore, so many times what they weighed (build-language's cases first). */
final class Becomes {
    static Stuff times(Stuff s, double bears, double weighs) {
        if (!s.solid()) return s;
        Stuff.Hold h = s.hold();
        return new Stuff(s.name(), s.form(), s.density() * weighs, s.thickness(), s.bend() * bears, s.turn(), s.opens(), s.cover(), s.cut(), s.natural(), s.rubble(), new Stuff.Hold(h.weight() * weighs, h.shear() * bears, h.pull() * bears, h.crush() * bears, h.stiffUp(), h.stiffSide()));
    }
    static List<int[]> blocks(Town t) { List<int[]> l = new ArrayList<>(); for (int x = -1; x < 12; x++) for (int y = 0; y < 12; y++) for (int z = -1; z < 12; z++) if (t.at(x, y, z).solid()) l.add(new int[]{x, y, z}); return l; }
    static int lost(Town t, Predicate<int[]> which, double bears, double weighs) {
        List<int[]> at = blocks(t);
        Stand s = Turned.Blown0.stand(t, at);
        s.becomes((x, y, z) -> { Stuff b = t.at(x, y, z); return which.test(new int[]{x, y, z}) ? times(b, bears, weighs) : b; });
        s.settle();
        int n = 0;
        for (boolean b : s.here) if (!b) n++;
        return n;
    }
    public static void main(String[] a) {
        Map<String, Object[]> of = new LinkedHashMap<>();
        Town floor = new Town();
        for (int z = 0; z < 4; z++) floor.box(0, 0, z, 0, 2, z, Stuffs.BRICK).box(7, 0, z, 7, 2, z, Stuffs.BRICK).box(0, 3, z, 7, 3, z, Stuffs.BOARDS);
        of.put("planks over six on two brick walls, the planks", new Object[]{floor, (Predicate<int[]>) p -> p[1] == 3});
        for (Stuff w : new Stuff[]{Stuffs.BOARDS, Stuffs.BRICK, Stuffs.MASONRY}) { Town t = new Town(); for (int s = 0; s < 2; s++) t.house(0, 0, 9, 7, 3, w, w).box(0, 4, 0, 8, 7, 6, w).box(1, 4, 1, 7, 6, 5, Stuff.AIR).box(3, 0, 0, 3, 1, 0, Stuff.AIR); of.put("house of " + w.name() + ", two storeys, its ground floor", new Object[]{t, (Predicate<int[]>) p -> p[1] < 3}); of.put("house of " + w.name() + ", all of it", new Object[]{t, (Predicate<int[]>) p -> true}); }
        Town posts = new Town().box(0, 4, 0, 6, 4, 6, Stuffs.BOARDS).box(0, 0, 0, 0, 3, 0, Stuffs.LOG).box(6, 0, 0, 6, 3, 0, Stuffs.LOG).box(0, 0, 6, 0, 3, 6, Stuffs.LOG).box(6, 0, 6, 6, 3, 6, Stuffs.LOG);
        of.put("roof on four posts of logs, the posts", new Object[]{posts, (Predicate<int[]>) p -> p[1] < 4});
        double[] bears = {1, .9, .5, .3, .2, .1, .05, .02, .01}, weighs = {1, 1.1, 2, 3, 5, 10, 20, 50};
        System.out.println("lost when it bears " + Arrays.toString(bears) + " times what it did, and when it weighs " + Arrays.toString(weighs) + " times");
        of.forEach((n, o) -> {
            Town t = (Town) o[0];
            Predicate<int[]> w = (Predicate<int[]>) o[1];
            System.out.printf("%-58s of %4d: %s  %s%n", n, blocks(t).size(), Arrays.toString(Arrays.stream(bears).mapToInt(f -> lost(t, w, f, 1)).toArray()), Arrays.toString(Arrays.stream(weighs).mapToInt(f -> lost(t, w, 1, f)).toArray()));
        });
    }
}
