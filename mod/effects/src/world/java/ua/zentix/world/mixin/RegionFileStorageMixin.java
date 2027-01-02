package ua.zentix.world.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFileStorage;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.world.Keeper;

/** The game tells of a chunk that is made ready for saving, and of none that goes to the disk, a moment later on another thread. Without it a cut of the power can leave a chunk newer than the log that explains it. */
@Mixin(RegionFileStorage.class)
abstract class RegionFileStorageMixin implements Keeper.Holder {
    @Unique
    private volatile @Nullable Keeper zentix$keeper;

    @Override
    public void zentix$keep(@Nullable Keeper by) {
        zentix$keeper = by;
    }

    @Inject(method = "write", at = @At("HEAD"))
    private void zentix$writing(ChunkPos at, @Nullable CompoundTag chunk, CallbackInfo c) {
        Keeper k = zentix$keeper;
        if (k != null && chunk != null) k.writing(at, chunk);
    }

    @Inject(method = "write", at = @At("TAIL"))
    private void zentix$written(ChunkPos at, @Nullable CompoundTag chunk, CallbackInfo c) {
        Keeper k = zentix$keeper;
        if (k != null && chunk != null) k.written(at, chunk);
    }
}
