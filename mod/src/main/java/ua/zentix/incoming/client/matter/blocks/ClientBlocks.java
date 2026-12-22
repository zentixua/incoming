package ua.zentix.incoming.client.matter.blocks;

import it.unimi.dsi.fastutil.objects.Reference2ShortOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.map.TerrainTiles;
import ua.zentix.incoming.util.Terrain;

import java.util.OptionalInt;

/**
 * The client's chunks as {@link BlockSource}: a section's block palette is copied on the game thread (the only one that
 * writes it on the client), its states become shapes on the worker. An absent chunk stands on the ground its distant terrain
 * gives ({@link TerrainTiles}: LSS, Voxy or Distant Horizons; under a canopy the forest floor), else on the surface of the
 * nearest chunk the client holds toward the player.
 */
final class ClientBlocks implements BlockSource {
    private final ClientLevel level;
    /** Shape numbers of the states met, for the {@link ShapeTable} they were numbered in; the worker's own. */
    private final Reference2ShortOpenHashMap<BlockState> numbers = new Reference2ShortOpenHashMap<>();
    @Nullable
    private ShapeTable numbered;

    /** Ground where the last event was: the only height known before any chunk came. */
    static int datum = Integer.MIN_VALUE;

    ClientBlocks(ClientLevel level) {
        this.level = level;
        numbers.defaultReturnValue((short) -1);
    }

    @Override
    public int minSection() {
        return level.getMinSection();
    }

    @Override
    public int maxSection() {
        return level.getMaxSection();
    }

    @Nullable
    @Override
    public Column column(int chunkX, int chunkZ) {
        LevelChunk chunk = level.getChunkSource().getChunk(chunkX, chunkZ, false);
        return chunk == null ? null : y -> section(chunk.getSection(chunk.getSectionIndexFromSectionY(y)));
    }

    private SectionBlocks section(LevelChunkSection section) {
        if (section.hasOnlyAir()) return SectionBlocks.OPEN;
        PalettedContainer<BlockState> states = section.getStates();
        // most of the underground: every palette entry is a plain full block
        if (!states.maybeHas(s -> !BlockGas.solid(s))) return SectionBlocks.CLOSED;
        PalettedContainer<BlockState> copy = states.copy();
        return (table, out) -> shapes(copy, table, out);
    }

    private void shapes(PalettedContainer<BlockState> states, ShapeTable table, short[] out) {
        if (numbered != table) {
            numbers.clear();
            numbered = table;
        }
        BlockState last = null;
        short number = 0;
        for (int y = 0, i = 0; y < 16; y++)
            for (int z = 0; z < 16; z++)
                for (int x = 0; x < 16; x++, i++) {
                    BlockState s = states.get(x, y, z);
                    if (s != last) {
                        number = number(s, table);
                        last = s;
                    }
                    out[i] = number;
                }
    }

    private short number(BlockState state, ShapeTable table) {
        if (numbers.containsKey(state)) return numbers.getShort(state);
        GasShape shape;
        try {
            shape = BlockGas.shape(state);
        } catch (RuntimeException | LinkageError | StackOverflowError e) {
            // a mod's block shape may fail outside its world: a block that hides its neighbours is taken as full
            Incoming.LOG.warn("No collision shape of {} for gas", state, e);
            shape = state.canOcclude() ? GasShape.CLOSED : GasShape.OPEN;
        }
        short n = table.id(shape);
        numbers.put(state, n);
        return n;
    }

    @Override
    public int[] ground(int chunkX, int chunkZ) {
        int[] out = new int[16];
        int near = Integer.MIN_VALUE;
        for (int i = 0; i < 16; i++) {
            int x = (chunkX << 4) + (i & 3) * 4 + 2, z = (chunkZ << 4) + (i >> 2) * 4 + 2;
            double floor = TerrainTiles.dustGround(x, z);
            if (Double.isNaN(floor)) {
                OptionalInt top = TerrainTiles.height(x, z);
                if (top.isEmpty() && near == Integer.MIN_VALUE) near = nearest(chunkX, chunkZ);
                floor = top.isPresent() ? top.getAsInt() : near;
            }
            out[i] = (int) Math.round(floor);
        }
        return out;
    }

    /** Surface at the near corner of the first held chunk on the way to the player; when none is, the ground of the last event, else sea level. */
    private int nearest(int chunkX, int chunkZ) {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null) {
            ChunkPos here = client.player.chunkPosition();
            int dx = chunkX - here.x, dz = chunkZ - here.z, far = Math.max(Math.abs(dx), Math.abs(dz));
            for (int k = Math.min(far, client.options.getEffectiveRenderDistance() + 2); k >= 0; k--) {
                int x = here.x + (far == 0 ? 0 : dx * k / far), z = here.z + (far == 0 ? 0 : dz * k / far);
                LevelChunk c = level.getChunkSource().getChunk(x, z, false);
                if (c != null) return c.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, dx > 0 ? 15 : 0, dz > 0 ? 15 : 0) + 1;
            }
        }
        return datum != Integer.MIN_VALUE ? datum : Terrain.sea(level);
    }
}
