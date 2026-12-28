package ua.zentix.base.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.Test;

class CraftBoxTest {
    /** A craft whose last block has just gone is still among the craft that tick: a box of the whole int range would be walked cell by cell. */
    @Test
    void aCraftWithoutBlocksHasNoBox() {
        assertNull(Craft.box(BoundingBox3i.EMPTY));
    }

    @Test
    void theLastBlockIsInTheBox() {
        assertEquals(new BoundingBox(1, 2, 3, 1, 5, 6), Craft.box(new BoundingBox3i(1, 2, 3, 1, 5, 6)));
    }
}
