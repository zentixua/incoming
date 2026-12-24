package ua.zentix.destruction.game;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import ua.zentix.base.api.BlockFacts;
import ua.zentix.base.api.BlockWindow;
import ua.zentix.base.api.Material;
import ua.zentix.destruction.law.Cut;
import ua.zentix.destruction.law.Stuff;

/** The shared facts of a block as the laws read them, and what lies in the pile when it has fallen. */
public final class Materials {
    private static final Map<Block, BlockState> HALVES = new ConcurrentHashMap<>();
    private static final Map<Stuff, Stuff> LAND = new ConcurrentHashMap<>();
    private static final int[][] OVER = {{0, 1, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}};
    /** Wider than the rock one charge grinds, blocks. */
    private static final int INLAND = 24;
    /** By state number; an answer is immutable, so threads may race to write the same one. */
    private static volatile Stuff[] known = new Stuff[0];

    private Materials() {}

    public static Stuff of(BlockState s) {
        if (s.isAir()) return Stuff.AIR;
        Stuff[] all = known;
        if (all.length == 0) known = all = new Stuff[Block.BLOCK_STATE_REGISTRY.size()];
        int id = Block.getId(s);
        Stuff k = all[id];
        return k != null ? k : (all[id] = judge(s));
    }

    /**
     * The same for a block in its place. Broken rock deep in the land is still land: cobbles with nothing but ground and more cobbles all round them.
     * Those of a house have air on some side, so a wall of them is a wall.
     */
    public static Stuff of(BlockWindow w, int x, int y, int z) {
        if (!w.known(x, y, z)) return Stuff.UNKNOWN;
        BlockState s = w.at(x, y, z);
        Stuff is = of(s);
        if (!cobbles(s)) return is;
        boolean by = false;
        for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            if (!w.known(x + dx, y + dy, z + dz)) continue;
            BlockState n = w.at(x + dx, y + dy, z + dz);
            if (cobbles(n)) continue;
            if (!of(n).natural()) return is;
            // what is under it says nothing: a thick wall stands on the ground too
            by |= dy >= 0;
        }
        return by || inland(w, x, y, z) ? LAND.computeIfAbsent(is, Stuff::ground) : is;
    }

    /** Whether cobbles go on into other ground, up or to a side: the core of a thick wall ends in air. */
    private static boolean inland(BlockWindow w, int x, int y, int z) {
        for (int[] o : OVER) for (int k = 2; k <= INLAND; k++) {
            int nx = x + k * o[0], ny = y + k * o[1], nz = z + k * o[2];
            if (!w.known(nx, ny, nz)) break;
            BlockState s = w.at(nx, ny, nz);
            if (cobbles(s)) continue;
            if (of(s).natural()) return true;
            break;
        }
        return false;
    }

    /** What rock is ground to ({@link #ground}), as far as it is not natural by itself. */
    public static boolean cobbles(BlockState s) {
        return s.is(Blocks.COBBLESTONE) || s.is(Blocks.COBBLED_DEEPSLATE);
    }

    /** Data was loaded anew. */
    public static void forget() {
        known = new Stuff[0];
        HALVES.clear();
        LAND.clear();
    }

    private static Stuff judge(BlockState s) {
        BlockFacts f = BlockFacts.of(s);
        if (f.material().form() == Material.Form.VOID) return Stuff.AIR;
        Stuff whole = Stuff.of(f.material(), f.share());
        return s.hasBlockEntity() && whole.solid() ? whole.spills() : whole;
    }

    /** What a block of rock or masonry is ground to where it stands: stone to its cobbles, the rest to gravel; null: it stays (soil, wood, a machine, a chest, half a block). */
    public static BlockState ground(BlockState s) {
        BlockFacts f = BlockFacts.of(s);
        if (f.material().form() != Material.Form.PLATE || f.share() < 1 || s.hasBlockEntity() || of(s).cut().ordinal() < Cut.ROCK.ordinal()) return null;
        BlockState to = s.is(BlockTags.DEEPSLATE_ORE_REPLACEABLES) ? Blocks.COBBLED_DEEPSLATE.defaultBlockState()
                : s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.STONE_ORE_REPLACEABLES) || s.is(Blocks.COBBLESTONE) ? Blocks.COBBLESTONE.defaultBlockState() : Blocks.GRAVEL.defaultBlockState();
        return s.is(to.getBlock()) || s.is(Blocks.COBBLED_DEEPSLATE) ? null : to;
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
