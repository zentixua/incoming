package ua.zentix.incoming.rig.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import ua.zentix.incoming.rig.SaveWatch;

/** A whole save ({@link SaveWatch}). */
@Mixin(MinecraftServer.class)
abstract class SaveServerMixin {
    @WrapMethod(method = "saveEverything")
    private boolean incoming$save(boolean quiet, boolean flush, boolean force, Operation<Boolean> save) {
        boolean[] done = new boolean[1];
        SaveWatch.around(() -> done[0] = save.call(quiet, flush, force));
        return done[0];
    }
}
