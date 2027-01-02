package ua.zentix.world.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ChunkMap;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import ua.zentix.world.Keeper;

/** The game's event of a chunk that was read comes when its blocks are made already. Without it a chunk older than the event that changed it would stay so after a cut of the power. */
@Mixin(ChunkMap.class)
abstract class ChunkMapMixin implements Keeper.Holder {
    @Unique
    private volatile @Nullable Keeper zentix$keeper;

    @Override
    public void zentix$keep(@Nullable Keeper by) {
        zentix$keeper = by;
    }

    @ModifyReturnValue(method = "upgradeChunkTag(Lnet/minecraft/nbt/CompoundTag;)Lnet/minecraft/nbt/CompoundTag;", at = @At("RETURN"))
    private CompoundTag zentix$read(CompoundTag chunk) {
        Keeper k = zentix$keeper;
        return k == null ? chunk : k.read(chunk);
    }
}
