package ua.zentix.incoming.nuclear.fright;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.pathfinder.Path;

import java.util.Set;

/** Whether one who runs gets on. Nobody hops on one spot under a nuclear flash: who has made no headway for a second gives that way up. */
public final class Headway {
    /** Less than this in {@link #SECOND} is no headway, blocks: a hop, a step aside and back. */
    private static final double STEP = 1.5;
    /** Ticks without headway; in a crowd, where they give way to each other, and in water, where they swim 0.04 a tick, more. */
    private static final int SECOND = 20, LONG = 60;

    private double x, z;
    private long since;

    public void begin(PathfinderMob mob, long now) {
        x = mob.getX();
        z = mob.getZ();
        since = now;
    }

    /** To be asked again and again while it runs. */
    public boolean none(PathfinderMob mob, long now) {
        if (Math.hypot(mob.getX() - x, mob.getZ() - z) > STEP) begin(mob, now);
        if (now - since < SECOND) return false;
        return now - since >= LONG || !mob.isInLiquid() && mob.level().getEntitiesOfClass(PathfinderMob.class, mob.getBoundingBox().inflate(0.3, 0, 0.3), m -> m != mob).isEmpty();
    }

    /** It came to a stop: the cell it does not get into goes to {@code shut}. One pushed off its way only has to find it again from where it is. */
    public static void stopped(PathfinderMob mob, Set<BlockPos> shut) {
        Path p = mob.getNavigation().getPath();
        if (p == null || p.isDone()) return;
        BlockPos was = p.getNodePos(Math.max(0, p.getNextNodeIndex() - 1));
        if (was.getX() == mob.getBlockX() && was.getZ() == mob.getBlockZ()) shut.add(p.getNextNodePos());
    }
}
