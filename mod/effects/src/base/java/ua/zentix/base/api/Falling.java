package ua.zentix.base.api;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Flies blocks that somebody else has let go and taken out of the world: how they tumble, break up and come to rest. It takes nothing down and lays nothing: it says what became of each, and its asker does it. Server thread. */
public interface Falling {
    /** @param id the asker's own name for it; {@code speed}: m/s, as a push sent it off; null: it has lost its hold */
    record Let(long id, BlockPos from, BlockState is, @Nullable Vec3 speed) {}

    /** Each block is told of once: {@link #lies} or {@link #bits}. */
    interface Told {
        /** It comes to rest there, and looks so as it lies. */
        void lies(Let block, BlockPos at, BlockState as);

        /** It went to bits there; what things it left are on the ground already, but not what was in it. */
        void bits(Let block, Vec3 at);

        /** A piece has struck that face of a standing block (0 +x, 1 -x, 2 +y, 3 -y, 4 +z, 5 -z): N·s, and how fast it came, m/s. What gives by it is the asker's to say. */
        void struck(BlockPos at, int face, double push, double speed);
    }

    /** These fly from now on; those of one call that hang together go together. */
    void fly(ServerLevel level, Cause cause, List<Let> blocks, Told to);

    /** Who does it, from the server's start on; null: nobody is there. */
    static @Nullable Falling by() {
        return Holder.by;
    }

    static void by(@Nullable Falling by) {
        Holder.by = by;
    }

    /** One server runs in a game at a time, and this is a part of it, not its state. */
    final class Holder {
        private Holder() {}

        private static @Nullable Falling by;
    }
}
