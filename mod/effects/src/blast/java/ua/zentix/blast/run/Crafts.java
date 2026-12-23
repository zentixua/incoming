package ua.zentix.blast.run;

import dev.ryanhcode.sable.companion.SubLevelAccess;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.BlockWindow;
import ua.zentix.base.api.BlockWriter;
import ua.zentix.base.api.Craft;
import ua.zentix.blast.law.Blast;
import ua.zentix.blast.law.Wave;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stuff;

/**
 * Craft round a charge. Each is a small world of its own, turned and far away: the same laws run once more over its blocks, with
 * the charge brought into its frame and as strong as the world let through to it. What it loses goes at once, and Sable makes of the rest what it will:
 * destruction's falls are for what stands on the ground.
 */
final class Crafts {
    /** A charge this near a block of the hull lies on it, m. */
    private static final double TOUCHES = .35;
    /** Cells of its bounds looked through for its mass, at most: a larger craft is hurt all the same, but hardly moves. */
    private static final int WEIGHED = 200_000;
    /** Fastest push, m/s: Sable's bodies pass through walls beyond it (est.). */
    private static final double FASTEST = 30;

    private static final class Hull {
        final SubLevelAccess sub;
        final UUID id;
        final BlockWindow window;
        final BoundingBox box;
        /** The charge, in its frame; the point of its bounds nearest to the charge, in the world. */
        final Vec3 at, near;
        final Vec3 way;
        final Blast blast = new Blast();
        Vec3 push = Vec3.ZERO, pushed = Vec3.ZERO;

        Hull(SubLevelAccess sub, UUID id, BlockWindow window, BoundingBox box, Vec3 at, Vec3 near, Vec3 way) {
            this.sub = sub;
            this.id = id;
            this.window = window;
            this.box = box;
            this.at = at;
            this.near = near;
            this.way = way;
        }
    }

    private final List<Hull> hulls = new ArrayList<>();
    private final double crater;

    private Crafts(double crater) {
        this.crater = crater;
    }

    /** Server thread. Null: none near, as almost always. */
    static @Nullable Crafts round(ServerLevel level, Vec3 at, double kg, Vec3 way, double crater) {
        double reach = Math.min(Wave.FURTHEST, Wave.reach(1.8 * kg));
        Crafts out = null;
        for (SubLevelAccess sub : Craft.near(level, at, reach)) {
            UUID id = Craft.uniqueId(sub);
            if (id == null) continue;
            AABB bounds = sub.boundingBox().toMojang();
            BoundingBox box = Craft.plotBox(sub);
            if (out == null) out = new Crafts(crater);
            Vec3 near = new Vec3(Mth.clamp(at.x, bounds.minX, bounds.maxX), Mth.clamp(at.y, bounds.minY, bounds.maxY), Mth.clamp(at.z, bounds.minZ, bounds.maxZ));
            Vec3 there = Craft.toPlot(sub, at);
            out.hulls.add(new Hull(sub, id, BlockWindow.shot(level, box), box, there, near, way.lengthSqr() == 0 ? Vec3.ZERO : Craft.toPlot(sub, at.add(way)).subtract(there).normalize()));
        }
        return out;
    }

    /** What the laws do to each; any thread, once the charge has been counted over the world. */
    void count(Blast world, Function<BlockState, Stuff> matter) {
        for (Hull h : hulls) {
            // what stands between, and what the ground beside the charge turns back
            double share = world.wave.shareAt(h.near.x, h.near.y, h.near.z), kg = world.working * share * share * share;
            if (!(kg > .1)) continue;
            Cells cells = (x, y, z) -> h.box.isInside(x, y, z) ? matter.apply(h.window.at(x, y, z)) : Stuff.AIR;
            Direction into = touches(cells, h.at, h.way);
            if (into == null) h.blast.run(cells, h.at.x, h.at.y, h.at.z, kg, 0, 0, 0, crater);
            else h.blast.run(cells, h.at.x, h.at.y, h.at.z, kg, into.getStepX(), into.getStepY(), into.getStepZ(), crater);
            if ((long) h.box.getXSpan() * h.box.getYSpan() * h.box.getZSpan() <= WEIGHED) push(h, cells);
            h.blast.wave.free();
        }
    }

    /** The way into the face the charge lies on: the side it flew at if that one touches, else the nearest. Null: it hangs in the air. */
    private static @Nullable Direction touches(Cells cells, Vec3 at, Vec3 way) {
        Direction best = null;
        double most = -2;
        for (Direction d : Direction.values()) {
            Vec3 n = Vec3.atLowerCornerOf(d.getNormal()), p = at.add(n.scale(TOUCHES));
            if (!cells.at(Mth.floor(p.x), Mth.floor(p.y), Mth.floor(p.z)).solid()) continue;
            double along = n.dot(way);
            if (along > most) {
                most = along;
                best = d;
            }
        }
        return best;
    }

    /** The wave presses on every face it sees; twice its impulse, as a wall turns it back (est.). */
    private static void push(Hull h, Cells cells) {
        double mass = 0, all = 0, fx = 0, fy = 0, fz = 0, px = 0, py = 0, pz = 0;
        for (BlockPos p : BlockPos.betweenClosed(h.box.minX(), h.box.minY(), h.box.minZ(), h.box.maxX(), h.box.maxY(), h.box.maxZ())) {
            Stuff s = cells.at(p.getX(), p.getY(), p.getZ());
            if (!s.solid()) continue;
            mass += s.mass();
            Vec3 from = h.at.subtract(p.getX() + .5, p.getY() + .5, p.getZ() + .5);
            double far = Math.max(.5, from.length());
            for (Direction d : Direction.values()) {
                double cos = (from.x * d.getStepX() + from.y * d.getStepY() + from.z * d.getStepZ()) / far;
                int x = p.getX() + d.getStepX(), y = p.getY() + d.getStepY(), z = p.getZ() + d.getStepZ();
                if (cos <= 0 || cells.at(x, y, z).solid()) continue;
                double i = 2 * cos * h.blast.wave.impulseAt(x + .5, y + .5, z + .5);
                fx -= i * d.getStepX();
                fy -= i * d.getStepY();
                fz -= i * d.getStepZ();
                all += i;
                px += i * (p.getX() + .5);
                py += i * (p.getY() + .5);
                pz += i * (p.getZ() + .5);
            }
        }
        if (!(all > 0) || !(mass > 0)) return;
        Vec3 v = new Vec3(fx / mass, fy / mass, fz / mass);
        h.push = v.length() > FASTEST ? v.normalize().scale(FASTEST) : v;
        h.pushed = new Vec3(px / all, py / all, pz / all);
    }

    /** Into the world; server thread. An explosion of the game has pushed them already, by Sable's own hand. */
    void go(ServerLevel level, Blasts.Waiting w) {
        for (Hull h : hulls) {
            if (w.order() != null && h.push.lengthSqr() > 1e-6) Craft.push(h.sub, h.pushed, h.push);
            if (!w.breaks() || h.blast.size == 0) continue;
            List<BlockPos> blocks = new ArrayList<>(h.blast.size);
            for (int i = 0; i < h.blast.size; i++) blocks.add(BlockPos.of(h.blast.place[i]));
            w.author().spare(level, blocks);
            BlockWriter.of(level, w.cause()).explodedOn(h.id, h.window, blocks, w.x());
        }
    }
}
