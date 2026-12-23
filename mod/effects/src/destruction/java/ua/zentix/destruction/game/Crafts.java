package ua.zentix.destruction.game;

import dev.ryanhcode.sable.companion.SubLevelAccess;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import ua.zentix.base.api.BlockWindow;
import ua.zentix.base.api.Craft;
import ua.zentix.destruction.run.Collapse;
import ua.zentix.destruction.run.Hull;
import ua.zentix.destruction.run.Piece;

/** The craft in the way of a fall: where they are goes to the laws before a tick, and what the pieces did to them comes back after it. Server thread. */
final class Crafts {
    /** Cells of its bounds in its own frame at most: a larger craft is no obstacle. */
    private static final int MOST = 300_000;
    /** Ticks after which its blocks are read anew: its players build on. After a blow sooner: Sable may have made two of it. */
    private static final int RENEW = 20, SOON = 2;
    /** A piece moves this far in a tick at most, and rubble runs down a heap as far, blocks. */
    private static final double MARGIN = 5;

    /** What a tick did to one: {@code at} in its frame, {@code speed} m/s in its frame, blocks broken, in its frame, as {@code seen} shows them. */
    record Blow(UUID id, SubLevelAccess sub, Vec3 at, Vec3 speed, List<BlockPos> broken, BlockWindow seen) {}

    private static final class One {
        SubLevelAccess sub;
        Hull hull;
        BlockWindow seen;
        int old;
    }

    private final Map<UUID, One> all = new HashMap<>();
    private int tick;

    /** No piece is in the air, so none is followed. */
    void none() {
        all.clear();
    }

    /** Those in {@code room} with a piece near them, or all of them while there is no piece yet; placed where they are now. */
    List<Hull> near(ServerLevel level, Collapse run, AABB room) {
        tick++;
        List<Hull> out = new ArrayList<>();
        AABB reach = room.inflate(MARGIN);
        Map<UUID, One> now = new HashMap<>();
        for (SubLevelAccess sub : Craft.near(level, reach.getCenter(), Math.max(reach.getXsize(), Math.max(reach.getYsize(), reach.getZsize())) / 2)) {
            UUID id = Craft.uniqueId(sub);
            if (id == null || !sub.boundingBox().toMojang().intersects(reach) || !met(run, sub.boundingBox().toMojang())) continue;
            One o = all.get(id);
            if (o == null || tick >= o.old || o.sub != sub) o = look(level, sub);
            if (o == null) continue;
            now.put(id, o);
            place(level, run, o);
            out.add(o.hull);
        }
        all.clear();
        all.putAll(now);
        return out;
    }

    private static boolean met(Collapse run, AABB box) {
        if (run.pieces.isEmpty()) return true;
        AABB b = box.move(-run.x0, -run.y0, -run.z0);
        for (Piece p : run.pieces) {
            double far = p.radius + MARGIN;
            if (b.distanceToSqr(new Vec3(p.at.x, p.at.y, p.at.z)) < far * far) return true;
        }
        return false;
    }

    private One look(ServerLevel level, SubLevelAccess sub) {
        BoundingBox box = Craft.plotBox(sub);
        if ((long) box.getXSpan() * box.getYSpan() * box.getZSpan() > MOST) return null;
        BlockWindow w = BlockWindow.shot(level, box);
        One o = new One();
        o.sub = sub;
        o.seen = w;
        o.old = tick + RENEW;
        o.hull = new Hull((x, y, z) -> Materials.of(w.at(x, y, z)), box.minX(), box.minY(), box.minZ(), box.getXSpan(), box.getYSpan(), box.getZSpan(), (float) Craft.minScale(sub));
        return o;
    }

    private static void place(ServerLevel level, Collapse run, One o) {
        Hull h = o.hull;
        var pose = o.sub.logicalPose();
        Vec3 at = pose.transformPosition(new Vec3(h.x0, h.y0, h.z0)), v = Craft.velocity(level, o.sub, Craft.toPlot(o.sub, Craft.center(o.sub)));
        h.place((float) (at.x - run.x0), (float) (at.y - run.y0), (float) (at.z - run.z0), new Quaternionf(pose.orientation()), (float) v.x, (float) v.y, (float) v.z);
    }

    /** What the last tick of the laws did to them. */
    List<Blow> blows() {
        List<Blow> out = new ArrayList<>();
        Vector3f speed = new Vector3f(), at = new Vector3f();
        for (var e : all.entrySet()) {
            One o = e.getValue();
            if (!o.hull.given(speed, at)) continue;
            var v = o.sub.logicalPose().orientation().transformInverse(new org.joml.Vector3d(speed));
            List<BlockPos> broken = new ArrayList<>();
            for (int i = 0; i < o.hull.broken.size(); i += 3) broken.add(new BlockPos(o.hull.broken.getInt(i), o.hull.broken.getInt(i + 1), o.hull.broken.getInt(i + 2)));
            o.hull.broken.clear();
            if (!broken.isEmpty()) o.old = Math.min(o.old, tick + SOON);
            out.add(new Blow(e.getKey(), o.sub, new Vec3(at.x, at.y, at.z), new Vec3(v.x, v.y, v.z), broken, o.seen));
        }
        return out;
    }
}
