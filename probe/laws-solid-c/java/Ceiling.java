package ua.zentix.destruction.law;
/** The examiner's platform on four logs under a rock roof: what hangs there when all four are cut at the rock, and in their middle. */
final class Ceiling {
    public static void main(String[] a) {
        Town t = new Town().box(-5, 20, -5, 14, 22, 14, Stuffs.ROCK).box(0, 10, 0, 8, 10, 8, Stuffs.BOARDS);
        for (int x : new int[]{1, 7}) for (int z : new int[]{1, 7}) t.box(x, 11, z, x, 19, z, Stuffs.LOG);
        java.util.List<int[]> l = new java.util.ArrayList<>();
        for (int x = 0; x < 9; x++) for (int z = 0; z < 9; z++) for (int y = 10; y < 20; y++) if (t.at(x, y, z).solid()) l.add(new int[]{x, y, z});
        for (int y : new int[]{99, 19, 15}) System.out.println("cut at " + y + ": falls " + Door.lost(t, l, new int[]{0, y, 0, 8, y, 8}, null, 0, 0, 1).size() + " of " + l.size());
    }
}
