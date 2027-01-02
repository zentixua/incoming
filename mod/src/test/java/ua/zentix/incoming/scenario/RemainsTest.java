package ua.zentix.incoming.scenario;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.FluidState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.GameRegistries;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** What {@code tools/mp_scenario.sh house} is told of its house: the hole of the blast is no fall, what is gone from above it is; nothing may hang. */
class RemainsTest {
    private static final BoundingBox BOX = new BoundingBox(-4, -1, -4, 8, 8, 8);
    private final Map<BlockPos, Block> plan = new HashMap<>();
    private final Map<BlockPos, Block> world = new HashMap<>();

    @BeforeAll
    static void registries() {
        GameRegistries.start();
    }

    /** A wall five high and five long on the ground. */
    @BeforeEach
    void build() {
        for (BlockPos p : BlockPos.betweenClosed(0, 0, 0, 4, 4, 0)) plan.put(p.immutable(), Blocks.BRICKS);
        world.putAll(plan);
        for (BlockPos p : BlockPos.betweenClosed(-4, -1, -4, 8, -1, 8)) world.put(p.immutable(), Blocks.GRASS_BLOCK);
    }

    private Remains remains() {
        return Remains.of(new BlockGetter() {
            @Override public BlockState getBlockState(BlockPos p) { return world.getOrDefault(p, Blocks.AIR).defaultBlockState(); }
            @Override public FluidState getFluidState(BlockPos p) { return getBlockState(p).getFluidState(); }
            @Override public BlockEntity getBlockEntity(BlockPos p) { return null; }
            @Override public int getHeight() { return 32; }
            @Override public int getMinBuildHeight() { return -16; }
        }, BOX, plan, 3);
    }

    @Test
    void untouchedAllStands() {
        assertEquals(new Remains(25, 0, 0), remains());
    }

    @Test
    void theBlastsOwnHoleIsNoFall() {
        for (int x = 1; x < 4; x++) {
            world.remove(new BlockPos(x, 1, 0));
            world.put(new BlockPos(x, 0, 2), Blocks.BRICKS);     // thrown out, it lies before the wall
        }
        assertEquals(new Remains(22, 0, 0), remains());
    }

    @Test
    void whatIsGoneFromAboveItFell() {
        for (int x = 0; x < 5; x++) {
            world.remove(new BlockPos(x, 4, 0));
            world.put(new BlockPos(x, 0, 2), Blocks.BRICKS);     // no block fewer in all
        }
        world.put(new BlockPos(0, 4, 0), Blocks.FIRE);
        assertEquals(new Remains(20, 5, 0), remains());
    }

    @Test
    void anotherBlockInItsPlaceIsNotTheHouse() {
        world.put(new BlockPos(2, 4, 0), Blocks.SMOOTH_STONE);
        assertEquals(new Remains(24, 1, 0), remains());
    }

    @Test
    void whatNothingBearsHangs() {
        for (int x = 0; x < 5; x++) world.remove(new BlockPos(x, 2, 0));
        assertEquals(new Remains(20, 0, 10), remains());
    }
}
