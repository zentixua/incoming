package ua.zentix.incoming.client.matter.blocks;

import org.jetbrains.annotations.Nullable;

/** The world as the client holds it right now; game thread only. Loads and waits for nothing. */
interface BlockSource {
    /** World sections [min, max): below is solid, above is open air. */
    int minSection();

    int maxSection();

    /** The chunk column's blocks, or null while the client does not hold the chunk. */
    @Nullable
    Column column(int chunkX, int chunkZ);

    /** Ground (first air) of an absent column at the centres of its 4 × 4 squares of 4 blocks, index z·4 + x. */
    int[] ground(int chunkX, int chunkZ);

    interface Column {
        /** Section {@code sectionY}, copied: the world may change right after. */
        SectionBlocks section(int sectionY);
    }
}
