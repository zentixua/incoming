package ua.zentix.destruction.game;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.Tags;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.destruction.law.Stuffs;

/**
 * What a block of the game is to the laws, and what lies in the pile when it has fallen. Judged by tags, sound and shape, so blocks of
 * any mod have an answer; one object per state.
 */
public final class Materials {
    private static final Map<BlockState, Stuff> KNOWN = new ConcurrentHashMap<>();
    private static final Map<Block, BlockState> HALVES = new ConcurrentHashMap<>();

    private Materials() {}

    public static Stuff of(BlockState s) {
        if (s.isAir()) return Stuff.AIR;
        Stuff k = KNOWN.get(s);
        return k != null ? k : KNOWN.computeIfAbsent(s, Materials::judge);
    }

    /** Tags were loaded anew. */
    public static void forget() {
        KNOWN.clear();
        HALVES.clear();
    }

    /** Sound and resistance without a world: the game marks these two for blocks that answer by place. */
    @SuppressWarnings("deprecation")
    private static Stuff judge(BlockState s) {
        Block b = s.getBlock();
        if (b instanceof LiquidBlock || b instanceof BaseFireBlock) return Stuff.AIR;
        float hard = s.getDestroySpeed(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        if (hard < 0) return Stuffs.FIRM;
        if (s.is(BlockTags.LEAVES)) return Stuffs.LEAVES;
        VoxelShape shape;
        try {
            shape = s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        } catch (RuntimeException e) {
            // a block that asks the world for its shape
            return Stuffs.TRIFLE;
        }
        SoundType sound = s.getSoundType();
        if (b instanceof BushBlock || s.canBeReplaced()) return Stuffs.PLANT;
        if (shape.isEmpty()) return Stuffs.TRIFLE;
        if (b instanceof DoorBlock || b instanceof TrapDoorBlock) return Stuffs.DOOR;
        String name = BuiltInRegistries.BLOCK.getKey(b).getPath();
        if (b instanceof TransparentBlock || name.contains("glass")) return Stuffs.GLASS;
        if (b instanceof CrossCollisionBlock || s.is(BlockTags.FENCE_GATES)) return Stuffs.FENCE;
        double volume = shape.toAabbs().stream().mapToDouble(a -> a.getXsize() * a.getYsize() * a.getZsize()).sum();
        if (volume < .2 && !s.is(BlockTags.WALLS)) return Stuffs.TRIFLE;
        Stuff whole = kind(s, name, sound, hard);
        // things with contents do not fly: they spill where they stood
        if (s.hasBlockEntity()) return new Stuff(whole.name() + " with contents", whole.form(), whole.density(), whole.thickness(), whole.bend(), whole.turn(), whole.opens(), whole.cover(), whole.cut(), false, 0, whole.hold());
        if (volume > .9 || whole.form() != Stuff.Form.PLATE) return whole;
        double v = Math.max(.3, volume);
        Stuff.Hold h = whole.hold();
        return new Stuff(whole.name() + " part", whole.form(), whole.density() * v, whole.thickness(), whole.bend(), whole.turn(), whole.opens(), 1, whole.cut(), whole.natural(), whole.rubble(),
                new Stuff.Hold(h.weight() * v, h.shear() * v, h.pull() * v, h.crush() * v, h.stiffUp() * v, h.stiffSide() * v));
    }

    @SuppressWarnings("deprecation")
    private static Stuff kind(BlockState s, String name, SoundType sound, float hard) {
        if (s.is(BlockTags.LOGS)) return Stuffs.LOG;
        if (s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(BlockTags.SNOW) || s.is(Tags.Blocks.GRAVELS) || sound == SoundType.GRAVEL || sound == SoundType.SAND || sound == SoundType.GRASS || sound == SoundType.MUD
                || sound == SoundType.SOUL_SAND || sound == SoundType.SOUL_SOIL || sound == SoundType.SNOW || name.equals("clay")) return Stuffs.SOIL;
        if (s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.BASE_STONE_NETHER) || s.is(Tags.Blocks.ORES) || s.is(BlockTags.TERRACOTTA) || s.is(Tags.Blocks.STONES) || name.equals("end_stone") || name.equals("sandstone")
                || name.equals("red_sandstone") || name.equals("calcite") || name.equals("dripstone_block")) return Stuffs.ROCK;
        if (sound == SoundType.METAL || sound == SoundType.COPPER || sound == SoundType.NETHERITE_BLOCK || sound == SoundType.CHAIN || s.getBlock().getExplosionResistance() >= 600) return Stuffs.METAL;
        if (name.contains("concrete") || name.contains("smooth_") || name.contains("polished") || name.contains("quartz")) return Stuffs.CONCRETE;
        if (name.contains("tile") || name.contains("shingle")) return Stuffs.ROOF;
        if (sound == SoundType.WOOL || sound == SoundType.MOSS || sound == SoundType.MOSS_CARPET || sound == SoundType.SLIME_BLOCK || sound == SoundType.HONEY_BLOCK || s.is(BlockTags.WOOL) || name.equals("hay_block")) return Stuffs.GOODS;
        if (s.is(BlockTags.MINEABLE_WITH_AXE) || sound == SoundType.WOOD || sound == SoundType.BAMBOO_WOOD || sound == SoundType.CHERRY_WOOD || sound == SoundType.NETHER_WOOD) return Stuffs.BOARDS;
        if (name.contains("brick") && !name.contains("stone") && !name.contains("slate")) return Stuffs.BRICK;
        if (hard >= 1.2f && s.getBlock().getExplosionResistance() >= 3) return Stuffs.MASONRY;
        return hard >= .8f ? Stuffs.BRICK : Stuffs.GOODS;
    }

    // ---- the pile ----

    /** How the block lies after a fall with this turn: turned the way it fell, some as halves, so a pile is no stair of cubes. */
    public static BlockState lies(BlockState s, Quaternionf turn, int number) {
        int dice = number * 0x9E3779B9 >>> 24;
        if (dice < 80) {
            BlockState half = half(s.getBlock());
            if (half != null) return half;
        }
        if (s.hasProperty(BlockStateProperties.WATERLOGGED)) s = s.setValue(BlockStateProperties.WATERLOGGED, false);
        if (s.hasProperty(BlockStateProperties.AXIS)) return s.setValue(BlockStateProperties.AXIS, near(turn, s.getValue(BlockStateProperties.AXIS)).getAxis());
        if (s.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            Vector3f v = turn.transform(new Vector3f(s.getValue(BlockStateProperties.HORIZONTAL_FACING).step()));
            return s.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.getNearest(v.x, 0, v.z).getAxis().isHorizontal() ? Direction.getNearest(v.x, 0, v.z) : Direction.NORTH);
        }
        return s;
    }

    private static Direction near(Quaternionf turn, Direction.Axis axis) {
        Vector3f v = turn.transform(new Vector3f(Direction.get(Direction.AxisDirection.POSITIVE, axis).step()));
        return Direction.getNearest(v.x, v.y, v.z);
    }

    /** The slab of the same material by its name, as every mod names them; null: none. */
    private static BlockState half(Block b) {
        BlockState air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        BlockState h = HALVES.computeIfAbsent(b, k -> {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(k);
            String n = id.getPath();
            for (String t : new String[]{n, n.endsWith("s") ? n.substring(0, n.length() - 1) : n, n.replace("_planks", ""), n.replace("_block", "")}) {
                ResourceLocation at = id.withPath(t + "_slab");
                if (BuiltInRegistries.BLOCK.containsKey(at)) return BuiltInRegistries.BLOCK.get(at).defaultBlockState();
            }
            return air;
        });
        return h == air ? null : h;
    }
}
