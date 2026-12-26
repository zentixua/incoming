package ua.zentix.incoming.mixin.level;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import ua.zentix.incoming.work.WorkScheduler;

/**
 * While our strikes and waves have work to do, vanilla saves at most one changed chunk of a world a tick instead of up to twenty.
 * <p>
 * Why it is ours: vanilla saves changed chunks with all the time left in the tick, and the entities of the world, the listeners after it and our own
 * queues come behind. A few chunks a tick cost nothing; a nuclear wave changes hundreds a second in view, each takes milliseconds to write down, so
 * every tick of the first seconds was filled to its end by saving and ran 5-30 ms over with the rest (laptop, city, 26.12.2026: 27 of the first 60 ticks).
 * Nothing is lost: a changed chunk waits its turn, and unloading, the five-minute save, pause and exit save as ever.
 * <p>
 * No event covers the order or the pace of this pass. Remove when vanilla leaves time for the rest of the tick.
 */
@Mixin(ChunkMap.class)
public abstract class AutosavePaceMixin {
    @Shadow
    @Final
    ServerLevel level;

    /** The server tick of the last chunk saved here. */
    @Unique
    private int incoming$savedAt = -1;

    @WrapOperation(method = "processUnloads",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ChunkMap;saveChunkIfNeeded(Lnet/minecraft/server/level/ChunkHolder;)Z"))
    private boolean incoming$oneATick(ChunkMap map, ChunkHolder holder, Operation<Boolean> save) {
        int tick = level.getServer().getTickCount();
        if (tick == incoming$savedAt && WorkScheduler.strikesWork(level.getServer())) return false;
        boolean saved = save.call(map, holder);
        if (saved) incoming$savedAt = tick;
        return saved;
    }
}
