package ua.zentix.laws.core;

/** A block's place in one number: x and z of 26 bits, y of 12, all below nought too; and the chunk it is in. The order of these numbers is nowhere part of an answer. */
public final class At {
    private At() {}

    public static long of(int x, int y, int z) { return (long) (x & 0x3FFFFFF) << 38 | (long) (z & 0x3FFFFFF) << 12 | y & 0xFFF; }
    public static int x(long at) { return (int) (at >> 38); }
    public static int z(long at) { return (int) (at << 26 >> 38); }
    public static int y(long at) { return (int) (at << 52 >> 52); }

    public static long chunk(long at) { return chunk(x(at) >> 4, z(at) >> 4); }
    /** Stirred, and back: Java's hash of the plain number puts a square of chunks into one bin. */
    public static long chunk(int cx, int cz) { long v = ((long) cx << 32 | cz & 0xFFFFFFFFL) * 0x9E3779B97F4A7C15L; return v ^ v >>> 29; }
    private static long plain(long chunk) { return (chunk ^ chunk >>> 29 ^ chunk >>> 58) * 0xF1DE83E19937733DL; }
    public static int cx(long chunk) { return (int) (plain(chunk) >> 32); }
    public static int cz(long chunk) { return (int) plain(chunk); }

    /** Its number within its chunk: 20 bits, the height from -2048 up. */
    public static int in(long at) { return x(at) & 15 | (z(at) & 15) << 4 | y(at) + 2048 << 8; }
    public static long out(long chunk, int in) { return of((cx(chunk) << 4) + (in & 15), (in >> 8) - 2048, (cz(chunk) << 4) + (in >> 4 & 15)); }
}
