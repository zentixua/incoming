package ua.zentix.incoming.warhead;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Cut;
import ua.zentix.destruction.law.Opening;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.util.Terrain;

/**
 * The face a warhead lies on as it bursts: the charge is asked for on it, and clients are told what is under it ({@link S2C.Blast.Support}). Which face that is follows from where the round came from; what a charge does to what lies behind is the
 * library's alone ({@link Opening#plate}), so the picture of a slab that is broken through shows exactly where the hole is.
 */
final class StruckFace {
    private static final Direction[] SIDES = Direction.values();
    /** A charge so far from a face still touches it, over its own radius, m. */
    private static final double TOUCH = .1;

    private StruckFace() {}

    /**
     * @param centre where the charge bursts: in the open at a face, or up to a block inside what it struck (an aim is the middle of a block)
     * @param axis   the way the round flew; null: unknown
     * @return empty: it touches nothing, or what never breaks, or its ground is not in memory
     */
    static Optional<S2C.Blast.Support> of(ServerLevel level, Vec3 centre, double kg, @Nullable Vec3 axis) {
        BlockPos cell = BlockPos.containing(centre);
        if (!(kg > 0) || !Terrain.ready(level, cell)) return Optional.empty();
        for (Direction d : SIDES) if (!Terrain.ready(level, cell.relative(d))) return Optional.empty();
        Cells cells = (x, y, z) -> {
            BlockPos p = new BlockPos(x, y, z);
            return level.isOutsideBuildHeight(p) ? Stuff.AIR : Terrain.ready(level, p) ? Destruction.stuff(level.getBlockState(p)) : Stuff.UNKNOWN;
        };
        boolean inside = solid(cells, cell);
        Direction open = inside ? entered(cells, cell, centre, axis) : null;
        // shut in: its body has gone through a layer that still stands, and it cuts on the way it flew
        Direction into = open != null ? open : inside ? axis == null ? Direction.DOWN : Direction.getNearest(axis) : touched(cells, cell, centre, Opening.ball(kg) + TOUCH, axis);
        if (into == null) return Optional.empty();
        Vec3 way = Vec3.atLowerCornerOf(into.getNormal()), face = open != null ? face(level, cell, centre, into) : centre;
        Opening.Plate plate = Opening.plate(cells, face.x - way.x * 1e-3, face.y - way.y * 1e-3, face.z - way.z * 1e-3, way.x, way.y, way.z, kg);
        if (plate == null) return Optional.empty();
        float thick = plate.blocks(), lift = (float) centre.subtract(face).dot(way);
        return Optional.of(new S2C.Blast.Support(plate.struck().cut() == Cut.EARTH, thick, thick > 0 ? (float) (thick / plate.share()) : 0, way, lift));
    }

    private static boolean solid(Cells cells, BlockPos p) {
        return cells.at(p.getX(), p.getY(), p.getZ()).solid();
    }

    /** Into the block through the side it came by: where its way back leaves the block, if that is open, else the open side it flew most against. Shut in: null. */
    private static @Nullable Direction entered(Cells cells, BlockPos cell, Vec3 centre, @Nullable Vec3 axis) {
        Vec3 back = axis == null || axis.lengthSqr() < 1e-9 ? new Vec3(0, 1, 0) : axis.scale(-1);
        Direction came = MaterialPath.leaves(cell, centre, back);
        if (came != null && !solid(cells, cell.relative(came))) return came.getOpposite();
        Direction best = null;
        double most = Double.NEGATIVE_INFINITY;
        for (Direction d : SIDES) {
            double with = back.dot(Vec3.atLowerCornerOf(d.getNormal()));
            if (with <= most || solid(cells, cell.relative(d))) continue;
            best = d.getOpposite();
            most = with;
        }
        return best;
    }

    /** In the open: the face it lies at, of several the one it flew into. */
    private static @Nullable Direction touched(Cells cells, BlockPos cell, Vec3 centre, double reach, @Nullable Vec3 axis) {
        Direction best = null;
        double most = Double.NEGATIVE_INFINITY;
        for (Direction d : SIDES) {
            Vec3 n = Vec3.atLowerCornerOf(d.getNormal());
            double gap = n.dot(Vec3.atCenterOf(cell).subtract(centre)) + .5, with = axis == null ? -gap : n.dot(axis);
            if (gap > reach || with <= most || !solid(cells, cell.relative(d))) continue;
            best = d;
            most = with;
        }
        return best;
    }

    /** Where the block's own shape has that side: the top of a lower slab is half a block below its cell's. */
    private static Vec3 face(ServerLevel level, BlockPos cell, Vec3 centre, Direction into) {
        BlockState s = level.getBlockState(cell);
        VoxelShape shape = s.getCollisionShape(level, cell);
        Direction.Axis a = into.getAxis();
        boolean low = into.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        double side = cell.get(a) + (shape.isEmpty() ? low ? 0 : 1 : low ? shape.min(a) : shape.max(a));
        return centre.with(a, side);
    }
}
