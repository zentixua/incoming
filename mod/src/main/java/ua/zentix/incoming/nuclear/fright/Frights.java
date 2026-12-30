package ua.zentix.incoming.nuclear.fright;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.AbstractIllager;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.MobPanic;
import ua.zentix.incoming.nuclear.NuclearWarhead;
import ua.zentix.incoming.registry.ModAttachments;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Who of the mobs is shocked by a nuclear flash, and telling the players near them. The thermal pulse has already asked, once
 * and with its own rays, whether the body sees the ball ({@code NuclearWarhead.expose}); this only takes the answer. All seen
 * within a tick go to each player in one packet.
 */
public final class Frights {
    /** Players this near are told, blocks: as far as vanilla shows a villager. */
    private static final double TOLD = 160;
    /** Mobs this near a player come first in the pulse: their flinch must not be late. */
    private static final double FIRST = 128;

    /** Server time for looking at those near a player at once, before the pulse comes to them one by one. */
    private static final long FIRST_NANOS = 4_000_000;
    /** Ticks between two looks for mobs that are gone and still held. */
    private static final int FORGET = 200;

    /** Seen this tick and not told yet, and what of the ball those near a player see. Unsaved level attachment. */
    public static final class Seen {
        private record One(Mob mob, int detonation, int start) {}

        private final List<One> list = new ArrayList<>();
        /** Share of the ball a body sees, until the pulse takes it. */
        private final Map<LivingEntity, Double> shares = new IdentityHashMap<>();
        private int detonation = -1;
    }

    private Frights() {}

    /** Whether the mob has arms to cover its eyes and eyes to cover: people of all kinds, not the undead, golems or bosses. */
    static boolean covers(LivingEntity e) {
        return (e instanceof AbstractVillager || e instanceof Witch || e instanceof AbstractIllager || e instanceof AbstractPiglin)
                && !e.getType().is(EntityTypeTags.UNDEAD) && !e.getType().is(Tags.EntityTypes.BOSSES);
    }

    /** A mob enters the level (server): who covers its eyes has the goal for it. */
    public static void joined(PathfinderMob mob) {
        if (!covers(mob) || goal(mob) != null) return;
        mob.goalSelector.addGoal(FrightGoal.PRIORITY, new FrightGoal(mob));
    }

    @Nullable
    public static FrightGoal goal(Mob mob) {
        for (WrappedGoal w : mob.goalSelector.getAvailableGoals()) if (w.getGoal() instanceof FrightGoal f) return f;
        return null;
    }

    /** The mob saw the ball of {@code d}. @return game time before which it does not run */
    public static long saw(Detonation d, Mob mob, long now) {
        boolean arms = covers(mob);
        if (!arms && !(mob instanceof Animal)) return now;
        // a mob without AI only throws its arms up: its goals never run
        FrightGoal goal = arms && !mob.isNoAi() ? goal(mob) : null;
        if (mob.isSleeping()) {
            if (goal != null) goal.woken(d);
            return now;
        }
        if (goal != null && goal.met(d)) return goal.runs();
        if (goal != null && goal.busy()) {
            goal.saw(d, Fright.of(mob.getUUID(), d.id()));
            return goal.runs();
        }
        // told next tick at best: a mob the pulse came to late flinches late, never from the middle
        Fright f = Fright.of(mob.getUUID(), d.id()).from((now - d.gameTime() + 1) / 20.0);
        mob.level().getData(ModAttachments.FRIGHTS).list.add(new Seen.One(mob, d.id(), (int) Math.round(f.start() * 20)));
        if (!arms) return now;
        if (goal != null) goal.saw(d, f);
        return d.gameTime() + (long) Math.ceil(f.run() * 20);
    }

    /** The mob does not see the ball: a villager under the open sky runs to hide all the same. */
    public static void noticed(ServerLevel level, Detonation d, Mob mob) {
        FrightGoal g = goal(mob);
        if (g == null || g.met(d) || !Shelters.open(level, mob.blockPosition())) return;
        long now = level.getGameTime(), runs = g.noticed(d, Fright.of(mob.getUUID(), d.id()), now);
        if (runs > now) MobPanic.flee(d, mob, now, runs);
    }

    /** The wave shook the shelter the mob is in and did not reach it. */
    public static void shaken(ServerLevel level, Detonation d, LivingEntity e) {
        FrightGoal g = e instanceof Mob mob ? goal(mob) : null;
        if (g != null) g.shaken(level, d);
    }

    /** The wave caught the mob. */
    public static void blown(Mob mob, Detonation d) {
        FrightGoal g = goal(mob);
        if (g != null) g.blown(d);
    }

    /**
     * Puts the pulse's list in order: players, then mobs near a player, then the rest from the burst outward. A busy server exposes one body a
     * tick, and a flinch a second late is no flinch: of those near a player it is asked here at once whether they see the ball.
     */
    public static void first(ServerLevel level, Detonation d, List<LivingEntity> all) {
        Set<LivingEntity> near = new HashSet<>();
        for (LivingEntity e : all) for (ServerPlayer p : level.players()) if (p.distanceToSqr(e) < FIRST * FIRST) near.add(e);
        all.sort(Comparator.comparing((LivingEntity e) -> !(e instanceof Player)).thenComparing(e -> !near.contains(e))
                .thenComparingDouble(e -> e.distanceToSqr(d.burst())));
        Seen seen = level.getData(ModAttachments.FRIGHTS);
        seen.shares.clear();
        seen.detonation = d.id();
        long t0 = System.nanoTime();
        for (LivingEntity e : all) {
            if (!(e instanceof Mob mob) || !near.contains(e) || !covers(e)) continue;
            if (System.nanoTime() - t0 > FIRST_NANOS) break;
            double share = NuclearWarhead.seenShare(level, d, e);
            seen.shares.put(e, share);
            if (share > 0) saw(d, mob, level.getGameTime());
            else noticed(level, d, mob);
        }
    }

    /** Share of the ball the body sees: as {@link #first} found it, else asked now. */
    public static double share(ServerLevel level, Detonation d, LivingEntity e) {
        if (level.hasData(ModAttachments.FRIGHTS)) {
            Seen seen = level.getData(ModAttachments.FRIGHTS);
            Double known = seen.detonation == d.id() ? seen.shares.remove(e) : null;
            if (known != null) return known;
        }
        return NuclearWarhead.seenShare(level, d, e);
    }

    /** How many mobs the level's fright holds (for tests). */
    public static int heldForTest(ServerLevel level) {
        return level.getData(ModAttachments.FRIGHTS).shares.size() + Shelters.of(level).held();
    }

    /** After the tick's nuclear work: what was seen in it goes out. */
    public static void onServerTick(ServerTickEvent.Post e) {
        for (ServerLevel level : e.getServer().getAllLevels()) {
            if (level.getGameTime() % FORGET == 0) {
                if (level.hasData(ModAttachments.SHELTERS)) Shelters.of(level).forget(level.getGameTime());
                if (level.hasData(ModAttachments.FRIGHTS)) level.getData(ModAttachments.FRIGHTS).shares.keySet().removeIf(Shelters::gone);
            }
            if (!level.hasData(ModAttachments.FRIGHTS)) continue;
            List<Seen.One> list = level.getData(ModAttachments.FRIGHTS).list;
            if (list.isEmpty()) continue;
            for (ServerPlayer p : level.players()) {
                for (int id : list.stream().mapToInt(Seen.One::detonation).distinct().toArray()) {
                    List<S2C.MobFright.One> told = new ArrayList<>();
                    for (Seen.One s : list) {
                        if (s.detonation == id && !s.mob.isRemoved() && p.distanceToSqr(s.mob) < TOLD * TOLD) told.add(new S2C.MobFright.One(s.mob.getId(), s.start));
                    }
                    if (!told.isEmpty()) PacketDistributor.sendToPlayer(p, new S2C.MobFright(UUID.randomUUID(), id, told));
                }
            }
            list.clear();
        }
    }
}
