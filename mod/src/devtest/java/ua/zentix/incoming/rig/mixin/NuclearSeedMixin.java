package ua.zentix.incoming.rig.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.util.RandomSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import ua.zentix.incoming.nuclear.NuclearWarhead;

/** Client scenarios (the server in the same game): a detonation's seed comes from its number, not from the world's chance, so frames of its cloud compare across runs. */
@Mixin(value = NuclearWarhead.class, remap = false)
abstract class NuclearSeedMixin {
    @Unique
    private static final long incoming$SEED = 0x5CE7A510L;
    /** The detonation being made (server thread). */
    @Unique
    private static int incoming$id;

    @ModifyExpressionValue(method = "detonate*", at = @At(value = "INVOKE", target = "Lua/zentix/incoming/nuclear/NuclearEvents;nextId()I"))
    private static int incoming$number(int id) {
        return incoming$id = id;
    }

    @ModifyExpressionValue(method = "detonate*", at = @At(value = "FIELD", target = "Lnet/minecraft/server/level/ServerLevel;random:Lnet/minecraft/util/RandomSource;"))
    private static RandomSource incoming$seeded(RandomSource random) {
        return RandomSource.create(incoming$SEED + incoming$id);
    }
}
