package ua.zentix.world.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.EntityStorage;
import net.minecraft.world.level.chunk.storage.SimpleRegionStorage;
import net.minecraft.world.level.entity.ChunkEntities;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.world.Lies;

/** The game has no event for the entities of a chunk as they are saved and read. Without it what a broken block dropped would be lost by a cut of the power, or had twice. */
@Mixin(EntityStorage.class)
abstract class EntityStorageMixin implements Lies.Holder {
    @Shadow
    @Final
    private SimpleRegionStorage simpleRegionStorage;
    @Shadow
    @Final
    private LongSet emptyChunks;
    @Unique
    private volatile @Nullable Lies zentix$lies;

    @Override
    public void zentix$lies(@Nullable Lies by) {
        zentix$lies = by;
    }

    @Override
    public boolean zentix$unread(long chunk) {
        return emptyChunks.contains(chunk);
    }

    /** The game writes nothing for an empty chunk, and a mark needs something to stand on. */
    @Inject(method = "storeEntities", at = @At("HEAD"), cancellable = true)
    private void zentix$empty(ChunkEntities<Entity> of, CallbackInfo c) {
        Lies l = zentix$lies;
        if (l == null || !of.isEmpty()) return;
        if (!l.concerns(of.getPos())) {
            if (!emptyChunks.contains(of.getPos().toLong())) l.unmarked(of.getPos());
            return;
        }
        CompoundTag none = NbtUtils.addCurrentDataVersion(new CompoundTag());
        none.put("Entities", new ListTag());
        none.put("Position", new IntArrayTag(new int[]{of.getPos().x, of.getPos().z}));
        l.saving(of.getPos(), none);
        simpleRegionStorage.write(of.getPos(), none);
        emptyChunks.add(of.getPos().toLong());
        c.cancel();
    }

    @ModifyArg(method = "storeEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/storage/SimpleRegionStorage;write(Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/nbt/CompoundTag;)Ljava/util/concurrent/CompletableFuture;", ordinal = 1), index = 1)
    private CompoundTag zentix$saving(ChunkPos at, CompoundTag things) {
        Lies l = zentix$lies;
        if (l != null) l.saving(at, things);
        return things;
    }

    @ModifyExpressionValue(method = "loadEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/storage/SimpleRegionStorage;read(Lnet/minecraft/world/level/ChunkPos;)Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<Optional<CompoundTag>> zentix$read(CompletableFuture<Optional<CompoundTag>> read, ChunkPos at) {
        Lies l = zentix$lies;
        return l == null ? read : read.thenApply(tag -> {
            l.read(at, tag.orElse(null));
            return tag;
        });
    }
}
