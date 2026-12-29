package ua.zentix.incoming.nuclear.fright;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/**
 * Vanilla's search for a way, for one who runs from a nuclear strike, without the steps vanilla takes for passable and a body cannot make.
 * Vanilla counts free cells, two high for a villager of 1.95:
 * <ul>
 * <li>a jump from a dirt path (15/16 of a block) onto a block with a ceiling two above it: in one tick the feet are still below the edge, in the next the
 * head is above the ceiling, so a villager hopped before the counter of a village's market stall until the wave;</li>
 * <li>a carpet or snow under such a ceiling: the body stands on it and is too high;</li>
 * <li>a step aslant past an open door: vanilla forbids it only past a closed one, which is open by the time the runner comes.</li>
 * </ul>
 */
public final class Ways {
    /** How high the feet are in each tick of a jump that could get onto a block: 0.42 at once, then the game's gravity and drag. */
    private static final double[] JUMP = {0.42, 0.7532, 1.0013, 1.1661, 1.2492, 1.2522, 1.1767, 1.0244};

    private Ways() {}

    /** Whether its ways are searched here: it walks as vanilla's mobs do. The others (spiders, frogs, flyers) ask their own navigation. */
    public static boolean walks(PathfinderMob mob) {
        return mob.getNavigation().getNodeEvaluator().getClass() == WalkNodeEvaluator.class;
    }

    /**
     * As {@code PathNavigation.createPath}; nothing is left in the navigation.
     *
     * @param range how far it looks, blocks
     * @param near  how far from {@code to} the way may end, blocks
     * @param shut  cells it has tried to get into in vain
     */
    @Nullable
    public static Path find(PathfinderMob mob, BlockPos to, double range, int near, Set<BlockPos> shut) {
        if (!walks(mob)) return mob.getNavigation().createPath(to, near);
        if (!mob.onGround() && !mob.isInLiquid() || mob.getY() < mob.level().getMinBuildHeight()) return null;
        var own = mob.getNavigation().getNodeEvaluator();
        Steps steps = new Steps(shut);
        steps.setCanPassDoors(own.canPassDoors());
        steps.setCanOpenDoors(own.canOpenDoors());
        steps.setCanFloat(own.canFloat());
        steps.setCanWalkOverFences(own.canWalkOverFences());
        BlockPos at = mob.blockPosition();
        int r = (int) range + 8;
        // reads only chunks in memory
        PathNavigationRegion region = new PathNavigationRegion(mob.level(), at.offset(-r, -r, -r), at.offset(r, r, r));
        return new PathFinder(steps, (int) (range * 16)).findPath(region, mob, Set.of(to), (float) range, near, 1);
    }

    private static final class Steps extends WalkNodeEvaluator {
        private final Set<BlockPos> shut;

        Steps(Set<BlockPos> shut) {
            this.shut = shut;
        }

        @Override
        public int getNeighbors(Node[] out, Node from) {
            int all = super.getNeighbors(out, from), n = 0;
            double floor = floor(from.asBlockPos());
            for (int i = 0; i < all; i++) if (fits(floor, out[i].asBlockPos())) out[n++] = out[i];
            return n;
        }

        private boolean fits(double floor, BlockPos to) {
            if (!shut.isEmpty() && shut.contains(to)) return false;
            double own = floor(to);
            // stairs are climbed by their halves
            boolean jump = own - floor > mob.maxUpStep() && !(state(to.below()).getBlock() instanceof StairBlock);
            if (!jump && own <= to.getY()) return true;
            double room = ceiling(to) - mob.getBbHeight();
            if (!jump) return own <= room;
            for (double h : JUMP) if (floor + h >= own && floor + h <= room) return true;
            return false;
        }

        /** Height of the feet in the cell: vanilla's own floor leaves out what lies on it. */
        private double floor(BlockPos p) {
            VoxelShape on = state(p).getCollisionShape(currentContext.level(), p);
            double top = on.isEmpty() ? 0 : on.max(Direction.Axis.Y, 0.5, 0.5);
            return top > 0 && top < 1 ? p.getY() + top : getFloorLevel(p);
        }

        private double ceiling(BlockPos p) {
            for (int k = 1; k <= 3; k++) {
                BlockPos q = p.above(k);
                VoxelShape s = state(q).getCollisionShape(currentContext.level(), q);
                // what stands at the cell's side, a door or a trapdoor turned up, is no ceiling
                double low = s.isEmpty() ? 2 : s.min(Direction.Axis.Y, 0.5, 0.5);
                if (low <= 1) return q.getY() + low;
            }
            return Double.POSITIVE_INFINITY;
        }

        @Override
        protected boolean isDiagonalValid(Node root, @Nullable Node x, @Nullable Node z) {
            return super.isDiagonalValid(root, x, z) && !door(root) && !door(x) && !door(z);
        }

        @Override
        protected boolean isDiagonalValid(@Nullable Node node) {
            return super.isDiagonalValid(node) && !door(node);
        }

        private boolean door(@Nullable Node n) {
            return n != null && state(n.asBlockPos()).getBlock() instanceof DoorBlock;
        }

        private net.minecraft.world.level.block.state.BlockState state(BlockPos p) {
            return currentContext.getBlockState(p);
        }
    }
}
