package ua.zentix.fire.inside;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.entity.projectile.windcharge.AbstractWindCharge;
import net.minecraft.world.entity.projectile.windcharge.BreezeWindCharge;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingBreatheEvent;
import net.neoforged.neoforge.event.entity.living.LivingDrownEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import ua.zentix.base.Base;

/** What fire does to those who live, and water to fire. */
public final class Harm {
    /** Choked by smoke. */
    public static final ResourceKey<DamageType> SMOKE = ResourceKey.create(Registries.DAMAGE_TYPE, Base.id("smoke"));
    /** How much faster than under water the air goes: about four seconds to the first harm (game number). */
    private static final int FASTER = 4;

    private Harm() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(Harm::breathe);
        NeoForge.EVENT_BUS.addListener(Harm::choke);
        NeoForge.EVENT_BUS.addListener(Harm::burn);
        NeoForge.EVENT_BUS.addListener((BlockEvent.NeighborNotifyEvent e) -> {
            if (!(e.getLevel() instanceof ServerLevel l) || Field.there(l) == null) return;
            Field.of(l).another(e.getPos(), e.getState());
            if (e.getState().getFluidState().is(FluidTags.WATER)) Field.of(l).douse(e.getPos(), 1, 1);
        });
        NeoForge.EVENT_BUS.addListener((ProjectileImpactEvent e) -> {
            if (!(e.getProjectile().level() instanceof ServerLevel l) || Field.there(l) == null) return;
            BlockPos at = BlockPos.containing(e.getRayTraceResult().getLocation());
            // it blows out candles in the game; the breeze's reaches further, as its push does
            if (e.getProjectile() instanceof AbstractWindCharge w) Field.of(l).puff(at, w instanceof BreezeWindCharge ? 3 : 2);
            if (!(e.getProjectile() instanceof ThrownPotion p)) return;
            // as in the game: what puts its fire out is water, splashed or lingering
            if (p.getItem().getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).is(Potions.WATER)) Field.of(l).douse(at, 3, 1);
        });
    }

    private static boolean smoke(LivingEntity who) {
        if (!(who.level() instanceof ServerLevel l)) return false;
        Field f = Field.there(l);
        return f != null && f.smoke(BlockPos.containing(who.getEyePosition())) > .15;
    }

    /** Smoke hangs under the ceiling: a head in it finds no air, one who crouches does. */
    private static void breathe(LivingBreatheEvent e) {
        LivingEntity who = e.getEntity();
        // those who need no air under water need none here
        if (!e.canBreathe() || who.fireImmune() || who.getType().is(EntityTypeTags.CAN_BREATHE_UNDER_WATER) || MobEffectUtil.hasWaterBreathing(who) || who instanceof Player p && p.getAbilities().invulnerable || !smoke(who)) return;
        e.setCanBreathe(false);
        e.setConsumeAirAmount(who.getAirSupply() > 0 ? FASTER : 1);
    }

    private static void choke(LivingDrownEvent e) {
        LivingEntity who = e.getEntity();
        if (!e.isDrowning() || who.isEyeInFluidType(NeoForgeMod.WATER_TYPE.value()) || !smoke(who)) return;
        e.setCanceled(true);
        who.setAirSupply(0);
        who.hurt(new DamageSource(who.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(SMOKE)), 2);
    }

    /** Flames catch those who touch them. */
    private static void burn(EntityTickEvent.Post e) {
        if (!(e.getEntity() instanceof LivingEntity who) || !(who.level() instanceof ServerLevel l) || (who.tickCount + who.getId()) % 10 != 0) return;
        Field f = Field.there(l);
        if (f == null || !f.lives() || who.fireImmune() || who.isInWaterRainOrBubble()) return;
        var box = who.getBoundingBox().inflate(.3);
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(new Vec3(box.minX, box.minY, box.minZ)), BlockPos.containing(new Vec3(box.maxX, box.maxY, box.maxZ)))) {
            if (!f.burns(p)) continue;
            who.igniteForSeconds(4);
            who.hurt(who.damageSources().inFire(), 1);
            return;
        }
    }
}
