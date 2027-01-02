package ua.zentix.destruction.law;
import java.util.*;
/** A charge with nothing but land listed: it ends, and takes at most the block it lies in. */
final class OnlyLand { public static void main(String[] a) { Town t = new Town().box(0, 0, 0, 6, 2, 6, Stuffs.SOIL); List<int[]> at = new ArrayList<>(); for (int x = 0; x < 7; x++) for (int y = 0; y < 3; y++) for (int z = 0; z < 7; z++) at.add(new int[]{x, y, z}); for (int y : new int[]{3, 2, 9}) System.out.println("charge at height " + y + ": " + Blown.burst(t, at, 3, y, 3, 5).size() + " lost"); } }
