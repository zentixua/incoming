package ua.zentix.destruction.law;

import java.util.Arrays;

/** Blocks a law takes away, each with the speed it leaves with; plain arrays, reusable. */
public final class Removals {
    public int size;
    public int[] x = new int[64], y = new int[64], z = new int[64];
    public float[] vx = new float[64], vy = new float[64], vz = new float[64];
    /** Nothing is left of it but dust. */
    public boolean[] crushed = new boolean[64];
    /** Thrown out of the crater, not through the hole. */
    public boolean[] crater = new boolean[64];

    /** Share of the charge's blast that goes on through where the block was, 0..1. */
    public float[] lets = new float[64];

    /** Ground that stays in its place but is torn off the ground beside it ({@link Cells#loosened}): x, y, z of each. */
    public int[] loosened = new int[0];
    public int torn;

    /** Rock and masonry that stay in their place but are ground to rubble: x, y, z of each. */
    public int[] ground = new int[0];
    public int grinds;

    /** What a charge on a face did: share of its blast that goes on through the hole by the easiest way (0: no hole). */
    public double through;
    /** Crater in the struck material: radius and depth, m, of material (0: none); its bowl, m³. */
    public double radius, depth, volume;
    /** The struck material; null if the charge touches nothing. */
    public Stuff struck;

    public void clear() {
        size = torn = grinds = 0;
        through = radius = depth = volume = 0;
        struck = null;
    }

    public void loosen(int px, int py, int pz) {
        if (torn * 3 == loosened.length) loosened = Arrays.copyOf(loosened, Math.max(192, torn * 6));
        loosened[torn * 3] = px;
        loosened[torn * 3 + 1] = py;
        loosened[torn++ * 3 + 2] = pz;
    }

    public void grind(int px, int py, int pz) {
        if (grinds * 3 == ground.length) ground = Arrays.copyOf(ground, Math.max(192, grinds * 6));
        ground[grinds * 3] = px;
        ground[grinds * 3 + 1] = py;
        ground[grinds++ * 3 + 2] = pz;
    }

    public void add(int px, int py, int pz, double sx, double sy, double sz, boolean dust, boolean dug) {
        if (size == x.length) {
            int n = size * 2;
            x = Arrays.copyOf(x, n);
            y = Arrays.copyOf(y, n);
            z = Arrays.copyOf(z, n);
            vx = Arrays.copyOf(vx, n);
            vy = Arrays.copyOf(vy, n);
            vz = Arrays.copyOf(vz, n);
            crushed = Arrays.copyOf(crushed, n);
            crater = Arrays.copyOf(crater, n);
            lets = Arrays.copyOf(lets, n);
        }
        x[size] = px;
        y[size] = py;
        z[size] = pz;
        vx[size] = (float) sx;
        vy[size] = (float) sy;
        vz[size] = (float) sz;
        crushed[size] = dust;
        lets[size] = 0;
        crater[size++] = dug;
    }
}
