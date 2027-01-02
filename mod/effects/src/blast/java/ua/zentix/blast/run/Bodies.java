package ua.zentix.blast.run;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.BlockWriter;
import ua.zentix.base.api.WorkBudget;
import ua.zentix.blast.BlastMod;
import ua.zentix.blast.law.Harm;
import ua.zentix.blast.law.Reach;
import ua.zentix.blast.law.Water;
import ua.zentix.destruction.law.Cells;

/**
 * Who stands in the way of a burst: what comes to each ({@link Reach}, {@link Gases}) goes through the one table ({@link Harm}) into the game's damage and motion. Hurt through the game's own {@code hurt}: armour, enchantments, shields and
 * difficulty keep their part. One burst is one harm to a body: what the gas adds after the front is the difference.
 */
final class Bodies {
    /** Health of the body the law speaks of, a player's: a boss loses as much of its own as a player would, not a share of it. */
    private static final double HEALTH = 20;
    /** presentation: what is thrown along the ground leaves it a little, or the game holds it there. */
    private static final double LIFT = .4;

    /** m: a charge that reaches farther is worked off the tick for everybody, for looking along so long a way to each of a crowd takes longer than a tick has. */
    private static final double NEAR = 30;

    private Bodies() {}

    /** One body and what one burst has done to it. */
    static final class Struck {
        final Entity body;
        /** 0..1, the same for all of it. */
        final double luck;
        /** By the front; and the harm it was given for it, as the table had it. */
        Harm.Felt felt = Harm.Felt.NOTHING;
        double given;
        /** It stands behind something: what the front did is still being worked. */
        boolean waits;

        Struck(Entity body, double luck) {
            this.body = body;
            this.luck = luck;
        }
    }

    /** One burst and how it hurts. {@code power}: of the game's explosion that is as strong. */
    record Burst(ServerLevel level, Author author, Vec3 at, double power) {}

    static Struck struck(ServerLevel level, Entity b) {
        return new Struck(b, .25 + .5 * level.random.nextDouble());
    }

    /** As far as any body is asked for: the front hurts nobody past it, the game moves nothing. */
    static double far(double kg, double power) {
        return Math.max(Reach.far(kg), 2 * power);
    }

    private static double[] heights(Entity b) {
        return new double[]{b.getY() + .1, b.getY(.5), b.getEyeY()};
    }

    /**
     * What the front does. Who has nothing in his way has it at once; who stands behind something, when the front has been worked through it, a tick later as a rule.
     *
     * @param land   as it is now, {@code shot}: the same to be read on any thread, asked for only if it is needed
     * @param tops   of that land
     * @param beside told once a tick until it is true
     */
    static List<Struck> harm(Burst x, double[] from, Cells land, Reach.Tops tops, Supplier<Cells> shot, Collection<? extends Entity> bodies, List<BooleanSupplier> beside) {
        List<Struck> all = new ArrayList<>(), shaded = new ArrayList<>();
        Reach open = Reach.open(land, from[0], from[1], from[2], from[3]);
        for (Entity b : bodies) {
            if (b.isRemoved() || b.level() != x.level || x.author.spares(b)) continue;
            Struck s = struck(x.level, b);
            all.add(s);
            double d = Math.sqrt(b.distanceToSqr(from[0], from[1], from[2]));
            if (d > open.far + b.getBbHeight()) continue;
            double[] h = heights(b);
            if (open.far < NEAR && open.clear(b.getX(), h[0], b.getZ(), tops)) gives(x, s, open.at(b.getX(), h, b.getZ(), b.getBbWidth()));
            else shaded.add(s);
        }
        if (shaded.isEmpty()) return all;
        Cells copy = shot.get();
        record Place(double x, double[] heights, double z, double width) {}
        List<Place> places = new ArrayList<>();
        for (Struck s : shaded) {
            s.waits = true;
            places.add(new Place(s.body.getX(), heights(s.body), s.body.getZ(), s.body.getBbWidth()));
        }
        CompletableFuture<List<Reach.Comes>> front = WorkBudget.background("blast", () -> {
            List<double[]> at = new ArrayList<>();
            for (Place p : places) for (double y : p.heights) at.add(new double[]{p.x, y, p.z});
            Reach r = Reach.of(copy, from[0], from[1], from[2], from[3], at);
            List<Reach.Comes> l = new ArrayList<>();
            for (Place p : places) l.add(r.at(p.x, p.heights, p.z, p.width));
            return l;
        });
        beside.add(() -> {
            if (!front.isDone()) return false;
            for (Struck s : shaded) s.waits = false;
            try {
                List<Reach.Comes> l = front.join();
                for (int i = 0; i < l.size(); i++) gives(x, shaded.get(i), l.get(i));
            } catch (CompletionException | CancellationException e) {
                BlastMod.LOG.error("The front of a burst at {} could not be worked: who stands behind something there is not hurt", x.at, e);
            }
            return true;
        });
        return all;
    }

    private static void gives(Burst x, Struck s, @Nullable Reach.Comes c) {
        Entity b = s.body;
        if (c == null || b.isRemoved() || b.level() != x.level) return;
        double near = 1 - Math.min(1, b.position().distanceTo(x.at) / (2 * x.power));
        // past death the game's own amount, for those who have more health than a player
        double game = near > 0 ? (near * near + near) * 7 * x.power + 1 : 0, share = Harm.share(c.felt(), s.luck);
        s.felt = c.felt();
        s.given = !(b instanceof LivingEntity) ? game * c.share() : share < 1 ? HEALTH * share : Math.max(HEALTH, game);
        hurt(x.author, b, s.given);
        double v = c.push() / 20 * x.author.push(b) * (1 - firm(b));
        if (v < .01) return;
        Vec3 way = b.getBoundingBox().getCenter().subtract(x.at);
        way = new Vec3(way.x, Math.max(way.y, 0) + LIFT * Math.sqrt(way.x * way.x + way.z * way.z), way.z);
        if (way.lengthSqr() < 1e-6) way = new Vec3(0, 1, 0);
        push(x.level, x.author.x, b, way.normalize().scale(v));
    }

    private static double health(Harm.Felt f, double luck) {
        return HEALTH * Harm.share(f, luck);
    }

    /** What the gas did to a body after the fronts of these bursts, all of which it has felt by now. {@code v}: m/s it gave. */
    static void gas(ServerLevel level, Author a, List<Struck> fronts, Harm.Felt gas, double[] v) {
        Entity b = fronts.getFirst().body;
        if (b.isRemoved() || b.level() != level) return;
        if (b instanceof LivingEntity && !a.sets()) {
            if (b.fireImmune()) gas = new Harm.Felt(gas.chest(), gas.thrown(), gas.meets(), 0);
            double given = 0;
            for (Struck s : fronts) {
                gas = gas.and(s.felt);
                given = Math.max(given, s.given);
            }
            double all = health(gas, fronts.getFirst().luck);
            // while it still feels the front the game itself takes only what is more than that
            if (all > given + .5) hurt(a, b, b.invulnerableTime > 10 ? all : all - given);
        }
        double by = a.push(b) * (1 - firm(b)) / 20;
        Vec3 way = new Vec3(v[0], Math.max(v[1], LIFT * .5 * Math.sqrt(v[0] * v[0] + v[2] * v[2])), v[2]).scale(by);
        if (way.lengthSqr() > 4e-4) push(level, a.x, b, way);
    }

    /** How the wind takes it, {@link Harm#DRAG}: a boat and a cart by their own size and weight (est.), what lies about goes with the wind. */
    static double drag(Entity b) {
        if (b instanceof LivingEntity) return Harm.drag(b.getBbWidth());
        if (b instanceof Boat) return .5 * .8 / 100;
        if (b instanceof AbstractMinecart) return .5 / 250;
        return b instanceof ItemEntity ? .5 * .06 / .5 : .5 / 20;
    }

    private static double firm(Entity b) {
        return b instanceof LivingEntity l ? l.getAttributeValue(Attributes.EXPLOSION_KNOCKBACK_RESISTANCE) : 0;
    }

    private static void hurt(Author a, Entity b, double ours) {
        float hurt = a.hurt(b, ours);
        if (hurt < .5f || !b.hurt(a.source, hurt)) return;
        // a mob goes for who hurt it, but not into another world: its goals would measure the way by bare coordinates
        if (b instanceof LivingEntity l && a.source.getEntity() instanceof LivingEntity by && by.level() != b.level() && l.getLastHurtByMob() == by) l.setLastHurtByMob(null);
    }

    private static void push(ServerLevel level, Explosion x, Entity b, Vec3 by) {
        by = EventHooks.getExplosionKnockback(level, x, b, by);
        if (!(b instanceof Player p) || !p.isSpectator() && !(p.isCreative() && p.getAbilities().flying)) {
            b.setDeltaMovement(b.getDeltaMovement().add(by));
            b.hurtMarked = true;
        }
        b.onExplosionHit(x.getDirectSourceEntity());
    }

    /** Bodies, and with {@code things} all else that is no block, within {@code reach} blocks that the game's own explosion has not found: claims are asked for them; who made it is not hurt by it, as in the game. */
    static List<Entity> round(ServerLevel level, Explosion x, Vec3 at, double reach, boolean things, BlockWriter writer) {
        List<Entity> all = new ArrayList<>();
        for (Entity e : level.getEntities(x.getDirectSourceEntity(), AABB.ofSize(at, 2 * reach, 2 * reach, 2 * reach))) if (things || e instanceof LivingEntity) all.add(e);
        writer.spare(all);
        return all;
    }

    /** Those who swim in the water a charge went off in. */
    static void swimmers(ServerLevel level, Author a, Cells cells, double kg, BlockWriter writer) {
        Explosion x = a.x;
        Vec3 at = x.center();
        double[] hit = new double[2];
        for (Entity e : round(level, x, at, Water.FURTHEST, false, writer)) {
            LivingEntity b = (LivingEntity) e;
            if (!b.isInWater() || a.spares(b)) continue;
            AABB box = b.getBoundingBox();
            double y = b.getY(Math.min(.5, .5 * b.getFluidTypeHeight(b.getMaxHeightFluidType()) / Math.max(.1, b.getBbHeight())));
            Water.hit(cells, at.x, at.y, at.z, kg, b.getX(), y, b.getZ(), box.getXsize() * box.getYsize() * box.getZsize(), .25 + .5 * level.random.nextDouble(), hit);
            hurt(a, b, HEALTH * hit[0]);
            double v = hit[1] / 20 * a.push(b) * (1 - b.getAttributeValue(Attributes.EXPLOSION_KNOCKBACK_RESISTANCE));
            if (v < .01) continue;
            push(level, x, b, new Vec3(b.getX() - at.x, y - at.y, b.getZ() - at.z).normalize().scale(v));
        }
    }
}
