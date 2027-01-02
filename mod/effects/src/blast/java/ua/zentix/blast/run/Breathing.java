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
 * The gas of bursts in one shut place as players hear it: {@link Stream} says ahead, on a worker's thread, what goes through each opening in each tick, and here one tick of it after the other goes into the world ({@link Vents}).
 * Who is so near that each burst is told to him by itself gets it ({@link Outdoor#NEAR}). What is known after
 * its moment is over and is not told, what blows still is heard from then on: the first rush of a house played half a second after its burst is another burst to the ear. A house whose walls go is empty within .2 s, a cave blows for two.
 */
final class Breathing implements Stream.Shows {
    private static final double TICK = .05;
    /** Ticks the word may be behind what it tells of: the burst and its question have one each. */
    private static final int LATE = 2;

    private final Cause cause;
    private final Vec3 at;
    private final ConcurrentLinkedQueue<List<Openings.One>> ahead = new ConcurrentLinkedQueue<>();
    /** The worker's alone: some hundred faces make a hole. */
    private final Openings openings = new Openings();
    private @Nullable Vents vents;
    private volatile boolean told;
    /** Game time of the law's first tick (a burst elsewhere may have begun it), and how many ticks after it are over. */
    private final long born;
    private int done;

    Breathing(Cause cause, Vec3 at, long born) {
        this.born = born;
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
        List<Openings.Face> faces = new ArrayList<>(through.size());
        for (Struck.Out o : through) faces.add(new Openings.Face(o.x(), o.y(), o.z(), o.face(), o.kg(), o.joules()));
        ahead.add(openings.tick(faces, TICK));
    }

    /** That was all: nothing follows. Any thread. */
    void told() {
        told = true;
    }

    /** Once a tick, on the server's thread; false: it is over. */
    boolean tick(ServerLevel level) {
        boolean last = told;
        List<Openings.One> l = ahead.poll();
        while (l != null && done++ < level.getGameTime() - born - LATE) l = ahead.poll();
        if (l == null) {
            if (last && vents != null) vents.end();
            return !last;
        }
        if (vents == null) {
            if (l.isEmpty()) return true;
            vents = Vents.open(level, cause, at, Outdoor.NEAR);
        }
        vents.now(l);
        return true;
    }
}
