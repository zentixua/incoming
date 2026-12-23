package ua.zentix.blast.run;

import java.lang.reflect.Field;
import java.util.Collection;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import ua.zentix.blast.law.Blast;
import ua.zentix.blast.law.Harm;
import ua.zentix.blast.law.Water;
import ua.zentix.destruction.law.Cells;

/** Living bodies in a wave. Hurt through the game's own {@code hurt}: armour, enchantments, shields and difficulty keep their part. */
final class Bodies {
    /** Health of the body the law speaks of, a player's: a boss loses as much of its own as a player would, not a share of it. */
    private static final double HEALTH = 20;

    /** The author's own cause of the damage; the game keeps it to itself. */
    private static final Field SOURCE = ObfuscationReflectionHelper.findField(Explosion.class, "damageSource");

    private Bodies() {}

    private static DamageSource source(Explosion x) {
        try {
            return (DamageSource) SOURCE.get(x);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    /** @param power of the game's explosion that is as strong */
    static void harm(ServerLevel level, Explosion x, Vec3 at, double power, Blast blast, Collection<LivingEntity> bodies) {
        for (LivingEntity b : bodies) {
            if (b.isRemoved() || b.level() != level || b.ignoreExplosion(x)) continue;
            double bx = b.getX(), bz = b.getZ(), peak = 0, impulse = 0;
            // what reaches the least hidden part of it: feet, middle, eyes
            for (double y : new double[]{b.getY() + .1, b.getY(.5), b.getEyeY()}) {
                double p = blast.wave.peakAt(bx, y, bz);
                if (p <= peak) continue;
                peak = p;
                impulse = blast.wave.impulseAt(bx, y, bz);
            }
            if (peak <= 0) continue;
            double share = Harm.share(peak, impulse, b.getBbWidth(), .25 + .5 * level.random.nextDouble());
            double near = 1 - Math.min(1, b.position().distanceTo(at) / (2 * power));
            // past death the game's own amount, for those who have more health than a player
            double hurt = share < 1 ? HEALTH * share : Math.max(HEALTH, (near * near + near) * 7 * power + 1);
            if (hurt >= .5) b.hurt(source(x), (float) hurt);
            double v = Harm.push(peak, impulse, b.getBbWidth()) / 20 * (1 - b.getAttributeValue(Attributes.EXPLOSION_KNOCKBACK_RESISTANCE));
            if (v < .01) continue;
            Vec3 way = b.getBoundingBox().getCenter().subtract(at);
            way = new Vec3(way.x, Math.max(way.y, 0) + .4 * Math.sqrt(way.x * way.x + way.z * way.z), way.z);
            if (way.lengthSqr() < 1e-6) way = new Vec3(0, 1, 0);
            b.setDeltaMovement(b.getDeltaMovement().add(way.normalize().scale(v)));
            b.hurtMarked = true;
            b.onExplosionHit(x.getDirectSourceEntity());
        }
    }

    /** Those who swim in the water a charge went off in. */
    static void swimmers(ServerLevel level, Explosion x, Cells cells, double kg) {
        Vec3 at = x.center();
        double[] hit = new double[2];
        for (LivingEntity b : level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(at, 2 * Water.FURTHEST, 2 * Water.FURTHEST, 2 * Water.FURTHEST), LivingEntity::isInWater)) {
            if (b.ignoreExplosion(x)) continue;
            AABB box = b.getBoundingBox();
            double y = b.getY(Math.min(.5, .5 * b.getFluidTypeHeight(b.getMaxHeightFluidType()) / Math.max(.1, b.getBbHeight())));
            Water.hit(cells, at.x, at.y, at.z, kg, b.getX(), y, b.getZ(), box.getXsize() * box.getYsize() * box.getZsize(), .25 + .5 * level.random.nextDouble(), hit);
            if (hit[0] * HEALTH >= .5) b.hurt(source(x), (float) (HEALTH * hit[0]));
            double v = hit[1] / 20 * (1 - b.getAttributeValue(Attributes.EXPLOSION_KNOCKBACK_RESISTANCE));
            if (v < .01) continue;
            b.setDeltaMovement(b.getDeltaMovement().add(new Vec3(b.getX() - at.x, y - at.y, b.getZ() - at.z).normalize().scale(v)));
            b.hurtMarked = true;
        }
    }
}
