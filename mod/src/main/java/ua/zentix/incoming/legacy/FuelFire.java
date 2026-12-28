package ua.zentix.incoming.legacy;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BaseFireBlock;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.registry.ModAttachments;
import ua.zentix.incoming.strike.StrikeRules;
import ua.zentix.incoming.util.Terrain;

/**
 * Fuel of a strike burning in a world of 3.15.2 and earlier when it was saved: that version kept its fire blocks alight and took them away once the
 * fuel was spent ({@code fuel_fires}). Fuel burns by the fires library now, and with {@code doFireTick} off the game never puts out those blocks, so they
 * go as soon as their place is loaded, as at their burn-out then: with the rule on, one on netherrack or beside what burns stays the game's own fire.
 */
public final class FuelFire {
    private FuelFire() {}

    public static void onLevelTick(LevelTickEvent.Post e) {
        if (e.getLevel() instanceof ServerLevel level && level.hasData(ModAttachments.FUEL_FIRES) && level.getGameTime() % 20 == 0) putOut(level);
    }

    /** The fires whose place is loaded; the list goes with the last of them. */
    public static void putOut(ServerLevel level) {
        CompoundTag old = level.getData(ModAttachments.FUEL_FIRES);
        boolean left = false;
        for (Tag t : old.getList("pools", Tag.TAG_COMPOUND)) {
            CompoundTag pool = (CompoundTag) t;
            long[] cells = cells(pool);
            long done = pool.getLong("done");
            for (int k = 0; k < cells.length; k++) {
                if ((done >>> k & 1) != 0) continue;
                BlockPos cell = BlockPos.of(cells[k]);
                if (!Terrain.neighbourhoodReady(level, cell.getX() >> 4, cell.getZ() >> 4)) {
                    left = true;
                    continue;
                }
                putOut(level, cell);
                done |= 1L << k;
            }
            pool.putLong("done", done);
        }
        if (left) return;
        level.removeData(ModAttachments.FUEL_FIRES);
        Incoming.LOG.info("Strike fuel that burned when an older version saved {} is spent", level.dimension().location());
    }

    /** The codec's list of longs: an array in NBT, or a list of numbers. */
    private static long[] cells(CompoundTag pool) {
        if (pool.contains("cells", Tag.TAG_LONG_ARRAY)) return pool.getLongArray("cells");
        return pool.getList("cells", Tag.TAG_LONG).stream().mapToLong(t -> ((net.minecraft.nbt.LongTag) t).getAsLong()).toArray();
    }

    private static void putOut(ServerLevel level, BlockPos cell) {
        if (!(level.getBlockState(cell).getBlock() instanceof BaseFireBlock)) return;
        if (StrikeRules.fireBurnsOut(level)) {
            BlockPos below = cell.below();
            if (level.getBlockState(below).isFireSource(level, below, Direction.UP)) return;
            for (Direction d : Direction.values()) {
                BlockPos n = cell.relative(d);
                if (level.getBlockState(n).isFlammable(level, n, d.getOpposite())) return;
            }
        }
        ua.zentix.incoming.work.BlockLighting.changed(level, cell);
        level.removeBlock(cell, false);
    }
}
