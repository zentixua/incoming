package ua.zentix.matter.blocks;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;
import ua.zentix.matter.source.Dust;

/**
 * What the engine cannot know of the world by itself: the ground beyond the client's chunks, and what kind the ground is. As it stands here
 * it knows the loaded chunks and nothing beyond them. Game thread, but {@link #passes} and {@link #holds}: any thread.
 */
public interface Land {
    /** The block of a column that dust lies on; of a chunk in hand. */
    default int top(LevelChunk chunk, int x, int z) { return chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15); }

    /** Of a chunk that has just come again: the columns (x, then z) whose {@link #top} may be another now; null: all, or not known. Asked as its {@code ChunkEvent.Load} is told. */
    default boolean @Nullable [] surface(LevelChunk chunk) { return null; }

    /** Ground (first air) where no chunk is loaded; NaN: not known. */
    default double far(int x, int z) { return Double.NaN; }

    /** So far round a place its {@link #far} height asks, blocks. */
    default int round() { return 0; }

    /** The kind of ground there. */
    default Dust farKind(int x, int z) { return Dust.EARTH; }

    /** Whether anything tells of that kind; else it is a guess. */
    default boolean farKnown(int x, int z) { return true; }

    /** The kind of ground this block is. */
    default Dust kind(BlockState block) { return Dust.EARTH; }

    /** First air over still sea water: the ground where nothing else is known. */
    default int sea(ClientLevel level) { return 63; }

    /** Grows with every change of the ground, near or far. */
    default long changes() { return 0; }

    /** Names the blocks changed since {@code changes}; false: too long ago to tell, all may have changed. */
    default boolean since(long changes, Area to) { return true; }

    /** Blocks from (x0, z0) to (x1, z1), both included. */
    interface Area { void changed(int x0, int z0, int x1, int z1); }

    /** Block tag {@code matter:gas_passes}: leaves, fences, bars, carpets, scaffolding, and what a pack adds. */
    TagKey<Block> PASSES = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("matter", "gas_passes"));
    /** Block tag {@code matter:gas_holds}: powder snow, and what a pack adds. */
    TagKey<Block> HOLDS = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("matter", "gas_holds"));

    /** Gas passes this block whatever its collision. Its fluid still holds. */
    default boolean passes(BlockState block) { return block.is(PASSES); }

    /** This block holds gas on every side whatever its collision. */
    default boolean holds(BlockState block) { return block.is(HOLDS); }
}
