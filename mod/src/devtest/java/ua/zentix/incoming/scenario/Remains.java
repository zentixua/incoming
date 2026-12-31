package ua.zentix.incoming.scenario;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * What became of a house built by a plan: how many of its blocks {@code stand} where they were built, how many {@code fell} from height
 * {@code over} on, which the blast does not reach, so only the loss of what bore them takes them away, and how many blocks in the box round it
 * {@code hang}, joined by none to its bottom. Rubble is no measure: a blast throws blocks too, and what lies there is not gone.
 */
record Remains(int stand, int fell, int hang) {
    static Remains of(BlockGetter level, BoundingBox box, Map<BlockPos, Block> plan, int over) {
        int stand = 0, fell = 0;
        Set<BlockPos> loose = new HashSet<>();
        ArrayDeque<BlockPos> next = new ArrayDeque<>();
        for (BlockPos p : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            BlockState state = level.getBlockState(p);
            if (state.isAir() || state.getBlock() instanceof BaseFireBlock) continue;
            BlockPos at = p.immutable();
            if (at.getY() == box.minY()) next.add(at);
            else loose.add(at);
        }
        for (var e : plan.entrySet()) {
            if (level.getBlockState(e.getKey()).is(e.getValue())) stand++;
            else if (e.getKey().getY() >= over) fell++;
        }
        while (!next.isEmpty()) {
            BlockPos p = next.poll();
            for (Direction d : Direction.values()) {
                BlockPos beside = p.relative(d);
                if (loose.remove(beside)) next.add(beside);
            }
        }
        return new Remains(stand, fell, loose.size());
    }

    @Override
    public String toString() {
        return "stand " + stand + " fell " + fell + " hang " + hang;
    }
}
