package ua.zentix.incoming.nuclear.world;

import net.minecraft.core.Holder;
import net.minecraft.core.IdMapper;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/** Which biome gives way to which tier is asked of a biome, not of each of a chunk's cells. */
class ScorchedColoursTest {
    private static final int SECTIONS = 6;

    @Test
    @SuppressWarnings("unchecked")
    void aBiomeIsAskedOnceAChunk() {
        IdMapper<Holder<Biome>> all = new IdMapper<>();
        Holder<Biome>[] ours = (Holder<Biome>[]) new Holder<?>[3];
        for (int i = 0; i < 3; i++) all.add(ours[i] = Holder.direct(null));
        Holder<Biome> plains = Holder.direct(null), river = Holder.direct(null);
        all.add(plains);
        all.add(river);
        PalettedContainer<Holder<Biome>>[] was = (PalettedContainer<Holder<Biome>>[]) new PalettedContainer<?>[SECTIONS];
        for (int i = 0; i < SECTIONS; i++) {
            was[i] = new PalettedContainer<>(all, plains, PalettedContainer.Strategy.SECTION_BIOMES);
            for (int y = 0; y < 4; y++) for (int z = 0; z < 4; z++) was[i].set(0, y, z, river);
            was[i].set(1, 3, 1, ours[2]);
        }
        byte[] levels = new byte[16];
        int[] from = new int[16];
        Arrays.fill(levels, (byte) 2);
        levels[15] = 0;
        // the third section from its second layer of cells on
        Arrays.fill(from, 36);
        int[] asked = {0};
        ScorchedBiomes.Colours to = ScorchedBiomes.colours(ours, b -> {
            asked[0]++;
            return b == river ? 99 : b == ours[2] ? 3 : 0;
        }, i -> was[i], SECTIONS, 0, new ScorchedBiomes.Cells(levels, from));
        assertEquals(3, asked[0]);
        assertNull(to.container(0, was[0]));
        assertNull(to.container(1, was[1]));
        int changed = 0;
        for (int i = 2; i < SECTIONS; i++) {
            PalettedContainer<Holder<Biome>> now = to.container(i, was[i]);
            for (int y = 0; y < 4; y++) for (int z = 0; z < 4; z++) for (int x = 0; x < 4; x++) {
                Holder<Biome> old = was[i].get(x, y, z);
                boolean burns = old == plains && (i > 2 || y > 0) && (x != 3 || z != 3);
                assertSame(burns ? ours[1] : old, now.get(x, y, z));
                if (burns) changed++;
            }
        }
        assertEquals(changed, to.changed());
    }
}
