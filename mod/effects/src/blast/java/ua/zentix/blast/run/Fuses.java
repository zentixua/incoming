package ua.zentix.blast.run;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.phys.Vec3;

/**
 * What of the game says its burst ahead: lit TNT that lies still, a creeper that swells. They are looked at, never touched; when one goes off otherwise than it looked, its burst is asked for as any sudden one.
 */
final class Fuses {
    /** Ticks: less is no warning worth the asking; of more the land would change meanwhile. */
    private static final int LEAST = 3, MOST = 100;
    /** More of one tick than this may be counted as fewer ({@link Charges#goesOff}): what they will be is not known before. */
    private static final int MANY = 48;

    private static final class One {
        final Entity of;
        Vec3 was = Vec3.ZERO;
        boolean said;

        One(Entity of) {
            this.of = of;
        }
    }

    private final ServerLevel level;
    private final List<One> lit = new ArrayList<>();

    Fuses(ServerLevel level) {
        this.level = level;
    }

    void joins(Entity e) {
        if (e.getClass() == PrimedTnt.class || e.getClass() == Creeper.class) lit.add(new One(e));
    }

    /** Those whose burst is known since this tick, by the tick it comes. */
    Map<Integer, List<Bursts.Fore>> tick() {
        lit.removeIf(o -> o.of.isRemoved());
        Map<Integer, List<Bursts.Fore>> by = new HashMap<>();
        for (One o : lit) {
            Vec3 at = o.of.position();
            boolean still = at.distanceToSqr(o.was) < 1e-6;
            o.was = at;
            if (!still) o.said = false;
            int left = left(o.of);
            if (o.said || !still || left < LEAST || left > MOST || !takes(o.of)) continue;
            o.said = true;
            // as the game sets each off
            by.computeIfAbsent(level.getServer().getTickCount() + left, k -> new ArrayList<>()).add(new Bursts.Fore(o.of instanceof PrimedTnt ? new Vec3(at.x, o.of.getY(.0625), at.z) : at, Charges.kg(power(o.of), Charges.of(o.of)), null));
        }
        by.values().removeIf(l -> l.size() > MANY);
        return by;
    }

    private static int left(Entity e) {
        if (e instanceof PrimedTnt t) return t.getFuse();
        Creeper c = (Creeper) e;
        // it swells by one a tick; lit by hand it goes on whoever runs away
        return c.getSwellDir() > 0 ? Math.round((1 - c.getSwelling(1)) * 28) + 2 : Integer.MAX_VALUE;
    }

    private static double power(Entity e) {
        return e instanceof Creeper c ? c.isPowered() ? 6 : 3 : Heap.POWER;
    }

    private boolean takes(Entity e) {
        return Rays.takes(level, new Explosion(level, e, e.getX(), e.getY(), e.getZ(), (float) power(e), false, Explosion.BlockInteraction.DESTROY_WITH_DECAY));
    }
}
