package ua.zentix.incoming.nuclear.fright;

import net.minecraft.world.entity.PathfinderMob;

/** Whether one who runs gets on. Nobody hops on one spot under a nuclear flash: who has made no headway for a second gives that way up. */
public final class Headway {
    /** Less than this in {@link #SECOND} is no headway, blocks: a hop, a step aside and back. */
    private static final double STEP = 1.5;
    /** Ticks without headway; in a crowd, where they give way to each other, more. */
    private static final int SECOND = 20, CROWD = 60;

    private double x, z;
    private long since;

    public void begin(PathfinderMob mob, long now) {
        x = mob.getX();
        z = mob.getZ();
        since = now;
    }

    /** To be asked again and again while it runs. */
    public boolean none(PathfinderMob mob, long now) {
        if (Math.hypot(mob.getX() - x, mob.getZ() - z) > STEP) begin(mob, now);
        if (now - since < SECOND) return false;
        return now - since >= CROWD || mob.level().getEntitiesOfClass(PathfinderMob.class, mob.getBoundingBox().inflate(0.3, 0, 0.3), m -> m != mob).isEmpty();
    }
}
