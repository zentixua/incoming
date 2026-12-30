package ua.zentix.matter.blocks;

import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.objects.Reference2ShortOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

/**
 * The client's chunks as {@link BlockSource}: a section's block palette is copied on the game thread (the only one that
 * writes it on the client), its states become shapes on the worker. An absent chunk stands on the ground its distant terrain
 * gives ({@link Land#far}), else on the surface of the
 * nearest chunk the client holds toward the player.
 */
final class ClientBlocks implements BlockSource {
    private static final Logger LOG = LogUtils.getLogger();
    private final ClientLevel level;
    /** Shape numbers of the states met, for the {@link ShapeTable} they were numbered in; the worker's own. */
    private final Reference2ShortOpenHashMap<BlockState> numbers = new Reference2ShortOpenHashMap<>();
    @Nullable
    private ShapeTable numbered;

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
            LOG.warn("No collision shape of {} for gas", state, e);
            shape = state.canOcclude() ? GasShape.CLOSED : GasShape.OPEN;
        }
        short n = table.id(shape);
        numbers.put(state, n);
        return n;
    }

    @Override
    public int[] ground(int chunkX, int chunkZ) {
        int[] out = new int[17];
        out[16] = ClientGas.UNREAD;
        for (int i = 0; i < 16; i++) out[i] = ground(level, chunkX, chunkZ, i, out);
        return java.util.Arrays.copyOf(out, 16);
    }

    /** Height {@code i} of {@link #ground(int, int)} alone; {@code known[16]} keeps what the chunk's points share, {@link ClientGas#UNREAD} at first. */
    static int ground(ClientLevel level, int chunkX, int chunkZ, int i, int[] known) {
        double floor = ClientGas.land().far((chunkX << 4) + (i & 3) * 4 + 2, (chunkZ << 4) + (i >> 2) * 4 + 2);
        if (!Double.isNaN(floor)) return (int) Math.round(floor);
        if (known[16] == ClientGas.UNREAD) {
            known[16] = nearest(level, chunkX, chunkZ);
            if (known[16] == ClientGas.UNREAD) {
                known[16] = ClientGas.datum(level);
                if (known.length > 17) known[17] = 1;
            }
        }
        return known[16];
    }

    /** Surface at the near corner of the first held chunk on the way to the player; {@link ClientGas#UNREAD} when none is: then it is the ground of the last event, else sea level. */
    private static int nearest(ClientLevel level, int chunkX, int chunkZ) {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null) {
            ChunkPos here = client.player.chunkPosition();
            int dx = chunkX - here.x, dz = chunkZ - here.z, far = Math.max(Math.abs(dx), Math.abs(dz));
            for (int k = Math.min(far, client.options.getEffectiveRenderDistance() + 2); k >= 0; k--) {
                int x = here.x + (far == 0 ? 0 : dx * k / far), z = here.z + (far == 0 ? 0 : dz * k / far);
                LevelChunk c = level.getChunkSource().getChunk(x, z, false);
                if (c != null) return ClientGas.land().top(c, (x << 4) + (dx > 0 ? 15 : 0), (z << 4) + (dz > 0 ? 15 : 0)) + 1;
            }
        }
        return ClientGas.UNREAD;
    }
}
