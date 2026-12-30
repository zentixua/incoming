package ua.zentix.incoming.rig.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import ua.zentix.incoming.rig.SaveWatch;

/** Players in a save ({@link SaveWatch}). */
@Mixin(PlayerList.class)
abstract class SavePlayersMixin {
    @WrapMethod(method = "saveAll")
    private void incoming$save(Operation<Void> save) {
        long t = System.nanoTime();
        save.call();
        SaveWatch.part("players", t);
    }
}
