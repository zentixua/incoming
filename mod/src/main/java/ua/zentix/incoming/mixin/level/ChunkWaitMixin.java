package ua.zentix.incoming.mixin.level;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import ua.zentix.incoming.work.GiveWay;

import java.util.function.BooleanSupplier;

/** The place where the server's thread waits for a chunk: what we ordered gives way meanwhile ({@link GiveWay}). No event covers it. */
@Mixin(ServerChunkCache.class)
public abstract class ChunkWaitMixin {
    @Shadow
    @Final
    ServerLevel level;

    @WrapOperation(method = "getChunk(IILnet/minecraft/world/level/chunk/status/ChunkStatus;Z)Lnet/minecraft/world/level/chunk/ChunkAccess;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerChunkCache$MainThreadExecutor;managedBlock(Ljava/util/function/BooleanSupplier;)V"))
    private void incoming$giveWay(@Coerce Object executor, BooleanSupplier done, Operation<Void> wait, int x, int z, ChunkStatus status, boolean load) {
        if (done.getAsBoolean()) wait.call(executor, done);
        else GiveWay.around(level, ChunkPos.asLong(x, z), () -> wait.call(executor, done));
    }
}
