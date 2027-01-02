package ua.zentix.explosions;

import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Explosion;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.CleanAir;
import ua.zentix.base.api.Consequences;
import ua.zentix.base.api.Heat;
import ua.zentix.blast.run.Takeover;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.fire.Fires;
import ua.zentix.world.WorldLaws;

/** Every ordinary explosion of the world, the game's and other mods', goes by the laws of the explosions library, but those a tag leaves to their author. */
@Mod(WorldExplosions.ID)
public final class WorldExplosions {
    public static final String ID = "zentix_explosions";
    /** Whose the explosions are: saved with what follows from them. */
    public static final ResourceLocation ORIGIN = id("world");
    /** Exceptions: what explodes, or whose death it is, for an explosion of a block. */
    public static final TagKey<EntityType<?>> KEPT = TagKey.create(Registries.ENTITY_TYPE, id("keeps_its_explosion"));
    public static final TagKey<DamageType> KEPT_DAMAGE = TagKey.create(Registries.DAMAGE_TYPE, id("keeps_its_explosion"));

    public WorldExplosions() {
        // the mod that takes the world's fire over takes that of explosions too; without it they light what they light in the game
        boolean fires = ModList.get().isLoaded("zentix_fires");
        Consequences.register(ORIGIN, new Consequences() {
            @Override
            public void heat(ServerLevel level, Heat heat, Cause cause) {
                if (fires) Fires.heat(level, heat, cause);
            }

            @Override
            public void weakened(ServerLevel level, BlockPos at, float left, Cause cause) {
                Destruction.weakened(level, at, left, cause);
            }

            // a wall that already burns, whoever lit it, burns on where it lands
            @Override
            public void moved(ServerLevel level, BlockPos from, @Nullable BlockPos to, int piece, Cause cause) {
                Fires.moved(level, from, to, piece, cause);
            }
        });
        CleanAir.command();
        WorldLaws.command();
        Fires.command();
        new Takeover(ORIGIN, WorldExplosions::ours, PointBlank::spares).register(NeoForge.EVENT_BUS);
    }

    /**
     * Left to their authors by class, for a tag cannot tell them from a charge: the same entity and the same death. Not charges at all: a shot that strikes, a
     * stone that shatters, a shell that lets out its smoke or liquid, a trail of powder that burns on. And charges that tell of themselves too late or in part:
     * they break blocks of their own beside the list all others see, so the place would go twice.
     */
    private static final Set<String> KEPT_CLASSES = Set.of(
            "rbasamoyai.createbigcannons.munitions.ImpactExplosion",
            "rbasamoyai.createbigcannons.munitions.big_cannon.mortar_stone.MortarStoneExplosion",
            "rbasamoyai.createbigcannons.munitions.big_cannon.smoke_shell.SmokeExplosion",
            "rbasamoyai.createbigcannons.munitions.big_cannon.fluid_shell.FluidExplosion",
            "net.mehvahdjukaar.supplementaries.common.misc.explosion.CannonBallExplosion",
            "net.mehvahdjukaar.supplementaries.common.misc.explosion.GunpowderExplosion",
            "com.atsuishio.superbwarfare.tools.CustomExplosion",
            "blusunrize.immersiveengineering.common.util.DirectionalMiningExplosion");

    static boolean ours(Explosion x) {
        if (KEPT_CLASSES.contains(x.getClass().getName()) || x instanceof Barred b && b.zentix_explosions$barred()) return false;
        Entity by = x.getDirectSourceEntity();
        DamageSource death = Takeover.source(x);
        return (by == null || !by.getType().is(KEPT)) && (death == null || !death.is(KEPT_DAMAGE));
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ID, path);
    }
}
