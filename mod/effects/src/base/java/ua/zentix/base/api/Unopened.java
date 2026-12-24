package ua.zentix.base.api;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;

/**
 * A chest of loot nobody has opened yet. The game rolls the loot of one that goes, and that may search the world for a structure and hold the server for
 * seconds: so before a block is taken out of the world its loot is taken out of it unrolled.
 */
public final class Unopened {
    private Unopened() {}

    /** Whoever takes the block at {@code p} away calls this first. true: it was one, and has fallen out as an item with its loot still in it. */
    public static boolean falls(ServerLevel level, BlockPos p) {
        if (!(level.getBlockEntity(p) instanceof RandomizableContainer its) || its.getLootTable() == null) return false;
        if (level.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS)) {
            var inside = level.getBlockEntity(p);
            ItemStack item = new ItemStack(inside.getBlockState().getBlock());
            item.applyComponents(inside.collectComponents());
            // a container whose item does not carry loot: the game spills it
            if (!item.has(DataComponents.CONTAINER_LOOT)) return false;
            its.setLootTable(null);
            Block.popResource(level, p, item);
        } else its.setLootTable(null);
        return true;
    }
}
