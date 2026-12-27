package ua.zentix.blast.run;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.util.ObfuscationReflectionHelper;

/** What the author of an explosion has ruled for it, which our laws keep: who is hurt and how, what is spared, what is no harder than sand to it. The game keeps it to itself. */
final class Author {
    private static final Field CALCULATOR = field("damageCalculator"), SOURCE = field("damageSource"), FIRE = field("fire");
    /** Whose damage is not the game's own. */
    private static final ClassValue<Boolean> HURTS = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> c) {
            try {
                return c.getMethod("getEntityDamageAmount", Explosion.class, Entity.class).getDeclaringClass() != ExplosionDamageCalculator.class;
            } catch (NoSuchMethodException | LinkageError e) {
                return true;
            }
        }
    };

    final Explosion x;
    final DamageSource source;
    private final ExplosionDamageCalculator rules;
    private final BiPredicate<Explosion, Entity> spared;

    Author(Explosion x) {
        this(x, (e, b) -> false);
    }

    /** @param spared whom it neither hurts nor pushes, where the author says so by code of its own */
    Author(Explosion x, BiPredicate<Explosion, Entity> spared) {
        this.spared = spared;
        this.x = x;
        source = source(x);
        rules = (ExplosionDamageCalculator) get(CALCULATOR, x);
    }

    private static Field field(String name) {
        return ObfuscationReflectionHelper.findField(Explosion.class, name);
    }

    private static Object get(Field f, Explosion x) {
        try {
            return f.get(x);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    static DamageSource source(Explosion x) {
        return (DamageSource) get(SOURCE, x);
    }

    static boolean lights(Explosion x) {
        return (boolean) get(FIRE, x);
    }

    boolean spares(Entity body) {
        return body.ignoreExplosion(x) || spared.test(x, body);
    }

    /** What our law takes from the body's health, or what the author has set instead. */
    float hurt(Entity body, double ours) {
        if (!rules.shouldDamageEntity(x, body)) return 0;
        return HURTS.get(rules.getClass()) ? rules.getEntityDamageAmount(x, body) : (float) ours;
    }

    double push(Entity body) {
        return rules.getKnockbackMultiplier(body);
    }

    /** A cart with TNT leaves its rails, a charge that came through a portal the portal. */
    void spare(ServerLevel level, List<BlockPos> blocks) {
        blocks.removeIf(p -> !rules.shouldBlockExplode(x, level, p, level.getBlockState(p), x.radius()));
    }

    /** Of the game's own list, blocks that are weaker to this explosion than to others: a blue skull goes through obsidian. They go whatever our law says. */
    List<BlockPos> weak(ServerLevel level, List<BlockPos> blocks) {
        List<BlockPos> out = new ArrayList<>();
        for (BlockPos p : blocks) {
            BlockState s = level.getBlockState(p);
            if (s.isAir()) continue;
            var f = s.getFluidState();
            float all = Math.max(s.getExplosionResistance(level, p, x), f.getExplosionResistance(level, p, x));
            if (rules.getBlockExplosionResistance(x, level, p, s, f).orElse(all) < all) out.add(p);
        }
        return out;
    }
}
