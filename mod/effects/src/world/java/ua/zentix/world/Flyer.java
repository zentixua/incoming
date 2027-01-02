package ua.zentix.world;

import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import ua.zentix.base.api.Cause;
import ua.zentix.laws.core.Loose;

/** Who flies what the engine has let loose ({@link WorldLaws#flies}). He knows nothing of the engine: what falls, and where it lies in the end, is the engine's to say. Server thread. */
public interface Flyer {
    /** @param speed m/s, as it was pushed off; {@link Vec3#ZERO}: it has lost its hold */
    record Body(Loose key, BlockPos from, BlockState is, Vec3 speed) {}

    /** What becomes of them: each comes back once, by {@link #lies} or {@link #bits}. */
    interface Back {
        /** It is shown from this tick on, so its block may go. Each once, before all else. */
        void begins(Loose key);

        /** @param as how it lies: turned, as a rule */
        void lies(Loose key, BlockPos at, BlockState as);

        void bits(Loose key, BlockPos at);

        /** The piece it is part of has struck what stands: Pa and N s on that face, and its speed, m/s. */
        void knocks(Loose key, BlockPos at, Direction face, double peak, double push, double speed);
    }

    /** One that went to bits where it stood: {@code crushed} by what touched it, or too light to fly whole. */
    record Bits(BlockPos from, BlockState is, Vec3 speed, boolean crushed) {}

    /** They are to fly from where they stand. The world may show them there still, until they {@link Back#begins begin}. */
    void fly(ServerLevel level, Cause cause, List<Body> bodies, Back back);

    /** These have left the world in this tick and are in bits: to be seen and heard, nothing of them comes back. */
    default void breaks(ServerLevel level, Cause cause, List<Bits> bits, Back back) {}

    /** These were pressed, have bent so far of all they can, 0 to 1, and hold. */
    default void bends(ServerLevel level, Cause cause, Map<BlockPos, Float> share) {}
}
