package ua.zentix.blast.run;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import ua.zentix.base.api.BlockWindow;
import ua.zentix.base.api.Cause;
import ua.zentix.blast.law.Blast;
import ua.zentix.destruction.law.Ruin;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.laws.core.Hangs;
import ua.zentix.world.WorldLaws;

/**
 * Bursts given to the engine of consequences: what is built is its to say, whatever else a burst does goes on by {@link Blast}. Nothing is kept of a burst but who waits for its end.
 */
final class Given {
    private record Waits(Cause cause, Runnable gone) {}

    private final Blasts blasts;
    private final ServerLevel level;
    private final List<Waits> waits = new ArrayList<>();

    Given(Blasts blasts, ServerLevel level) {
        this.blasts = blasts;
        this.level = level;
    }

    void add(Blasts.Waiting w, Blast today, List<Ruin.Charge> charges, BlockWindow window, Runnable gone) {
        LongPredicate built = p -> Hangs.built(Matter.of(window.at(BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p))));
        // ground with something built on it holds that up: it stays till the engine has a word for it
        LongPredicate bears = p -> built.test(BlockPos.offset(p, 0, 1, 0));
        boolean near = false;
        for (int i = 0; i < today.size && !near; i++) {
            long p = today.place[i];
            near = bears.test(p) && !wood(window, BlockPos.offset(p, 0, 1, 0)) || built.test(p) && !wood(window, p);
        }
        // a tree alone is no building: it comes down as it did
        if (near) today.keep(p -> !built.test(p) && !bears.test(p));
        for (Ruin.Charge c : charges) {
            List<BlockPos> cut = new ArrayList<>();
            for (long p : c.hole()) {
                BlockPos b = BlockPos.of(p);
                if (near && Hangs.built(Matter.of(window.at(b.getX(), b.getY(), b.getZ())))) cut.add(b);
            }
            WorldLaws.burst(level, new BlockPos(c.x(), c.y(), c.z()), "tnt", c.kg(), w.cause(), 1, cut);
        }
        int[] parts = {2};
        Runnable over = () -> {
            if (--parts[0] == 0) gone.run();
        };
        waits.add(new Waits(w.cause(), over));
        blasts.goes(level, w, true, !near, window, today, over);
    }

    private static boolean wood(BlockWindow window, long p) {
        Stuff s = Matter.of(window.at(BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p)));
        return s.name().equals("log");
    }

    boolean busy() {
        return !waits.isEmpty();
    }

    void tick() {
        if (waits.isEmpty() || level.getServer().getTickCount() % 5 != 0) return;
        List<Waits> over = new ArrayList<>(waits);
        over.removeIf(w -> WorldLaws.goes(level, w.cause));
        waits.removeAll(over);
        over.forEach(w -> w.gone.run());
    }
}
