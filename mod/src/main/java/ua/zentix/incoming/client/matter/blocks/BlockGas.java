package ua.zentix.incoming.client.matter.blocks;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;

/**
 * What a block state leaves to gas: its collision shape (glass, closed doors and trapdoors hold where their leaf stands, open
 * ones pass beside it, slabs and stairs half) and its fluid, with {@link Land} for what collision gets wrong.
 */
public final class BlockGas {
    private BlockGas() {}

    /**
     * A plain full block, by what vanilla caches in the state; mud, soul sand and full snow count though one sinks into them.
     * Blocks of dynamic shape are not cached and would run their mod's code here, on the game thread: their shape decides.
     */
    public static boolean solid(BlockState state) {
        return !state.getBlock().hasDynamicShape() && state.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) && !ClientGas.land().passes(state);
    }

    static GasShape shape(BlockState state) {
        FluidState fluid = state.getFluidState();
        if (ClientGas.land().holds(state) || solid(state) || fluid.isSource()) return GasShape.CLOSED;
        List<double[]> boxes = new ArrayList<>();
        // 8 of 9 is a falling column or a full block of flow
        if (!fluid.isEmpty()) {
            if (fluid.getAmount() >= 8) return GasShape.CLOSED;
            boxes.add(new double[]{0, 0, 0, 1, fluid.getOwnHeight(), 1});
        }
        if (!state.isAir() && !ClientGas.land().passes(state))
            for (AABB b : state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).toAabbs())
                boxes.add(new double[]{b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ});
        return boxes.isEmpty() ? GasShape.OPEN : GasShape.of(boxes.toArray(double[][]::new));
    }
}
