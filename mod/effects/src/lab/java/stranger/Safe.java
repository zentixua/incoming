package stranger;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import ua.zentix.laws.v1.Handle;
import ua.zentix.laws.v1.Laws;
import ua.zentix.laws.v1.Place;
import ua.zentix.world.LawsOf;

/** A block that nothing of the engine's breaks, and a list of what was broken round it, by whom and why. */
public final class Safe implements AutoCloseable {
    final List<String> damage = new ArrayList<>();
    private final Handle guard, ear;

    Safe(ServerLevel level, BlockPos at) {
        Laws laws = LawsOf.level(level);
        Place here = LawsOf.spot(level, at);
        guard = laws.guard(proposed -> proposed.at().equals(here), "broken");
        ear = laws.told("broken", n -> damage.add(n.text("was") + " " + n.text("why") + ", " + n.cause().mod()));
    }

    @Override
    public void close() {
        guard.close();
        ear.close();
    }
}
