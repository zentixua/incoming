package ua.zentix.blast.run;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import ua.zentix.base.api.BlockWriter;
import ua.zentix.blast.law.Blast;
import ua.zentix.blast.law.Harm;
import ua.zentix.blast.law.Water;
import ua.zentix.destruction.law.Cells;

/** Living bodies in a wave. Hurt through the game's own {@code hurt}: armour, enchantments, shields and difficulty keep their part. */
final class Bodies {
    /** Health of the body the law speaks of, a player's: a boss loses as much of its own as a player would, not a share of it. */
    private static final double HEALTH = 20;

    private Bodies() {}

    /** @param power of the game's explosion that is as strong */
    static void harm(ServerLevel level, Author a, Vec3 at, double power, Blast blast, Collection<? extends Entity> bodies) {
        Explosion x = a.x;
        for (Entity b : bodies) {
            if (b.isRemoved() || b.level() != level || b.ignoreExplosion(x)) continue;
            double bx = b.getX(), bz = b.getZ(), peak = 0, impulse = 0, open = 0;
            // what reaches the least hidden part of it: feet, middle, eyes
            for (double y : new double[]{b.getY() + .1, b.getY(.5), b.getEyeY()}) {
                double p = blast.wave.peakAt(bx, y, bz);
                if (p <= peak) continue;
                peak = p;
                impulse = blast.wave.impulseAt(bx, y, bz);
                open = blast.wave.shareAt(bx, y, bz);
            }
            if (peak <= 0) continue;
            boolean alive = b instanceof LivingEntity;
            double share = Harm.share(peak, impulse, b.getBbWidth(), .25 + .5 * level.random.nextDouble());
            double near = 1 - Math.min(1, b.position().distanceTo(at) / (2 * power));
            // past death the game's own amount, for those who have more health than a player
            double game = near > 0 ? (near * near + near) * 7 * power + 1 : 0, hurt = !alive ? game * open : share < 1 ? HEALTH * share : Math.max(HEALTH, game);
            hurt(a, b, hurt);
            double v = Harm.push(peak, impulse, b.getBbWidth()) / 20 * a.push(b) * (1 - firm(b));
            if (v < .01) continue;
            Vec3 way = b.getBoundingBox().getCenter().subtract(at);
            way = new Vec3(way.x, Math.max(way.y, 0) + .4 * Math.sqrt(way.x * way.x + way.z * way.z), way.z);
            if (way.lengthSqr() < 1e-6) way = new Vec3(0, 1, 0);
            push(level, x, b, way.normalize().scale(v));
        }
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
            if (!b.isInWater() || b.ignoreExplosion(x)) continue;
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
