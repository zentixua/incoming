package ua.zentix.incoming.client.nuclear;

import java.util.Random;

/** The dust wave's value-noise lattice ({@code dustwall.glsl}'s {@code dwNoise3} reads it), the one the pass uploads ({@code DustWallPass}). */
public final class DustNoise {
    /** Lattice side ({@code DW_LATTICE}). */
    public static final int SIDE = 128;

    private static byte[] values;

    private DustNoise() {}

    /** The 128³ lattice of random bytes (x fastest, then y, then z; read as unsigned / 255); fixed seed: the same for everyone. */
    public static synchronized byte[] values() {
        if (values == null) {
            byte[] v = new byte[SIDE * SIDE * SIDE];
            new Random(0xD057L).nextBytes(v);
            values = v;
        }
        return values;
    }
}
