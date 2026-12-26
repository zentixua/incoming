package ua.zentix.incoming.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;

/**
 * Which sections are drawn anew when the server sends a chunk the client already has: those whose blocks, light or colours
 * changed, and the neighbours that a changed block at their side touches (faces, corner shade, light one block over, as for a
 * single block change). A set of sections round one is a mask of 27 bits, {@link #bit}. Render thread.
 */
public final class SectionMarks {
    /** The section itself. */
    static final int SELF = bit(0, 0, 0);
    /** With all its neighbours. */
    public static final int ALL = (1 << 27) - 1;
    /** Its biomes changed: it and its neighbours, where they hold something a biome colours. */
    static final int COLOURS = 1 << 27;

    private SectionMarks() {}

    static int bit(int dx, int dy, int dz) {
        return 1 << (dy + 1) * 9 + (dz + 1) * 3 + dx + 1;
    }

    /** A held chunk's sections before the packet is read into them; blocks null: only air. */
    public record Shot(@Nullable PalettedContainer<BlockState>[] blocks, PalettedContainerRO<Holder<Biome>>[] biomes) {
        @SuppressWarnings("unchecked")
        public static Shot of(LevelChunk chunk) {
            LevelChunkSection[] sections = chunk.getSections();
            Shot shot = new Shot((PalettedContainer<BlockState>[]) new PalettedContainer<?>[sections.length],
                    (PalettedContainerRO<Holder<Biome>>[]) new PalettedContainerRO<?>[sections.length]);
            for (int i = 0; i < sections.length; i++) {
                if (!sections[i].hasOnlyAir()) shot.blocks[i] = sections[i].getStates().copy();
                shot.biomes[i] = sections[i].getBiomes();
            }
            return shot;
        }

        /** The masks of the chunk's sections against this shot, joined with {@code before} (a packet whose light has not come in yet). */
        public int[] changed(LevelChunk chunk, @Nullable int[] before) {
            LevelChunkSection[] sections = chunk.getSections();
            int[] masks = before != null ? before : new int[sections.length];
            for (int i = 0; i < sections.length; i++) {
                LevelChunkSection now = sections[i];
                // air sections differ only by a kind of air
                if (blocks[i] != null) masks[i] |= SectionMarks.blocks(blocks[i], now.getStates());
                else if (!now.hasOnlyAir()) masks[i] |= cells((x, y, z) -> !now.getStates().get(x, y, z).isAir());
                // its block entities are new objects: what is drawn holds the old ones
                if (now.maybeHas(BlockState::hasBlockEntity)) masks[i] |= SELF;
                if (!sameBiomes(biomes[i], now.getBiomes())) masks[i] |= COLOURS;
            }
            return masks;
        }
    }

    /** What a section's changed blocks touch. */
    static int blocks(PalettedContainer<BlockState> was, PalettedContainer<BlockState> now) {
        return sameBits(was, now) ? 0 : cells((x, y, z) -> was.get(x, y, z) != now.get(x, y, z));
    }

    /** Equal bits under equal palettes: an untouched section comes back as it was sent. */
    private static <T> boolean sameBits(PalettedContainer<T> was, PalettedContainer<T> now) {
        var a = was.data.palette();
        var b = now.data.palette();
        int n = a.getSize();
        if (n != b.getSize() || a.getClass() != b.getClass()) return false;
        long[] bits = was.data.storage().getRaw();
        if (!Arrays.equals(bits, now.data.storage().getRaw())) return false;
        // the palette of all states is one for everybody
        if (was.data.storage().getBits() > 8) return true;
        for (int i = 0; i < n; i++) if (a.valueFor(i) != b.valueFor(i)) return false;
        return true;
    }

    /**
     * What a section's changed light touches.
     *
     * @param dark no layer means no light (block light); without it a missing layer takes the light from above
     */
    public static int light(@Nullable DataLayer was, DataLayer now, boolean dark) {
        if (was == null) {
            if (!dark) return ALL;
            was = new DataLayer();
        }
        if (was == now) return 0;
        DataLayer old = was;
        byte[] a = old.getData(), b = now.getData();
        return Arrays.equals(a, b) ? 0 : cells((x, y, z) -> old.get(x, y, z) != now.get(x, y, z));
    }

    private static boolean sameBiomes(PalettedContainerRO<Holder<Biome>> was, PalettedContainerRO<Holder<Biome>> now) {
        if (was == now) return true;
        for (int y = 0; y < 4; y++) {
            for (int z = 0; z < 4; z++) for (int x = 0; x < 4; x++) if (was.get(x, y, z) != now.get(x, y, z)) return false;
        }
        return true;
    }

    @FunctionalInterface
    private interface Differs {
        boolean at(int x, int y, int z);
    }

    /** The section and the neighbours within one block of a cell that differs. */
    private static int cells(Differs differs) {
        int mask = 0;
        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                boolean inside = side(y) == 0 && side(z) == 0;
                for (int x = 0; x < 16; x++) {
                    // the inner cells say nothing more once one of them differs
                    if (inside && mask != 0 && x == 1) x = 15;
                    if (differs.at(x, y, z)) mask |= round(side(x), side(y), side(z));
                }
            }
        }
        return mask;
    }

    private static int side(int c) {
        return c == 0 ? -1 : c == 15 ? 1 : 0;
    }

    private static int round(int sx, int sy, int sz) {
        int mask = 0;
        for (int y = Math.min(sy, 0); y <= Math.max(sy, 0); y++) {
            for (int z = Math.min(sz, 0); z <= Math.max(sz, 0); z++) {
                for (int x = Math.min(sx, 0); x <= Math.max(sx, 0); x++) mask |= bit(x, y, z);
            }
        }
        return mask;
    }

    /** Draw anew the sections of {@code mask} round section {@code x, y, z} (section coordinates). */
    public static void mark(ClientLevel level, int x, int y, int z, int mask) {
        if (mask == 0) return;
        LevelRenderer renderer = Minecraft.getInstance().levelRenderer;
        for (int dy = -1; dy <= 1; dy++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    if ((mask & bit(dx, dy, dz)) != 0 || (mask & COLOURS) != 0 && coloured(level, x + dx, y + dy, z + dz)) {
                        renderer.setSectionDirty(x + dx, y + dy, z + dz);
                    }
                }
            }
        }
    }

    /** Whether the section may hold a block or a fluid whose colour is not its texture's (grass, leaves, water). */
    public static boolean coloured(ClientLevel level, int x, int y, int z) {
        LevelChunk chunk = level.getChunkSource().getChunk(x, z, false);
        int i = level.getSectionIndexFromSectionY(y);
        if (chunk == null || i < 0 || i >= chunk.getSectionsCount()) return false;
        LevelChunkSection section = chunk.getSection(i);
        if (section.hasOnlyAir()) return false;
        var colours = Minecraft.getInstance().getBlockColors().blockColors;
        return section.maybeHas(s -> !s.getFluidState().isEmpty() || colours.containsKey(s.getBlock()));
    }
}
