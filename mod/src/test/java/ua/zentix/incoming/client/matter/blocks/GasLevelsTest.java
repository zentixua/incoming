package ua.zentix.incoming.client.matter.blocks;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Which sections a brick reads and which bricks read a section are the same relation. */
class GasLevelsTest {
    @Test
    void bricksAndSectionsAgree() {
        for (int level = 0; level < GasLevels.LEVELS; level++)
            for (boolean up : new boolean[]{false, true})
                for (int section = -70; section <= 70; section++)
                    for (int brick = -150; brick <= 150; brick++) {
                        boolean reads = section >= GasLevels.first(level, up, brick) && section <= GasLevels.last(level, up, brick);
                        boolean read = brick >= GasLevels.firstBrick(level, up, section) && brick <= GasLevels.lastBrick(level, up, section);
                        assertEquals(reads, read, "level " + level + " section " + section + " brick " + brick);
                    }
    }

    /** Blocks of the cells −2 to 16 lie in the sections read. */
    @Test
    void theApronsNeighboursAreRead() {
        for (int level = 0; level < GasLevels.LEVELS; level++)
            for (int brick = -3; brick <= 3; brick++) {
                double cell = GasLevels.cell(level, false) / 2.0;
                assertEquals((int) Math.floor((brick * 16 - 2) * cell / 16), GasLevels.first(level, false, brick));
                assertEquals((int) Math.ceil((brick * 16 + 17) * cell / 16) - 1, GasLevels.last(level, false, brick));
            }
    }
}
