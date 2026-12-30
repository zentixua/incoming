package ua.zentix.incoming.gametest.mixin;

import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Round every platform the game half makes some hundreds of chunks of its flat world, and writes each to the disk when the test is over: a quarter of the
 * server's time. Nothing has touched one that never was whole, and the generator makes the same again. (Whole ones: {@code GameTestSelection}.)
 */
@Mixin(ChunkMap.class)
abstract class ChunkMapMixin {
    @Shadow @Final ServerLevel level;

    @Inject(method = "save", at = @At("HEAD"), cancellable = true)
    private void incoming$halfMadeIsMadeAgain(ChunkAccess chunk, CallbackInfoReturnable<Boolean> cir) {
        if (chunk instanceof ProtoChunk && !(chunk instanceof ImposterProtoChunk) && level.getServer() instanceof GameTestServer
                && level.getChunkSource().getGenerator() instanceof FlatLevelSource) cir.setReturnValue(false);
    }
}
