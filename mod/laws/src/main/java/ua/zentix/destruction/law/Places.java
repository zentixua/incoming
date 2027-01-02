package ua.zentix.destruction.law;

/** A place as one number, as the game packs it: x, z 26 bits, y 12. */
public final class Places {
    private Places() {}

    public static long key(int x, int y, int z) {
        return (x & 0x3FFFFFFL) << 38 | (z & 0x3FFFFFFL) << 12 | y & 0xFFFL;
    }
}
