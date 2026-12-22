package ua.zentix.incoming.client.matter;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.MapColor;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.far.GroundChanges;
import ua.zentix.incoming.client.map.TerrainTiles;
import ua.zentix.incoming.client.matter.blocks.Land;
import ua.zentix.incoming.client.matter.source.Dust;
import ua.zentix.incoming.client.matter.source.Ground;
import ua.zentix.incoming.util.Terrain;
import ua.zentix.incoming.warhead.GroundMaterial;

import java.util.OptionalInt;

/** Our ground for the matter engine: distant terrain ({@link TerrainTiles}), our heights and our kinds of ground. */
public final class OurLand implements Land {
    /** Gas passes whatever the collision: leaves, fences, bars, carpets, scaffolding. */
    private static final TagKey<Block> PASSES = TagKey.create(Registries.BLOCK, Incoming.id("gas_passes"));
    /** Gas is held on every side whatever the collision: powder snow, and what a pack adds. */
    private static final TagKey<Block> HOLDS = TagKey.create(Registries.BLOCK, Incoming.id("gas_holds"));

    @Override public int top(LevelChunk chunk, int x, int z) { return Terrain.dustTop(chunk, x, z); }

    /** Under a canopy the forest floor. */
    @Override
    public double far(int x, int z) {
        double floor = TerrainTiles.dustGround(x, z);
        if (!Double.isNaN(floor)) return floor;
        OptionalInt top = TerrainTiles.height(x, z);
        return top.isPresent() ? top.getAsInt() : Double.NaN;
    }

    @Override public Dust farKind(int x, int z) { return kind(TerrainTiles.color(x, z)).dust; }
    @Override public Dust kind(BlockState block) { return ground(block).dust; }
    @Override public int sea(ClientLevel level) { return Terrain.sea(level); }
    @Override public long changes() { return GroundChanges.head(); }
    @Override public boolean since(long changes, Area to) { return GroundChanges.since(changes, to::changed); }
    @Override public boolean passes(BlockState block) { return block.is(PASSES); }
    @Override public boolean holds(BlockState block) { return block.is(HOLDS); }

    /** Ground by the map's colour, far beyond the chunks; unknown: turf, which gives little. */
    private static Ground kind(int color) {
        if (color == MapColor.WATER.id) return Ground.WATER;
        if (color == MapColor.SAND.id || color == MapColor.COLOR_ORANGE.id) return Ground.SAND;
        if (color == MapColor.SNOW.id) return Ground.SNOW;
        if (color == MapColor.DIRT.id || color == MapColor.CLAY.id) return Ground.SOIL;
        if (color < 0 || color == MapColor.NONE.id || color == MapColor.GRASS.id || color == MapColor.PLANT.id || color == MapColor.PODZOL.id || color == MapColor.COLOR_GREEN.id) return Ground.TURF;
        return color == MapColor.STONE.id || color == MapColor.DEEPSLATE.id || color == MapColor.ICE.id ? Ground.STONE : Ground.TOWN;
    }

    static Ground ground(BlockState b) {
        if (!b.getFluidState().isEmpty()) return b.getFluidState().is(FluidTags.WATER) ? Ground.WATER : Ground.STONE;
        if (b.is(Blocks.GRASS_BLOCK) || b.is(Blocks.PODZOL) || b.is(Blocks.MYCELIUM) || b.is(BlockTags.LEAVES)) return Ground.TURF;
        Ground g = ground(GroundMaterial.of(b));
        return g != Ground.STONE || b.is(BlockTags.BASE_STONE_OVERWORLD) || b.is(BlockTags.ICE) || b.is(Blocks.BEDROCK) ? g : Ground.TOWN;
    }

    static Ground ground(@Nullable GroundMaterial m) {
        return switch (m) {
            case DIRT, GRAVEL -> Ground.SOIL;
            case SAND -> Ground.SAND;
            case SNOW -> Ground.SNOW;
            case WOOD -> Ground.WOOD;
            case BRICK, TERRACOTTA -> Ground.BRICK;
            case WATER -> Ground.WATER;
            case null, default -> Ground.STONE;
        };
    }
}
