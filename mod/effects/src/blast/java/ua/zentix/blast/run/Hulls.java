package ua.zentix.blast.run;

import dev.ryanhcode.sable.companion.SubLevelAccess;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import ua.zentix.base.api.BlockWindow;
import ua.zentix.base.api.Craft;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stream;
import ua.zentix.destruction.law.Stuff;

/** The land with the craft over it, as it stands for bodies: a wall is there whoever holds the place, ground or hull. Each block of space asks what of a craft lies at its middle now. */
final class Hulls {
    /** A craft at the moment of the burst: a point of the world and the same in its plot, the world's axes there. */
    private record Hull(UUID id, BlockWindow window, BoundingBox box, AABB bounds, Vec3 from, Vec3 to, Vec3 ex, Vec3 ey, Vec3 ez) {
        BlockPos plot(int x, int y, int z) {
            double a = x + .5 - from.x, b = y + .5 - from.y, c = z + .5 - from.z;
            return BlockPos.containing(to.x + a * ex.x + b * ey.x + c * ez.x, to.y + a * ex.y + b * ey.y + c * ez.y, to.z + a * ex.z + b * ey.z + c * ez.z);
        }

        Stuff at(int x, int y, int z) {
            if (!bounds.contains(x + .5, y + .5, z + .5)) return Stuff.AIR;
            BlockPos p = plot(x, y, z);
            return box.isInside(p) ? Matter.of(window.at(p.getX(), p.getY(), p.getZ())) : Stuff.AIR;
        }
    }

    private final List<Hull> all = new ArrayList<>();

    private Hulls() {}

    /** Server thread; the shots are read on any. */
    static Hulls near(ServerLevel level, Vec3 at, double reach) {
        Hulls h = new Hulls();
        if (!Craft.mayHaveCraftNear(level, at, reach)) return h;
        for (SubLevelAccess sub : Craft.near(level, at, reach)) {
            UUID id = Craft.uniqueId(sub);
            BoundingBox box = Craft.plotBox(sub);
            if (id == null || box == null) continue;
            Vec3 to = Craft.toPlot(sub, at);
            h.all.add(new Hull(id, BlockWindow.shot(level, box), box, sub.boundingBox().toMojang(), at, to, Craft.toPlot(sub, at.add(1, 0, 0)).subtract(to), Craft.toPlot(sub, at.add(0, 1, 0)).subtract(to), Craft.toPlot(sub, at.add(0, 0, 1)).subtract(to)));
        }
        return h;
    }

    boolean none() {
        return all.isEmpty();
    }

    Cells over(Cells land) {
        if (all.isEmpty()) return land;
        return (x, y, z) -> {
            Stuff s = land.at(x, y, z);
            if (s != Stuff.UNKNOWN && s.solid()) return s;
            for (Hull h : all) {
                Stuff t = h.at(x, y, z);
                if (t.solid()) return t;
            }
            return s;
        };
    }

    /** Whether a hull is over this place: somebody in it is under a roof. */
    boolean roof(Vec3 at) {
        int x = Mth.floor(at.x), z = Mth.floor(at.z);
        for (Hull h : all) for (int y = Mth.floor(at.y) + 1; y <= h.bounds.maxY; y++) if (h.at(x, y, z).solid()) return true;
        return false;
    }

    /** Where in the world the air gets through when these blocks of a craft have gone. */
    List<Stream.Opens> opens(Map<UUID, Map<BlockPos, Double>> gone) {
        List<Stream.Opens> l = new ArrayList<>();
        for (Hull h : all) {
            Map<BlockPos, Double> g = gone.get(h.id);
            if (g == null || g.isEmpty()) continue;
            for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(h.bounds.getMinPosition()), BlockPos.containing(h.bounds.getMaxPosition()))) {
                Double when = g.get(h.plot(p.getX(), p.getY(), p.getZ()));
                if (when != null) l.add(new Stream.Opens(p.getX(), p.getY(), p.getZ(), when));
            }
        }
        return l;
    }
}
