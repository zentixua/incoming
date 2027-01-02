package ua.zentix.world;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Falling;
import ua.zentix.laws.core.Line;
import ua.zentix.laws.core.Loose;
import ua.zentix.laws.core.Write;
import ua.zentix.laws.run.Run;

/**
 * Blocks the engine has let go are in the hands of whoever flies them ({@link Falling}): each goes there once it is out of the world, and what becomes of it is told to the engine as a thing that happened. In no save: after a start the engine has them all in the
 * air yet, and they fall again from where they stood.
 */
final class Flown {
    /** Any blow of a hard thing on a hard thing is as good as at once, Pa: what gives by it goes by its push. */
    private static final double AT_ONCE = 1e9;
    private final LevelLaws of;
    private final Map<Long, Loose> up = new HashMap<>();
    private final Set<Write.Piece> there = new HashSet<>();
    private final Map<Long, Told> told = new HashMap<>();
    private long ids;

    Flown(LevelLaws of) {
        this.of = of;
    }

    /** What has come loose since the last tick goes to who flies it. */
    void tick() {
        Falling by = Falling.by();
        if (by == null) return;
        Map<Long, List<Falling.Let>> now = new LinkedHashMap<>();
        for (Loose l : of.engine.aloft()) {
            if (!there.add(l.piece())) continue;
            up.put(++ids, l);
            now.computeIfAbsent(l.deed(), d -> new ArrayList<>()).add(new Falling.Let(ids, Hand.pos(l.piece().at()), of.names.state(l.code()), speed(l)));
        }
        now.forEach((deed, l) -> by.fly(of.level, of.cause(deed), l, told.computeIfAbsent(deed, Told::new)));
        if (up.isEmpty()) told.clear();
    }

    private static @Nullable Vec3 speed(Loose l) {
        return l.vx() == 0 && l.vy() == 0 && l.vz() == 0 ? null : new Vec3(l.vx(), l.vy(), l.vz()).scale(20);
    }

    /** By one deed: who strikes something has to be known. */
    private final class Told implements Falling.Told {
        private final long deed;

        Told(long deed) {
            this.deed = deed;
        }

        @Override
        public void lies(Falling.Let b, BlockPos at, BlockState as) {
            Loose l = ends(b);
            if (l != null) of.hear(new Line.Give(0, Run.landed(l, of(at), of.names.of(as))));
        }

        @Override
        public void bits(Falling.Let b, Vec3 at) {
            Loose l = ends(b);
            if (l != null) of.hear(new Line.Give(0, Run.shattered(l, of(BlockPos.containing(at)))));
        }

        @Override
        public void struck(BlockPos at, int face, double push, double speed) {
            of.hear(new Line.Give(0, Run.knock(deed, of(at), face, AT_ONCE, push, speed)));
        }

        private long of(BlockPos p) {
            return ua.zentix.laws.core.At.of(p.getX(), Mth.clamp(p.getY(), of.level.getMinBuildHeight(), of.level.getMaxBuildHeight() - 1), p.getZ());
        }
    }

    /** Null: the engine has given it up meanwhile, as land that was found changed. */
    private @Nullable Loose ends(Falling.Let b) {
        Loose l = up.remove(b.id());
        if (l == null) return null;
        there.remove(l.piece());
        return of.engine.flies(l.piece()) ? l : null;
    }
}
