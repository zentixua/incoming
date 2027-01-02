package ua.zentix.incoming.exam;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.WorldRules;
import ua.zentix.blast.api.Detonation;
import ua.zentix.destruction.api.Destruction;

import java.util.List;

/**
 * How the exam does what no player can: a charge of any weight, blocks taken out with all that follows. Whatever goes through the game itself (TNT, a creeper, our weapons, a flint) needs no way of its own, and most scenes
 * are of that kind. The new engine is given its two sentences here when it has them, and nowhere else.
 */
interface Way {
    void charge(ServerLevel l, Vec3 at, double kg);

    void take(ServerLevel l, List<BlockPos> blocks);

    static Way chosen() {
        return new Today();
    }

    final class Today implements Way {
        private static Cause cause() {
            return Cause.of(ResourceLocation.fromNamespaceAndPath("zentix_explosions", "world"), null, null, WorldRules.ALL);
        }

        @Override
        public void charge(ServerLevel l, Vec3 at, double kg) {
            Detonation.of(at, kg, cause()).go(l, a -> {
                if (a != Detonation.Answer.WENT_OFF) throw new IllegalStateException("the charge: " + a);
            });
        }

        @Override
        public void take(ServerLevel l, List<BlockPos> blocks) {
            Destruction.Event e = Destruction.open(l, blocks.getFirst(), cause());
            for (BlockPos p : blocks) e.remove(p, Vec3.ZERO, true);
            e.close();
        }
    }
}
