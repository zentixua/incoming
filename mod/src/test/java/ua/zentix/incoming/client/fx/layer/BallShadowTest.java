package ua.zentix.incoming.client.fx.layer;

import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What the shadows of a nuclear ball stand on: the maps of the land, the shapes of blocks, and that the shader knows their measures. The ray itself: {@code tools/ball_shadow_gl.py}. */
class BallShadowTest {
    @BeforeAll
    static void blocks() {
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static String shader() throws IOException {
        try (InputStream in = BallShadowTest.class.getResourceAsStream("/assets/incoming/shaders/include/ball_shadow.glsl")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static double[] vector(String source, String name) {
        var m = Pattern.compile(name + " = vec3\\(([^)]*)\\)").matcher(source);
        assertTrue(m.find(), name);
        return java.util.Arrays.stream(m.group(1).split(",")).mapToDouble(Double::parseDouble).toArray();
    }

    @Test
    void theShaderKnowsTheMapsMeasures() throws IOException {
        String s = shader();
        assertEquals(List.of((double) BallGround.NEAR, (double) BallGround.MIDDLE, (double) BallGround.FAR), java.util.Arrays.stream(vector(s, "BALL_REACH")).boxed().toList());
        assertEquals(List.of((double) Solids.SIZE_XZ, (double) Solids.SIZE_Y, (double) Solids.SIZE_XZ), java.util.Arrays.stream(vector(s, "BALL_WINDOW")).boxed().toList());
        for (int map = 0; map < BallGround.MAPS; map++) {
            int half = BallGround.SIDE[map] * BallGround.CELL[map] / 2, reach = new int[]{BallGround.NEAR, BallGround.MIDDLE, BallGround.FAR}[map];
            assertTrue(half - reach >= 2 * BallGround.TILE * BallGround.CELL[map], "two spare tiles of map " + map);
            assertEquals(0, BallGround.PERIOD % (BallGround.SIDE[map] * BallGround.CELL[map]), "the eye's place is kept modulo a whole number of maps");
            assertTrue(s.contains("texel & ((" + BallGround.SIDE[map] + " >> lod) - 1)"));
        }
        assertTrue(s.contains("code == " + SolidShapes.SOLID) && s.contains("code == " + SolidShapes.LEAF));
        // the block window holds what the ray asks of it, wherever in its section the eye stands
        assertTrue(s.contains(BallShadow.SEES + ".0 - 24.0 * u") && s.contains(BallShadow.SEES_UP + ".0 - 6.0 * u"));
        assertTrue(Solids.SIZE_XZ / 2 - 16 >= BallShadow.SEES && Solids.SIZE_Y / 2 - 10 >= BallShadow.SEES_UP);
    }

    /** Nothing under a cell of any mip level stands higher than the level says, or a ray would step over it. */
    @Test
    void aMipLevelHoldsTheHighestOfItsFour() {
        FloatBuffer b = FloatBuffer.allocate(BallGround.TILE_FLOATS);
        var r = new java.util.Random(3);
        for (int i = 0; i < 256; i++) b.put(i, r.nextFloat() * 100);
        float top = BallGround.mips(b, 0);
        int from = 0;
        for (int n = 16, cell = 1; n > 0; from += n * n, n /= 2, cell *= 2) {
            for (int j = 0; j < n; j++) for (int i = 0; i < n; i++) {
                float highest = 0;
                for (int z = 0; z < cell; z++) for (int x = 0; x < cell; x++) highest = Math.max(highest, b.get((j * cell + z) * 16 + i * cell + x));
                assertEquals(highest, b.get(from + j * n + i), n + " at " + i + " " + j);
            }
        }
        assertEquals(BallGround.TILE_FLOATS, from);
        assertEquals(top, b.get(from - 1));
    }

    /** Every tile once, the nearest first; of a coarse map first those past the finer one. */
    @Test
    void tilesAreReadFromTheEyeOutward() {
        short[] o = BallGround.order(32, 0);
        var all = new java.util.HashSet<Integer>();
        int last = 0;
        for (int i = 0; i < o.length; i += 2) {
            assertTrue(all.add(o[i] * 1000 + o[i + 1]));
            int far = Math.max(Math.abs(2 * o[i] + 1), Math.abs(2 * o[i + 1] + 1));
            assertTrue(far >= last);
            last = far;
        }
        assertEquals(64 * 64, all.size());
        short[] coarse = BallGround.order(16, 7);
        assertTrue(Math.max(Math.abs(coarse[0]), Math.abs(coarse[1])) >= 5);
        assertEquals(2 * 32 * 32, coarse.length);
    }

    @Test
    void blocksHoldBackLightByTheirShape() {
        assertEquals(SolidShapes.SOLID, SolidShapes.code(Blocks.STONE.defaultBlockState()));
        assertEquals(SolidShapes.LEAF, SolidShapes.code(Blocks.OAK_LEAVES.defaultBlockState()));
        for (var clear : List.of(Blocks.AIR, Blocks.GLASS, Blocks.GLASS_PANE, Blocks.RED_STAINED_GLASS, Blocks.ICE, Blocks.WATER, Blocks.SHORT_GRASS, Blocks.POPPY, Blocks.TORCH, Blocks.BARRIER))
            assertEquals(0, SolidShapes.code(clear.defaultBlockState()), clear.toString());
        assertEquals(0.5f, SolidShapes.top(Blocks.STONE_SLAB.defaultBlockState()));
        assertEquals(1f, SolidShapes.top(Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP)));
        assertEquals(SolidShapes.SOLID, SolidShapes.code(Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.DOUBLE)));
        assertEquals(15 / 16f, SolidShapes.top(Blocks.DIRT_PATH.defaultBlockState()));
        assertEquals(2 / 8f, SolidShapes.top(Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 2)));
        assertEquals(1f, SolidShapes.top(Blocks.OAK_STAIRS.defaultBlockState()));
        // equal shapes share a number, and part blocks stay under the half that ordinary fire takes for a whole one
        assertEquals(SolidShapes.code(Blocks.STONE_SLAB.defaultBlockState()), SolidShapes.code(Blocks.OAK_SLAB.defaultBlockState()));
        for (var part : List.of(Blocks.OAK_STAIRS, Blocks.OAK_DOOR, Blocks.COBBLESTONE_WALL, Blocks.CHEST, Blocks.OAK_FENCE)) {
            int c = SolidShapes.code(part.defaultBlockState());
            assertTrue(c > 0 && c <= SolidShapes.MOST && c / 255f < 0.5f, part.toString());
        }
        // a closed door is a thin board across the whole of its opening
        float[] door = SolidShapes.row(Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH).getShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO), 0);
        assertEquals(1f, door[7]);
        assertEquals(3 / 16f, door[6] - door[2], 1e-6f);
        assertEquals(1f, door[4] - door[0]);
        // rails of a fence are drawn with gaps
        float[] fence = SolidShapes.row(Blocks.OAK_FENCE.defaultBlockState().setValue(FenceBlock.EAST, true).getShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO), 0.5f);
        assertTrue(fence[7] >= 1 && fence[3] == 0.5f);
    }
}
