package ua.zentix.blast.run;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Openings;
import ua.zentix.base.api.Vents;
import ua.zentix.base.api.sound.Outdoor;
import ua.zentix.destruction.law.Stream;
import ua.zentix.laws.seam.Struck;

/**
 * The gas of bursts in one shut place as players get it: {@link Stream} says ahead, on a worker's thread, what goes through each opening in each tick, and here one tick of it after the other goes into the world ({@link Vents}).
 * Who is so near that each burst is told to him by itself gets it ({@link Outdoor#NEAR}). It begins when it is known, as the walls that wait for the same law do: late, but never quicker than it was.
 */
final class Breathing implements Stream.Shows {
    private static final double TICK = .05;

    private final Cause cause;
    private final Vec3 at;
    private final ConcurrentLinkedQueue<List<Struck.Out>> ahead = new ConcurrentLinkedQueue<>();
    private final Openings openings = new Openings();
    private @Nullable Vents vents;
    private volatile boolean told; private long made;

    Breathing(Cause cause, Vec3 at) {
        this.cause = cause;
        this.at = at;
    }

    /** Whether anybody would see or hear it. */
    static boolean shows(ServerLevel level, Vec3 at) {
        if (Bursts.on) for (ServerPlayer p : level.players()) if (p.position().distanceToSqr(at) < Outdoor.NEAR * Outdoor.NEAR) return true;
        return false;
    }

    @Override
    public void tick(int tick, List<Struck.Out> through) {
        ahead.add(through);
    }

    /** That was all: nothing follows. Any thread. */
    void told() {
        told = true;
    }

    /** Once a tick, on the server's thread; false: it is over. */
    boolean tick(ServerLevel level) {
        boolean last = told;
        List<Struck.Out> l = ahead.poll();
        if (made == 0) made = level.getGameTime(); double kgs = l == null ? 0 : l.stream().mapToDouble(Struck.Out::kg).sum() * 20; ua.zentix.blast.BlastMod.LOG.info("BR {} {} wait {} kg/s {} n {}", System.nanoTime() / 1000000, level.getGameTime() - made, l == null, Math.round(kgs), l == null ? 0 : l.size());//DBG
        if (l == null) {
            if (last && vents != null) vents.end();
            return !last;
        }
        if (vents == null) {
            if (l.isEmpty()) return true;
            vents = Vents.open(level, cause, at, Outdoor.NEAR);
        }
        List<Openings.Face> faces = new ArrayList<>(l.size());
        for (Struck.Out o : l) faces.add(new Openings.Face(o.x(), o.y(), o.z(), o.face(), o.kg(), o.joules(), o.soot(), 0));
        vents.now(openings.tick(faces, TICK));
        return true;
    }
}
