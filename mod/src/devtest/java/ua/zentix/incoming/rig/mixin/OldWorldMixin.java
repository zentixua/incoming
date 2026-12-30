package ua.zentix.incoming.rig.mixin;

import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.zentix.incoming.Incoming;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/** Who asks Flywheel about a world it has let go: the answer puts that world back into its table for good ({@code OLD WORLD} in the log). */
@Pseudo
@Mixin(targets = "dev.engine_room.flywheel.lib.util.LevelAttached", remap = false)
abstract class OldWorldMixin {
    @Unique
    private static final Set<LevelAccessor> incoming$gone = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    /** Worlds this table was asked for after they went: each is told of once. */
    @Unique
    private final Set<LevelAccessor> incoming$told = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    @Inject(method = "invalidateLevel", at = @At("HEAD"))
    private static void incoming$goes(LevelAccessor level, CallbackInfo ci) {
        incoming$gone.add(level);
    }

    @Inject(method = "get", at = @At("HEAD"))
    private void incoming$asked(LevelAccessor level, CallbackInfoReturnable<Object> ci) {
        if (incoming$gone.contains(level) && incoming$told.add(level)) Incoming.LOG.warn("OLD WORLD asked for again: {}", level, new Throwable());
    }
}
