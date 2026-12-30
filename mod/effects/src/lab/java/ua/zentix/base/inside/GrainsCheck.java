package ua.zentix.base.inside;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;

/** For GameTests: sand that waits for its tick. */
public final class GrainsCheck {
    public static final int MOST = Grains.MOST;

    private GrainsCheck() {}

    /** {@code n} places from {@code at} on, one a block, wait as if a change of ours had woken them. */
    public static void wake(ServerLevel level, BlockPos at, int n) {
        Grains.during(level, () -> {
            for (int i = 0; i < n; i++) Grains.lies(level, at.offset(i & 1023, 0, i >> 10), Blocks.SAND);
        });
    }

    public static int waiting(ServerLevel level) {
        return Grains.waiting(level);
    }
}
