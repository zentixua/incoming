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
import ua.zentix.base.api.Sea;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.SectionMarks;
import ua.zentix.incoming.client.far.GroundChanges;
import ua.zentix.incoming.client.map.TerrainTiles;
import ua.zentix.matter.blocks.Land;
import ua.zentix.matter.source.Dust;
import ua.zentix.scene.view.SceneDepth;
import ua.zentix.incoming.client.matter.source.Ground;
import ua.zentix.incoming.warhead.GroundMaterial;
import ua.zentix.base.api.DustTop;

import java.util.OptionalInt;

/** Our ground for the matter engine: distant terrain ({@link TerrainTiles}), our heights and our kinds of ground. */
public class OurLand implements Land {
    /** The tags' names before the engine had its own ({@link Land#PASSES}, {@link Land#HOLDS}): packs may still add to them. */
    private static final TagKey<Block> OLD_PASSES = TagKey.create(Registries.BLOCK, Incoming.id("gas_passes")), OLD_HOLDS = TagKey.create(Registries.BLOCK, Incoming.id("gas_holds"));

    @Override public int top(LevelChunk chunk, int x, int z) { return DustTop.top(chunk, x, z); }

    @Override public boolean @Nullable [] surface(LevelChunk chunk) { return SectionMarks.surface(chunk); }

    /** Under a canopy the forest floor. */
    @Override
    public double far(int x, int z) {
        Boolean drawn = read;
        if (drawn == null) read = drawn = SceneDepth.landBeyond();
        return drawn ? floor(x, z) : low(OurLand::floor, x, z);
    }

    /** Whether another mod drew the far land when its heights were read; null: none read yet. */
    @Nullable private static volatile Boolean read;

    private static double floor(int x, int z) {
        double floor = TerrainTiles.dustGround(x, z);
        if (!Double.isNaN(floor)) return floor;
        OptionalInt top = TerrainTiles.height(x, z);
        return top.isPresent() ? top.getAsInt() : Double.NaN;
    }

    /** What stands on the land is looked for so far round, m, and may rise over it by so many m: a tower is some 50 m wide, dust stands 20 m and more over it (est.). */
    private static final int ROUND_TOWER = 24, RISES = 6;

    /**
     * The ground beyond the chunks where no other mod draws it: without what stands on it. Dust flowed round a tower the game does not show, and the sky
     * shone through the brown wall by its outline.
     */
    static double low(java.util.function.ToDoubleBiFunction<Integer, Integer> floor, int x, int z) {
        double own = floor.applyAsDouble(x, z);
        if (Double.isNaN(own)) return own;
        double[] round = new double[8];
        for (int i = 0; i < 8; i++) {
            double h = floor.applyAsDouble(x + (int) Math.round(ROUND_TOWER * Math.cos(i * Math.PI / 4)), z + (int) Math.round(ROUND_TOWER * Math.sin(i * Math.PI / 4)));
            round[i] = Double.isNaN(h) ? own : h;
        }
        java.util.Arrays.sort(round);
        return Math.min(own, round[2] + RISES);
    }

    @Override public Dust farKind(int x, int z) { return far(TerrainTiles::color, x, z).dust; }
    @Override public boolean farKnown(int x, int z) { return TerrainTiles.color(x, z) >= 0; }
    @Override public Dust kind(BlockState block) { return ground(block).dust; }
    @Override public int sea(ClientLevel level) { return Sea.of(level); }

    /** With the far land drawn by another mod, or no longer, every height beyond the chunks is another. */
    @Override
    public long changes() {
        Boolean drawn = read;
        if (drawn != null && drawn != SceneDepth.landBeyond()) {
            read = !drawn;
            GroundChanges.all();
        }
        return GroundChanges.head();
    }

    /** A tower's foot is looked for round it ({@link #low}). */
    @Override public int round() { return SceneDepth.landBeyond() ? 0 : ROUND_TOWER; }

    @Override public boolean since(long changes, Area to) { return GroundChanges.since(changes, to::changed); }
    @Override public boolean passes(BlockState block) { return Land.super.passes(block) || block.is(OLD_PASSES); }
    @Override public boolean holds(BlockState block) { return Land.super.holds(block) || block.is(OLD_HOLDS); }

    /** Ground by the map's colour, far beyond the chunks; unknown: turf, which gives little. */
    private static Ground kind(int color) {
        if (color == MapColor.WATER.id) return Ground.WATER;
        if (color == MapColor.SAND.id || color == MapColor.COLOR_ORANGE.id) return Ground.SAND;
        if (color == MapColor.SNOW.id) return Ground.SNOW;
        if (color == MapColor.DIRT.id || color == MapColor.CLAY.id) return Ground.SOIL;
        if (color < 0 || color == MapColor.NONE.id || color == MapColor.GRASS.id || color == MapColor.PLANT.id || color == MapColor.PODZOL.id || color == MapColor.COLOR_GREEN.id) return Ground.TURF;
        return color == MapColor.STONE.id || color == MapColor.DEEPSLATE.id || color == MapColor.ICE.id ? Ground.STONE : Ground.TOWN;
    }

    /**
     * Snow lies on the land, not on one roof or one hill's top: so many m from a place most of it is as white (est.). White concrete and wool have snow's colour on the map, and
     * the wave blew white clouds off roofs; those off a cap of snow some 100 m wide stood as white spots in the brown wall.
     */
    private static final int LIES = 64;

    /** Ground by the map there, with what lies round it. */
    static Ground far(java.util.function.IntBinaryOperator map, int x, int z) {
        Ground g = kind(map.applyAsInt(x, z));
        if (g != Ground.SNOW) return g;
        int white = 0;
        for (int i = 0; i < 8; i++) if (map.applyAsInt(x + (int) Math.round(LIES * Math.cos(i * Math.PI / 4)), z + (int) Math.round(LIES * Math.sin(i * Math.PI / 4))) == MapColor.SNOW.id) white++;
        return white >= 5 ? g : Ground.TOWN;
    }

    /** Rings round a strike where the land is looked at, m (est.): past the hole and the crater, whose earth is bare whatever grew there. */
    private static final int[] ROUND = {8, 16, 32};

    /** Grass grows on most of the land round a strike; {@code turf}: at so many blocks east and south of it. */
    static boolean grown(java.util.function.BiPredicate<Integer, Integer> turf) {
        int n = 0, of = 0;
        for (int r : ROUND) for (int i = 0; i < 8; i++, of++) if (turf.test((int) Math.round(r * Math.cos(i * Math.PI / 4)), (int) Math.round(r * Math.sin(i * Math.PI / 4)))) n++;
        return 2 * n > of;
    }

    /** What most of the land round a strike is; {@code surface}: at so many blocks east and south of it. */
    static Ground most(java.util.function.BiFunction<Integer, Integer, Ground> surface) {
        int[] n = new int[Ground.values().length]; Ground most = Ground.TURF;
        for (int r : ROUND) for (int i = 0; i < 8; i++) { Ground g = surface.apply((int) Math.round(r * Math.cos(i * Math.PI / 4)), (int) Math.round(r * Math.sin(i * Math.PI / 4))); if (++n[g.ordinal()] > n[most.ordinal()]) most = g; }
        return most;
    }

    /** Walls round a strike that stop what runs along the ground: at least so high, m, and so steep, seen from it (est.); looked for so far, m. */
    private static final double WALL = 2, STEEP = 0.5, LOOK = 48;

    /**
     * How far the ground lies open round a strike, m: to the farthest of the walls when it stands in a bowl, an old crater or a quarry, else without end.
     * {@code rise}: the ground so many blocks east and south of it, m above its own.
     */
    public static double open(java.util.function.ToDoubleBiFunction<Integer, Integer> rise) {
        if (rise.applyAsDouble(0, 0) > WALL) return Double.POSITIVE_INFINITY;
        double far = 0;
        for (int i = 0; i < 8; i++) {
            double x = Math.cos(i * Math.PI / 4), z = Math.sin(i * Math.PI / 4), d = 2;
            while (d <= LOOK && rise.applyAsDouble((int) Math.round(d * x), (int) Math.round(d * z)) < Math.max(WALL, STEEP * d)) d++;
            if (d > LOOK) return Double.POSITIVE_INFINITY;
            far = Math.max(far, d);
        }
        return far;
    }

    /** What lies on top there; beyond the chunks, by the map's colour. */
    static Ground surface(ClientLevel level, int x, int z) {
        LevelChunk c = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
        return c == null ? far(TerrainTiles::color, x, z) : ground(c.getBlockState(new net.minecraft.core.BlockPos(x, DustTop.top(c, x, z), z)));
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
