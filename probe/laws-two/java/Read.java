package ua.zentix.destruction.law;

/** A box of blocks read once into plain memory; farther off the world is asked. */
final class Read implements Cells {
    private final Cells world;
    private final int x0, y0, z0, w, h, d;
    private final Stuff[] what;
    Read(Cells world, int x0, int y0, int z0, int x1, int y1, int z1) {
        this.world = world; this.x0 = x0; this.y0 = y0; this.z0 = z0; w = x1 - x0 + 1; h = y1 - y0 + 1; d = z1 - z0 + 1;
        what = new Stuff[w * h * d];
        for (int y = 0, i = 0; y < h; y++) for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) what[i++] = world.at(x + x0, y + y0, z + z0);
    }
    private java.util.Set<Many.At> holes;
    /** A block of the land is no more. */
    void empty(int x, int y, int z) { int a = x - x0, b = y - y0, e = z - z0; if (a < 0 || b < 0 || e < 0 || a >= w || b >= h || e >= d) { if (holes == null) holes = new java.util.HashSet<>(); holes.add(new Many.At(x, y, z)); } else what[(b * w + a) * d + e] = Stuff.AIR; }
    private Stuff far(int x, int y, int z) { return holes != null && holes.contains(new Many.At(x, y, z)) ? Stuff.AIR : world.at(x, y, z); }
    @Override public Stuff at(int x, int y, int z) { int a = x - x0, b = y - y0, e = z - z0; return a < 0 || b < 0 || e < 0 || a >= w || b >= h || e >= d ? far(x, y, z) : what[(b * w + a) * d + e]; }
    @Override public double strain(int x, int y, int z) { return world.strain(x, y, z); }
    @Override public boolean loosened(int x, int y, int z) { return world.loosened(x, y, z); }
    @Override public boolean gone(int x, int y, int z) { return world.gone(x, y, z); }
}
