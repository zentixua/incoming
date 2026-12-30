package ua.zentix.incoming.rig.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import org.spongepowered.asm.mixin.Mixin;
import ua.zentix.incoming.rig.SaveWatch;

/** Entities in a save ({@link SaveWatch}). */
@Mixin(PersistentEntitySectionManager.class)
abstract class SaveEntitiesMixin {
    @WrapMethod(method = "autoSave")
    private void incoming$save(Operation<Void> save) {
        long t = System.nanoTime();
        save.call();
        SaveWatch.part("entities", t);
    }
}
