package ua.zentix.incoming.rig.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import ua.zentix.incoming.rig.SyncWait;

import java.util.function.BooleanSupplier;

/** The one place where the server thread waits for a chunk, Lithium's own beside it ({@link SyncWait}). */
@Mixin(value = ServerChunkCache.class, priority = 1500)
abstract class ServerChunkCacheMixin {
    @Shadow
    @Final
    ServerLevel level;

    @WrapOperation(method = {"getChunk(IILnet/minecraft/world/level/chunk/status/ChunkStatus;Z)Lnet/minecraft/world/level/chunk/ChunkAccess;",
            "getChunkBlocking(IILnet/minecraft/world/level/chunk/status/ChunkStatus;Z)Lnet/minecraft/world/level/chunk/ChunkAccess;"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerChunkCache$MainThreadExecutor;managedBlock(Ljava/util/function/BooleanSupplier;)V"))
    private void incoming$waits(@Coerce Object executor, BooleanSupplier done, Operation<Void> wait, int x, int z, ChunkStatus status, boolean load) {
        if (done.getAsBoolean()) wait.call(executor, done);
        else SyncWait.around(level, x, z, () -> wait.call(executor, done));
    }
}
