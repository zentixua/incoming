package ua.zentix.blast.run;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Running;
import ua.zentix.base.api.Shock;
import ua.zentix.base.api.sound.Exposure;
import ua.zentix.base.api.sound.Outdoor;
import ua.zentix.blast.law.Charge;
import ua.zentix.blast.law.Fireball;
import ua.zentix.blast.law.Water;

/**
 * What clients are told of explosions: kilograms and place, never a look. Charges that go off in one tick within each other's fireball
 * are one explosion to the eye and the ear.
 * <p>
 * Who is near ({@link Outdoor#NEAR}) is told of each as it goes off. To everyone else, and to whoever comes while the smoke stands, those of one place are one: the first is told
 * at once, what follows it there within {@link #GATHERS} ticks goes together, as one cloud with the {@link Beat}s of its sound. So a depot is a few packets, and a place
 * where TNT goes off for hours is at most two a second.
 */
public final class Shown {
    /** A part of a gathered blast to the ear: {@code kg} of it that went off {@code ago} ticks before it was told. */
    public record Beat(int ago, float kg) {}

    /**
     * @param kg    TNT
     * @param high  of the charge over the ground or the water's surface, m; below it in water
     * @param water depth of the water at the place, m; 0: on land
     * @param digs  soil thrown out, share of the crater of so many kilograms on the ground, 0..1
     * @param ground the block under it
     * @param away  share of it whose wave gets out past what stands round it, 0..1: little from a closed cellar, none from a cave
     * @param stays share of its gases shown where it goes off, 0..1: the rest is told of by the openings it leaves through ({@link ua.zentix.base.api.Vents})
     * @param beats of its sound, the first first; none: all of it goes off as it is told
     */
    public record Seen(float kg, float high, float water, float digs, BlockState ground, float away, float stays, List<Beat> beats) {
        public Seen(float kg, float high, float water, float digs, BlockState ground, float away) {
            this(kg, high, water, digs, ground, away, 1, List.of());
        }

        Seen of(double out, double now, double away) {
            return new Seen((float) out, high, water, (float) now, ground, (float) away, stays, beats);
        }

        Seen stays(double share) {
            return new Seen(kg, high, water, digs, ground, away, (float) share, beats);
        }

        /** One explosion of this and another; {@code f}: the other's share of the kilograms. What each has dug adds up. */
        public Seen with(Seen s, double f) {
            Seen big = f > .5 ? s : this;
            return new Seen((float) Charge.held(kg + s.kg), (float) Mth.lerp(f, high, s.high), big.water, (float) Mth.lerp(f, digs, s.digs), big.ground, Math.max(away, s.away), (float) Mth.lerp(f, stays, s.stays), beats);
        }

        /** It is shut in if less of it gets out (est.): in a cave or a closed cellar, not in a pit. */
        private static final double SHUT = .1;

        /** Whether the two may be one: what is shut in and what goes off in the open are not, however near. */
        boolean like(Seen s) {
            return water > 0 == s.water > 0 && away < SHUT == s.away < SHUT;
        }

        /** The same for who is far: of each as much gets out as did. */
        Seen gathered(Seen s, double f) {
            Seen both = with(s, f);
            return new Seen(both.kg, both.high, both.water, both.digs, both.ground, (float) Mth.lerp(f, away, s.away), both.stays, beats);
        }

        Seen beats(List<Beat> beats) {
            return new Seen(kg, high, water, digs, ground, away, stays, beats);
        }

        /** What its wave comes from, kg of TNT in free air, of {@code part} kg of it: more over ground, and water lets little out (est.). */
        public double works(double part) {
            return water > 0 ? Math.max(.02 * part, Shock.GROUND * part * Water.vents(part, -high)) : Shock.GROUND * part;
        }

        /** Share of that which comes out into the open land: half of it out, and the walls do not hold it. */
        public double out() {
            return away > .5 ? 1 : away;
        }

        /** How far it is told of, m: who is near works out by himself what of it comes to him. */
        public double reach() {
            return Math.max(Outdoor.NEAR, Exposure.reach(works(kg) * out()));
        }

        /** How long its smoke is told of, ticks: it thins as it spreads, so four times the charge hangs twice as long (est.). */
        int lasts() {
            return (int) (20 * Math.min(LONGEST, HANGS * Math.sqrt(kg)));
        }
    }

    public static final Running.Type<Seen> TYPE = Running.type(Base.id("explosion"), StreamCodec.of(Shown::write, Shown::read));
    /** Smoke of one kilogram hangs in the air so long, s, and at most: the engine brings back no older cloud. */
    private static final double HANGS = 14, LONGEST = 600;
    /** The longest any is told after it went off, ticks. */
    public static final int LASTS = (int) (20 * LONGEST);
    /** Blasts of one place are gathered so long for who is not near, ticks: the sound needs four times that to them. */
    private static final int GATHERS = 10;
    /** The ear sums what comes within this, ticks: one beat. */
    private static final int BEAT = (int) Math.round(20 * Exposure.INTEGRATION_S);
    /** Clouds of a world who comes later is told of, at most; a player who enters gets all at once, some 30 kB. */
    private static final int KEPT = 256;

    private record News(Cause cause, Vec3 at, Seen seen, boolean under) {}
    /** Told of now: the blasts of a place in one. {@code near}: who was told of each instead, and is still in this world. */
    private record Cloud(Running.Event<Seen> event, Set<UUID> near, long born, long until) {}

    /** What goes off at a place a moment after another was told of there. */
    private static final class Gathered {
        final Set<UUID> near;
        final List<long[]> when = new ArrayList<>();
        final List<Double> kg = new ArrayList<>();
        News sum;

        Gathered(News first, Set<UUID> near, long now) {
            this.near = near;
            sum = first;
            beat(first, now);
        }

        void add(News n, long now) {
            double f = n.seen.kg / (sum.seen.kg + n.seen.kg);
            sum = new News(sum.cause, sum.at.lerp(n.at, f), sum.seen.gathered(n.seen, f), sum.under);
            beat(n, now);
        }

        private void beat(News n, long now) {
            int last = when.size() - 1;
            if (last >= 0 && now - when.get(last)[0] < BEAT) kg.set(last, kg.get(last) + n.seen.kg);
            else {
                when.add(new long[]{now});
                kg.add((double) n.seen.kg);
            }
        }

        News told(long now) {
            List<Beat> beats = new ArrayList<>();
            for (int i = 0; i < kg.size(); i++) beats.add(new Beat((int) (now - when.get(i)[0]), (float) Charge.held(kg.get(i))));
            return new News(sum.cause, sum.at, sum.seen.beats(beats), sum.under);
        }
    }

    private static final class Place {
        News last;
        long until;
        @Nullable Gathered more;

        Place(News first, long until) {
            last = first;
            this.until = until;
        }

        /** Whether who is not near sees the smoke of both as one. */
        boolean takes(News n) {
            News here = more == null ? last : more.sum;
            return alike(here, n) && here.at.distanceTo(n.at) <= Fireball.cloud(here.seen.kg + n.seen.kg);
        }
    }

    private final List<News> news = new ArrayList<>();
    private final List<Running.Event<Seen>> single = new ArrayList<>();
    private final List<Place> places = new ArrayList<>();
    private final ArrayDeque<Cloud> clouds = new ArrayDeque<>();

    /** Loads the class, and so registers its event. */
    public static void load() {}

    private static boolean alike(News a, News b) {
        return a.under == b.under && a.seen.like(b.seen);
    }

    private static News both(News a, News b) {
        double f = b.seen.kg / (a.seen.kg + b.seen.kg);
        return new News(a.cause, a.at.lerp(b.at, f), a.seen.with(b.seen, f), a.under);
    }

    /** @param under it went off in a cave or a bunker under the ground: what goes off above is another explosion however near */
    void add(Cause cause, Vec3 at, Seen s, boolean under) {
        News one = new News(cause, at, s, under);
        for (int i = 0; i < news.size(); i++) {
            News n = news.get(i);
            if (!alike(n, one) || n.at.distanceTo(at) > Fireball.BALL * Math.cbrt(n.seen.kg + s.kg)) continue;
            news.set(i, both(n, one));
            return;
        }
        news.add(one);
    }

    /** Once a tick, after its explosions. */
    void tick(ServerLevel level) {
        long now = level.getGameTime();
        single.forEach(Running.Event::end);
        single.clear();
        for (News n : news) {
            Place p = places.stream().filter(o -> o.takes(n)).findFirst().orElse(null);
            Set<UUID> near;
            if (p == null) {
                near = near(level, n.at);
                places.add(new Place(n, now + GATHERS));
                cloud(level, n, near, now);
            } else if (p.more == null) {
                near = near(level, n.at);
                p.more = new Gathered(n, near, now);
            } else {
                near = p.more.near;
                p.more.add(n, now);
            }
            if (!near.isEmpty()) single.add(Running.start(level, TYPE, n.cause, n.at, (player, told) -> near.contains(player.getUUID()), n.seen));
        }
        news.clear();
        places.removeIf(p -> {
            if (now < p.until) return false;
            if (p.more == null) return true;
            p.last = p.more.told(now);
            cloud(level, p.last, p.more.near, now);
            p.more = null;
            p.until = now + GATHERS;
            return false;
        });
        if (clouds.isEmpty() && places.isEmpty()) return;
        // who leaves this world comes back to clean air, and is told like anyone who comes later
        Set<UUID> here = level.players().stream().map(ServerPlayer::getUUID).collect(Collectors.toSet());
        places.forEach(p -> {
            if (p.more != null) p.more.near.retainAll(here);
        });
        clouds.removeIf(c -> {
            c.near.retainAll(here);
            if (now >= c.until) c.event.end();
            return !c.event.live();
        });
    }

    private static Set<UUID> near(ServerLevel level, Vec3 at) {
        Set<UUID> near = new HashSet<>();
        for (ServerPlayer p : level.players()) if (p.position().distanceTo(at) < Outdoor.NEAR) near.add(p.getUUID());
        return near;
    }

    private void cloud(ServerLevel level, News n, Set<UUID> near, long now) {
        Running.Hearers within = Running.Hearers.within(n.at, n.seen.reach());
        clouds.add(new Cloud(Running.start(level, TYPE, n.cause, n.at, (p, told) -> !near.contains(p.getUUID()) && within.tells(p, told), n.seen), near, now, now + n.seen.lasts()));
        // a place that never rests gives up its own, not the smoke of others; what thins first goes first, but nothing nobody has been told of yet
        while (clouds.size() > KEPT) {
            Cloud old = clouds.stream().filter(c -> c.born < now)
                    .min(Comparator.comparing((Cloud c) -> c.event.at().distanceTo(n.at) >= Fireball.cloud(n.seen.kg)).thenComparingLong(Cloud::until)).orElse(null);
            if (old == null) return;
            clouds.remove(old);
            old.event.end();
        }
    }

    private static void write(RegistryFriendlyByteBuf to, Seen s) {
        to.writeFloat(s.kg);
        to.writeFloat(s.high);
        to.writeFloat(s.water);
        to.writeFloat(s.digs);
        to.writeVarInt(Block.getId(s.ground));
        to.writeFloat(s.away);
        to.writeFloat(s.stays);
        to.writeCollection(s.beats, (b, beat) -> b.writeVarInt(beat.ago).writeFloat(beat.kg));
    }

    private static Seen read(RegistryFriendlyByteBuf from) {
        return new Seen(from.readFloat(), from.readFloat(), from.readFloat(), from.readFloat(), Block.stateById(from.readVarInt()), from.readFloat(), from.readFloat(),
                from.readList(b -> new Beat(b.readVarInt(), b.readFloat())));
    }
}
