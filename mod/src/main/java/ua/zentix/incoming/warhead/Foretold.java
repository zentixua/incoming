package ua.zentix.incoming.warhead;

import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.blast.api.Detonation;
import ua.zentix.incoming.strike.WeaponType;

/**
 * What a round on its way has said of its burst: that it comes, where, and in how many ticks; that it has moved; that it will not come. What it breaks is worked out meanwhile by whoever hears it ({@link Detonation#ahead}).
 * Saying it changes nothing in the world, and a burst nobody has announced is worked the same.
 */
public final class Foretold {
    /**
     * Ticks before its burst at which a round says where that will be. The first time is for what hangs on weight and height alone, and takes seconds of a great charge; the later ones know better from which side it comes.
     */
    private static final int[] SAYS = {200, 40, 16, 8, 4, 2};
    /** A burst this near to the place that was said may still be the one that was meant, blocks. */
    private static final double NEAR = 2;

    /** The round itself; its id is asked anew each time, for one read from a save gets its own later than this. */
    private final Entity body;
    /** How many of its times have passed. */
    private int said;
    /** The place last said; null: nothing is expected of it. */
    private @Nullable Vec3 at;

    public Foretold(Entity body) {
        this.body = body;
    }

    /** Whether it should say anew where it will burst, so many ticks before. */
    public boolean due(double ticks) {
        return Detonation.foresees() && said < SAYS.length && ticks <= SAYS[said];
    }

    /** It will burst there in so many ticks, if nothing comes between. What it said before is forgotten. */
    public void says(ServerLevel level, WeaponType weapon, ContactPath.Burst burst, @Nullable UUID owner, double ticks) {
        while (due(ticks)) said++;
        if (!(weapon.spec().charge() > 0)) return;
        at = burst.at();
        ua.zentix.laws.core.T.say("SAYS in " + ticks + " at " + at + " holed " + burst.holed() + " from " + body.position() + " who " + body.getId());
        Warheads.charge(level, weapon, burst, body, owner).ahead(level, body.getUUID(), Math.max(1, (int) ticks));
    }

    /** It bursts now: shot down, or met by something on its way, elsewhere than it said. */
    public void bursts(ServerLevel level, Vec3 where) {
        ua.zentix.laws.core.T.flash = System.nanoTime();
        ua.zentix.laws.core.T.say("BURSTS " + where + " said " + at);
        if (at != null && at.distanceTo(where) > NEAR) over(level);
        at = null;
    }

    /** It has left the world: unless it has burst, what it said will not come. */
    public void over(ServerLevel level) {
        if (at != null) Detonation.off(level, body.getUUID());
        at = null;
    }
}
