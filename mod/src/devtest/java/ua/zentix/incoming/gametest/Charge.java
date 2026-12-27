package ua.zentix.incoming.gametest;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.WorldRules;
import ua.zentix.blast.api.Detonation;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.incoming.warhead.Warheads;

/** A bare charge of the explosions library, without a weapon round it. */
final class Charge {
    private final ServerLevel level;
    private final Vec3 at;
    private boolean gone;

    private Charge(ServerLevel level, Vec3 at) {
        this.level = level;
        this.at = at;
    }

    static Cause cause() {
        return new Cause(UUID.randomUUID(), Warheads.ORIGIN, null, null, WorldRules.ALL);
    }

    static Charge at(ServerLevel level, Vec3 at, double kg) {
        Charge c = new Charge(level, at);
        Detonation.of(at, kg, cause()).unseen().go(level, a -> {
            if (a != Detonation.Answer.WENT_OFF) throw new IllegalStateException("the charge did not go off: " + a);
        }, () -> c.gone = true);
        return c;
    }

    /** Its last block has left the world, and all that lost its support lies. */
    boolean done() {
        return gone && !Destruction.falls(level, BlockPos.containing(at), 32);
    }
}
