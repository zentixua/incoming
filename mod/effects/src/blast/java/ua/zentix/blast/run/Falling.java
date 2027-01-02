package ua.zentix.blast.run;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import ua.zentix.base.api.Cause;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.destruction.api.Flown;
import ua.zentix.laws.core.Loose;
import ua.zentix.world.Flyer;

/** What the engine lets loose flies as today's falls do. Neither knows the other: here they meet. */
final class Falling implements Flyer {
    /** One for a world, as falls of one owner near each other are one. */
    private final Map<Back, Flown> owners = new IdentityHashMap<>();

    @Override
    public void fly(ServerLevel level, Cause cause, List<Body> bodies, Back back) {
        List<Flown.Body> all = new ArrayList<>(bodies.size());
        for (Body b : bodies) all.add(new Flown.Body(b.key(), b.from(), b.is(), b.speed()));
        Destruction.fly(level, cause, all, owners.computeIfAbsent(back, Falling::owner));
    }

    @Override
    public void breaks(ServerLevel level, Cause cause, List<Bits> bits, Back back) {
        List<Flown.Bits> all = new ArrayList<>(bits.size());
        for (Bits b : bits) all.add(new Flown.Bits(b.from(), b.is(), b.speed(), b.crushed()));
        Destruction.breaks(level, cause, all, owners.computeIfAbsent(back, Falling::owner));
    }

    @Override
    public void bends(ServerLevel level, Cause cause, Map<BlockPos, Float> share) {
        Destruction.bends(level, cause, share);
    }

    void forget() {
        owners.clear();
    }

    private static Flown owner(Back back) {
        return new Flown() {
            @Override
            public void begins(Object key) {
                back.begins((Loose) key);
            }

            @Override
            public void lies(Object key, BlockPos at, BlockState as) {
                back.lies((Loose) key, at, as);
            }

            @Override
            public void bits(Object key, BlockPos at) {
                back.bits((Loose) key, at);
            }

            @Override
            public void knocks(Object key, BlockPos at, Direction face, double peak, double push, double speed) {
                back.knocks((Loose) key, at, face, peak, push, speed);
            }
        };
    }
}
