package ua.zentix.incoming.nuclear.fright;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.AbstractIllager;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.registry.ModAttachments;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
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

    /** Seen this tick and not told yet. Unsaved level attachment. */
    public static final class Seen {
        private record One(Mob mob, int detonation, int start) {}

        private final List<One> list = new ArrayList<>();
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
        // a wandering trader has no hands for doors in vanilla: they work only on its way to a shelter (canOpenDoors)
        if (mob instanceof WanderingTrader && mob.getNavigation() instanceof GroundPathNavigation) mob.goalSelector.addGoal(1, new OpenDoorGoal(mob, true));
    }

    @Nullable
    public static FrightGoal goal(Mob mob) {
        for (WrappedGoal w : mob.goalSelector.getAvailableGoals()) if (w.getGoal() instanceof FrightGoal f) return f;
        return null;
    }

    /** The mob saw the ball of {@code d}. @return game time before which it does not run */
    public static long saw(Detonation d, Mob mob, long now) {
        boolean arms = covers(mob);
        if (!arms && !(mob instanceof Animal) || mob.isSleeping()) return now;
        // told next tick at best: a mob the pulse came to late flinches late, never from the middle
        Fright f = Fright.of(mob.getUUID(), d.id()).from((now - d.gameTime() + 1) / 20.0);
        mob.level().getData(ModAttachments.FRIGHTS).list.add(new Seen.One(mob, d.id(), (int) Math.round(f.start() * 20)));
        if (!arms) return now;
        FrightGoal goal = goal(mob);
        if (goal != null) goal.saw(d, f);
        return d.gameTime() + (long) Math.ceil(f.run() * 20);
    }

    /** The wave caught the mob. */
    public static void blown(Mob mob) {
        FrightGoal g = goal(mob);
        if (g != null) g.blown();
    }

    /** Order of the pulse: players, then mobs near a player, then the rest from the burst outward. */
    public static Comparator<LivingEntity> order(ServerLevel level, Detonation d, List<LivingEntity> all) {
        Set<LivingEntity> near = new HashSet<>();
        for (LivingEntity e : all) for (ServerPlayer p : level.players()) if (p.distanceToSqr(e) < FIRST * FIRST) near.add(e);
        return Comparator.comparing((LivingEntity e) -> !(e instanceof Player)).thenComparing(e -> !near.contains(e))
                .thenComparingDouble(e -> e.distanceToSqr(d.burst()));
    }

    /** After the tick's nuclear work: what was seen in it goes out. */
    public static void onServerTick(ServerTickEvent.Post e) {
        for (ServerLevel level : e.getServer().getAllLevels()) {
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
