package ua.zentix.fire.inside;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Trace;
import ua.zentix.fire.law.Cell;

/** What a Java recording is told of the fires of a world ({@link Trace}): a seat is all that burns of one cause. */
final class Seats {
    /** Ticks between two counts. */
    private static final int EVERY = 200;

    private static final class Seat {
        final Vec3 at;
        final long lit;
        int blocks, most;

        Seat(Vec3 at, long lit) {
            this.at = at;
            this.lit = lit;
        }
    }

    private final Map<UUID, Seat> seats = new HashMap<>();
    private long counted;

    /** Nobody records: the next recording begins with what burns then. */
    void forget() {
        seats.clear();
    }

    /** After a step, only while somebody records. */
    void look(ServerLevel level, List<Cell> burning, List<Cause> causes, long now) {
        seats.values().forEach(s -> s.blocks = 0);
        int all = 0;
        for (Cell c : burning) {
            if (c.gone() || c.stage() != Cell.Stage.BURNS) continue;
            all++;
            Cause cause = causes.get(c.by());
            Seat s = seats.get(cause.event());
            if (s == null) {
                seats.put(cause.event(), s = new Seat(new Vec3(c.x + .5, c.y + .5, c.z + .5), now));
                Trace.write("fire.lit", s.at, seats.size(), 0, "seats now: %s on %s", c.stuff, cause.brief(level));
            }
            s.most = Math.max(s.most, ++s.blocks);
        }
        seats.values().removeIf(s -> {
            if (s.blocks == 0) Trace.write("fire.out", s.at, (now - s.lit) / 20., s.most, "s it burned, blocks at most");
            return s.blocks == 0;
        });
        if (now - counted < EVERY && now >= counted || seats.isEmpty()) return;
        counted = now;
        Trace.write("fire.burning", null, seats.size(), all, "seats, blocks");
    }
}
