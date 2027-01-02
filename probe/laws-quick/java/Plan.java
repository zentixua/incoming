package ua.zentix.destruction.law;
import java.util.*;
/** How the large cells lie in a house: a letter a room for two layers; # what stands. Args: house, kg, seconds. */
final class Plan {
    public static void main(String[] a) {
        Town t = (Town) Home.OF[Integer.parseInt(a[0])][1];
        Blown b = Blown.begin(t, Houses.BLOCKS.get(t), 4, 1, 5, Double.parseDouble(a[1]));
        b.on(Double.parseDouble(a[2]));
        Air air = (Air) Spent.get(b, "air");
        Rooms r = (Rooms) Spent.get(air, "rooms");
        int[] of = (int[]) Spent.get(r, "of"); double[] vol = (double[]) Spent.get(r, "vol");
        for (int y : new int[]{2, 3, 5}) { System.out.println("layer " + (y + air.y0) + ": small ones (1 to 8 blocks) in capitals");
            for (int x = 1; x < air.nx - 1; x++) { StringBuilder s = new StringBuilder(); for (int z = 1; z < air.nz - 1; z++) { int i = air.i(x, y, z), q = of[i]; s.append(q == 0 ? '#' : (char) ((vol[q] <= 8 ? 'A' : 'a') + q % 26)).append(q != 0 && vol[q] <= 8 ? (char) ('0' + (int) vol[q]) : ' '); } System.out.println(s); } }
    }
}
