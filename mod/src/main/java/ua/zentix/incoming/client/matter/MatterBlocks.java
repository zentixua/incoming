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
     * A the share of the cell that is air.
     */
    void fill(int level, int bx, int by, int bz, ByteBuffer out);
}
