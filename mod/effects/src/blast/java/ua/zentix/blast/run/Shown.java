package ua.zentix.blast.run;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import ua.zentix.base.Base;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Running;
import ua.zentix.blast.law.Charge;
import ua.zentix.blast.law.Fireball;

/**
 * What clients are told of explosions: kilograms and place, never a look. Charges that go off in one tick within each other's fireball
 * are one explosion to the eye and the ear.
 */
public final class Shown {
    /**
     * @param kg    TNT
     * @param high  of the charge over the ground or the water's surface, m; below it in water
     * @param water depth of the water at the place, m; 0: on land
     * @param digs  soil thrown out, share of the crater of so many kilograms on the ground, 0..1
     * @param ground the block under it
     * @param away  share of it whose wave gets out past what stands round it, 0..1: little from a closed cellar, none from a cave
     * @param stays share of its gases shown where it goes off, 0..1: the rest is told of by the openings it leaves through ({@link ua.zentix.base.api.Vents})
     */
    public record Seen(float kg, float high, float water, float digs, BlockState ground, float away, float stays) {
        Seen of(double out, double now, double away) {
            return new Seen((float) out, high, water, (float) now, ground, (float) away, stays);
        }

        Seen stays(double share) {
            return new Seen(kg, high, water, digs, ground, away, (float) share);
        }

        /** One explosion of this and another; {@code f}: the other's share of the kilograms. What each has dug adds up. */
        public Seen with(Seen s, double f) {
            Seen big = f > .5 ? s : this;
            return new Seen((float) Charge.held(kg + s.kg), (float) Mth.lerp(f, high, s.high), big.water, (float) Mth.lerp(f, digs, s.digs), big.ground, Math.max(away, s.away), (float) Mth.lerp(f, stays, s.stays));
        }
    }

    public static final Running.Type<Seen> TYPE = Running.type(Base.id("explosion"), StreamCodec.of((out, s) -> {
        for (float f : new float[]{s.kg, s.high, s.water, s.digs, s.away, s.stays}) out.writeFloat(f);
        out.writeById(Block.BLOCK_STATE_REGISTRY::getId, s.ground);
    }, in -> {
        float kg = in.readFloat(), high = in.readFloat(), water = in.readFloat(), digs = in.readFloat(), away = in.readFloat(), stays = in.readFloat();
        return new Seen(kg, high, water, digs, in.readById(Block.BLOCK_STATE_REGISTRY::byId), away, stays);
    }));
    /** Whoever comes within this many ticks still finds its smoke. */
    public static final int LASTS = 1200;
    /** Told this far, m for the cube root of a kilogram, and at most: where it is still heard (est.). */
    private static final double REACH = 120, FURTHEST = 1000;
    private record News(Cause cause, Vec3 at, Seen seen, boolean under) {}
    private record Told(Running.Event<Seen> event, long until) {}

    private final List<News> news = new ArrayList<>();
    private final List<Told> told = new ArrayList<>();

    /** Loads the class, and so registers its event. */
    public static void load() {}

    public static double reach(double kg) {
        return Math.min(FURTHEST, REACH * Math.cbrt(kg));
    }

    /** @param under it went off in a cave or a bunker under the ground: what goes off above is another explosion however near */
    void add(Cause cause, Vec3 at, Seen s, boolean under) {
        for (int i = 0; i < news.size(); i++) {
            News n = news.get(i);
            if (n.under != under) continue;
            double both = n.seen.kg + s.kg;
            if (n.at.distanceTo(at) > Fireball.BALL * Math.cbrt(both) || n.seen.water > 0 != s.water > 0) continue;
            double f = s.kg / both;
            news.set(i, new News(n.cause, n.at.lerp(at, f), n.seen.with(s, f), under));
            return;
        }
        news.add(new News(cause, at, s, under));
    }

    /** Once a tick, after its explosions. */
    void tick(ServerLevel level) {
        long now = level.getGameTime();
        for (News n : news) told.add(new Told(Running.start(level, TYPE, n.cause, n.at, reach(n.seen.kg), n.seen), now + LASTS));
        news.clear();
        told.removeIf(t -> {
            if (now >= t.until) t.event.end();
            return !t.event.live();
        });
    }
}
