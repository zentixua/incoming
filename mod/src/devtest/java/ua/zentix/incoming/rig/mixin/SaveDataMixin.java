package ua.zentix.incoming.rig.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.level.saveddata.SavedData;
import org.spongepowered.asm.mixin.Mixin;
import ua.zentix.incoming.rig.SaveWatch;

import java.io.File;

/** One piece of saved data in a save ({@link SaveWatch}). */
@Mixin(SavedData.class)
abstract class SaveDataMixin {
    @WrapMethod(method = "save(Ljava/io/File;Lnet/minecraft/core/HolderLookup$Provider;)V")
    private void incoming$save(File file, HolderLookup.Provider registries, Operation<Void> save) {
        long t = System.nanoTime();
        save.call(file, registries);
        SaveWatch.data((SavedData) (Object) this, t);
    }
}
