package ua.zentix.incoming.mixin.level;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import ua.zentix.incoming.nuclear.world.NuclearWorld;
import ua.zentix.incoming.registry.ModAttachments;
import ua.zentix.incoming.work.WorkScheduler;

/**
 * While our strikes and waves have work to do, vanilla saves changed chunks only until the part of the tick that is theirs begins
 * ({@code performance.work_ms_per_tick} before its end), and one chunk a tick in any case.
 * <p>
 * Why it is ours: vanilla saves changed chunks, up to twenty a tick, with all the time left in it, and the entities of the world, the listeners after it
 * and our own queues come behind. A nuclear wave changes hundreds a second in view, each takes milliseconds to write down, so every tick of the first
 * seconds was filled to its end by saving and ran 5-30 ms over with the rest (laptop, city, 26.12.2026: 27 of the first 60 ticks). By time and not by
 * number: what is still unsaved at the five-minute save is written in one tick. Unloading, pause and exit save as ever.
 * <p>
 * A chunk whose ruins come within seconds waits for them: the flash burns a whole view in the first ticks, and written down then as well each was written twice, the first
 * time in the very second of the burst, 170-200 MB of garbage for a town ({@code ScarQueue.savedWithRuins}).
 * <p>
 * No event covers the order or the pace of this pass. Remove when vanilla leaves time for the rest of the tick.
 */
@Mixin(ChunkMap.class)
public abstract class AutosavePaceMixin {
    @Shadow
    @Final
    ServerLevel level;

    /** Server ticks: of the last chunk saved here, and of the last pass that has had its part. */
    @Unique
    private int incoming$savedAt = -1, incoming$fullAt = -1;

    @WrapOperation(method = "processUnloads",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ChunkMap;saveChunkIfNeeded(Lnet/minecraft/server/level/ChunkHolder;)Z"))
    private boolean incoming$leaveTime(ChunkMap map, ChunkHolder holder, Operation<Boolean> save) {
        MinecraftServer server = level.getServer();
        int tick = server.getTickCount();
        if (tick == incoming$fullAt) return false;
        if (tick == incoming$savedAt && WorkScheduler.savingIsOver(server)) {
            incoming$fullAt = tick;
            return false;
        }
        if (level.hasData(ModAttachments.NUCLEAR_WORLD) && NuclearWorld.get(level).savedWithRuins(level, holder.getPos().toLong())) return false;
        boolean saved = save.call(map, holder);
        if (saved) incoming$savedAt = tick;
        return saved;
    }
}
