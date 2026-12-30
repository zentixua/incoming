package ua.zentix.incoming.nuclear.fright;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.pathfinder.Path;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.nuclear.MobPanic;

import java.util.List;
import java.util.Set;

/** Whether one who runs gets on. Nobody hops on one spot under a nuclear flash: who has made no headway for a second gives that way up. */
public final class Headway {
    /** Less than this in {@link #SECOND} is no headway, blocks: a hop, a step aside and back. */
    private static final double STEP = 1.5;
    /** Ticks without headway; in a crowd, where they give way to each other, and in water, where they swim 0.04 a tick, more. */
    private static final int SECOND = 20, LONG = 60;
    /** One who runs is past {@link #STEP} by then: only who is slower is asked who stands beside it. */
    private static final int SLOW = 8;

    /** Farther than this from the cell it came through it was pushed off its way, blocks: half a cell and a step aside. */
    private static final double OFF = 0.75;

    private double x, z;
    /** Since when it is where it is, and since when with nobody beside it and no water about it. */
    private long since, alone;
    /** The cell last left open because others pushed there too. */
    @Nullable
    private BlockPos spared;

    public void begin(PathfinderMob mob, long now) {
        x = mob.getX();
        z = mob.getZ();
        since = alone = now;
    }

    /** To be asked again and again while it runs. */
    public boolean none(PathfinderMob mob, long now) {
        if (Math.hypot(mob.getX() - x, mob.getZ() - z) > STEP) begin(mob, now);
        if (now - since < SLOW) return false;
        // the time two were wedged in a doorway is not counted against the one who has just come free, nor a swim against one whose head bobs up
        if (mob.isInLiquid() || !beside(mob).isEmpty()) alone = now;
        return now - since >= LONG || now - alone >= SECOND;
    }

    /** Not by its navigation alone: of two who jam a doorway one stops first, and has no way in the tick the other asks. */
    private static boolean underWay(PathfinderMob mob) {
        return !mob.getNavigation().isDone() || Frights.goal(mob) instanceof FrightGoal g && g.onTheWay() || MobPanic.fleeing(mob);
    }

    private static boolean at(PathfinderMob mob, BlockPos cell) {
        return Math.hypot(cell.getX() + 0.5 - mob.getX(), cell.getZ() + 0.5 - mob.getZ()) <= OFF;
    }

    /** A new fright: what it learnt of the ways before counts no more. */
    public void forget() {
        spared = null;
    }

    private static List<PathfinderMob> beside(PathfinderMob mob) {
        return mob.level().getEntitiesOfClass(PathfinderMob.class, mob.getBoundingBox().inflate(0.3, 0, 0.3), m -> m != mob);
    }

    /**
     * It came to a stop: the cell it does not get into goes to {@code shut}. One pushed off its way only has to find it again from where it is; one held
     * up beside others who are on a way too as well: they will be gone, and the door they jam may be the only one. A second time at the same cell
     * it is the cell: nobody gets in there.
     */
    public void stopped(PathfinderMob mob, Set<BlockPos> shut) {
        Path p = mob.getNavigation().getPath();
        if (p == null || p.isDone()) return;
        // measured, not by the cell it is in: one who steps aside before a doorway it does not fit through is over the cell's edge half the time
        int i = p.getNextNodeIndex();
        // a way found anew this very tick, as when a door nearby opens, begins with the cell it stands in
        while (i < p.getNodeCount() - 1 && at(mob, p.getNodePos(i))) i++;
        if (!at(mob, p.getNodePos(Math.max(0, i - 1)))) return;
        BlockPos next = p.getNodePos(i);
        if (!next.equals(spared) && beside(mob).stream().anyMatch(Headway::underWay)) {
            spared = next;
            return;
        }
        shut.add(next);
    }
}
