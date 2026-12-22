package ua.zentix.incoming.client.matter;

import ua.zentix.incoming.client.matter.source.Ground;

import java.nio.ByteBuffer;

/** What the world's blocks let through, asked by the engine for one brick at a time. */
public interface MatterBlocks {
    /** Height of the first surface under open sky, and what it is. */
    float height(float x, float z);
    Ground kind(float x, float z);

    /** Every cell of the brick is closed: the engine keeps no brick there. */
    boolean solid(int level, int bx, int by, int bz);

    /**
     * Writes 18³ RGBA8 texels, x fastest: the brick's cells with an apron of one. RGB is the open share of the low x, y and z face,
     * A the share of the cell that is air. A brick whose blocks are not read yet gets an estimate, and {@link #reread} names it later.
     */
    void fill(int level, int bx, int by, int bz, ByteBuffer out);

    /** Names the bricks filled before that would now be filled otherwise: read since, or their blocks changed. Each once. */
    default void reread(Place to) {}

    /** The engine keeps the brick no longer. */
    default void release(int level, int bx, int by, int bz) {}

    interface Place { void brick(int level, int bx, int by, int bz); }
}
