package stranger;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import ua.zentix.laws.v1.Cause;
import ua.zentix.laws.v1.Deed;
import ua.zentix.laws.v1.Laws;
import ua.zentix.laws.v1.Rule;
import ua.zentix.world.LawsOf;

/** Wood in a ball bears less and less. The mod says how much is left of it; what then comes down is the engine's to say. */
public final class Woodworm {
    private final Rule here;
    private final Deed deed;

    Woodworm(ServerLevel level, BlockPos middle, double radius) {
        Laws laws = LawsOf.level(level);
        Cause cause = Cause.of("woodworm", UUID.randomUUID(), null);
        here = Rule.at(LawsOf.spot(level, middle), radius, cause);
        deed = laws.hold(here.times("bears/wood", .9));
    }

    /** @param left of its strength, 0 to 1 */
    void eats(double left) {
        deed.change(here.times("bears/wood", left));
    }

    /** What still stands has its strength back. */
    void poisoned() {
        deed.end();
    }
}
