package ua.zentix.destruction.api;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * Whoever takes blocks out of the world himself and lays them down himself, and has them flown here in between ({@link Destruction#fly}): what falls is his to say, so no law of support is asked, and the world is not written.
 * Each block he gave comes back once, by {@link #lies} or {@link #bits}. Server thread.
 */
public interface Flown {
    /**
     * @param key   his own name for it
     * @param from  where it stood: the world has nothing there any more
     * @param speed m/s, as it was pushed off; {@link Vec3#ZERO}: it has lost its hold
     * @param body  all of one call with the same number go over as one about their foot, each part as fast as its speed says; 0: by itself if it was pushed, else with what it touches
     */
    record Body(Object key, BlockPos from, BlockState is, Vec3 speed, long body) {}

    /** One block of a {@link Part}, by where it was in the frame of what it broke off. */
    record Of(Object key, BlockPos own, BlockState is) {}

    /**
     * What broke off something that moved or lay askew, and has lost its hold: those of its blocks that touch fly as one piece, turned and as fast as it was. {@code at}: where the middle of the block {@code own} is in the world.
     *
     * @param speed m/s, of that point; {@code spin}: rad/s
     */
    record Part(List<Of> blocks, BlockPos own, Vec3 at, Quaternionf turn, Vec3 speed, Vec3 spin) {}

    /** One that is in bits already, and no more his: {@code crushed} by what touched it, or too light to fly whole. {@code speed}: m/s, of its bits. */
    record Bits(BlockPos from, BlockState is, Vec3 speed, boolean crushed) {}

    /** It has come to rest there. {@code as}: how it lies, turned. */
    void lies(Object key, BlockPos at, BlockState as);

    /** It has gone to bits there. */
    void bits(Object key, BlockPos at);

    /** The piece that this block is part of has knocked against what stands: Pa and N s on that face, and its speed, m/s. */
    void knocks(Object key, BlockPos at, Direction face, double peak, double push, double speed);
}
