package stranger;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import ua.zentix.laws.v1.Cause;
import ua.zentix.laws.v1.Deed;
import ua.zentix.laws.v1.Gift;
import ua.zentix.laws.v1.Laws;
import ua.zentix.world.LawsOf;

/** A bomb with a clock. It is said when it is armed, so the engine has worked out its ruin by the time it goes off. */
public final class ClockBomb {
    static Deed arm(ServerLevel level, BlockPos at, UUID player, double kg, double seconds) {
        Laws laws = LawsOf.level(level);
        if (laws == null) return null; // the engine is off in this world
        Cause cause = Cause.of("clockbomb", UUID.randomUUID(), player);
        return laws.give(Gift.at(LawsOf.spot(level, at), 0, cause).put("tnt", kg), seconds);
    }

    /** In time: nothing has happened, and nobody was asked or told. */
    static void defuse(Deed bomb) {
        bomb.end();
    }
}
