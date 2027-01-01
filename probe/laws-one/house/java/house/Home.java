package ua.zentix.destruction.law;

import java.util.*;
import java.util.stream.*;

/** The second judge's house: two storeys, 17 x 11, two rooms a floor, doors, windows, a stair hole; the charge in the left room of the ground floor, or outside. Strength, then x y z of the charge, then kg... */
final class Home {
    static Town house(Stuff w, Stuff post, Stuff floor) {
        Town t = new Town();
        for (int s = 0; s < 2; s++) { int y = 5 * s;
            t.box(0,y,0,16,y+3,10,w).box(1,y,1,15,y+3,9,Stuff.AIR);
            t.box(8,y,1,8,y+3,9,w).box(8,y,5,8,y+1,5,Stuff.AIR);
            for (int x : new int[]{0,8,16}) for (int z : new int[]{0,10}) t.box(x,y,z,x,y+3,z,post);
            for (int x : new int[]{3,5,11,13}) for (int z : new int[]{0,10}) t.set(x,y+2,z,Stuffs.GLASS);
            for (int z : new int[]{3,7}) for (int x : new int[]{0,16}) t.set(x,y+2,z,Stuffs.GLASS);
            t.box(0,y+4,0,16,y+4,10,floor);
        }
        t.box(4,0,0,4,1,0,Stuff.AIR);      // the outer door
        t.box(14,4,8,14,4,9,Stuff.AIR);    // stairs' hole
        return t;
    }
    static final Object[][] OF = {{"wood", house(Stuffs.BOARDS, Stuffs.LOG, Stuffs.BOARDS)}, {"brick", house(Stuffs.BRICK, Stuffs.BRICK, Stuffs.CONCRETE)}, {"masonry", house(Stuffs.MASONRY, Stuffs.MASONRY, Stuffs.BOARDS)}};

    public static void main(String[] a) {
        Solid.strength = Double.parseDouble(a[0]);
        int[] c = {Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3])};
        int many = a.length - 4;
        String[] out = new String[3 * many];
        IntStream.range(0, out.length).parallel().forEach(k -> {
            Town t = (Town) OF[k / many][1];
            List<int[]> at = Trial.blocks(t);
            double[] say = new double[4];
            Set<List<Integer>> l = House.of(t, at, c, Double.parseDouble(a[4 + k % many]), 1, say);
            out[k] = String.format(Locale.ROOT, " %s kg: %d (far half %d)%s", a[4 + k % many], l.size(), l.stream().filter(b -> b.get(0) > 8).count(), say[3] > 0 ? "+" : "");
        });
        for (int k = 0; k < 3; k++) System.out.println(OF[k][0] + ", strength " + a[0] + ", charge at " + Arrays.toString(c) + ", of 854, far half 374:" + String.join(",", Arrays.copyOfRange(out, k * many, (k + 1) * many)));
    }
}
