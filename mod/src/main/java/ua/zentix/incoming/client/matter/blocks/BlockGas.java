package ua.zentix.incoming.client.matter.blocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import ua.zentix.incoming.Incoming;

import java.util.ArrayList;
import java.util.List;

/**
 * What a block state leaves to gas: its collision shape (glass, closed doors and trapdoors hold where their leaf stands, open
 * ones pass beside it, slabs and stairs half) and its fluid, with two block tags for what collision gets wrong.
 */
public final class BlockGas {
    private BlockGas() {}

    /** Gas passes whatever the collision: leaves, fences, bars, carpets, scaffolding. The block's fluid still holds. */
    static final TagKey<Block> PASSES = TagKey.create(Registries.BLOCK, Incoming.id("gas_passes"));
    /** Gas is held on every side whatever the collision: powder snow, and what a pack adds. */
    static final TagKey<Block> HOLDS = TagKey.create(Registries.BLOCK, Incoming.id("gas_holds"));

    /**
     * A plain full block, by what vanilla caches in the state; mud, soul sand and full snow count though one sinks into them.
     * Blocks of dynamic shape are not cached and would run their mod's code here, on the game thread: their shape decides.
     */
    public static boolean solid(BlockState state) {
        return !state.getBlock().hasDynamicShape() && state.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) && !state.is(PASSES);
    }

    static GasShape shape(BlockState state) {
        FluidState fluid = state.getFluidState();
        if (state.is(HOLDS) || solid(state) || fluid.isSource()) return GasShape.CLOSED;
        List<double[]> boxes = new ArrayList<>();
        // 8 of 9 is a falling column or a full block of flow
        if (!fluid.isEmpty()) {
            if (fluid.getAmount() >= 8) return GasShape.CLOSED;
            boxes.add(new double[]{0, 0, 0, 1, fluid.getOwnHeight(), 1});
        }
        if (!state.isAir() && !state.is(PASSES))
            for (AABB b : state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).toAabbs())
                boxes.add(new double[]{b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ});
        return boxes.isEmpty() ? GasShape.OPEN : GasShape.of(boxes.toArray(double[][]::new));
    }
}
