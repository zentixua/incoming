package ua.zentix.incoming.mixin.level;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import java.util.function.BooleanSupplier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.incoming.registry.ModAttachments;
import ua.zentix.incoming.work.WorkScheduler;

/**
 * While our strikes and waves have work to do, vanilla saves changed chunks only until the part of the tick that is theirs begins
 * ({@code performance.work_ms_per_tick} before its end). One chunk a tick it saves in any case in a world that has seen an order of ours since it was loaded, on a server that runs behind too.
 * <p>
 * Why it is ours: vanilla saves changed chunks, up to twenty a tick, with all the time left in it, and the entities of the world, the listeners after it
 * and our own queues come behind. A nuclear wave changes hundreds a second in view, each takes milliseconds to write down, so every tick of the first
 * seconds was filled to its end by saving and ran 5-30 ms over with the rest (laptop, city, 26.12.2026: 27 of the first 60 ticks). By time and not by
 * number: what is still unsaved at the five-minute save is written in one tick. Unloading, pause and exit save as ever.
 * <p>
 * Why one in any case: a server that is late gives this pass no time at all, for minutes on end, and a raid leaves seven times as many chunks changed as a quiet town
 * (1500 to 220, {@code server_bench.py raid100}). The five-minute save then wrote all of them in one tick, 767 ms in a play.
 * <p>
 * No event covers the order or the pace of this pass. Remove when vanilla leaves time for the rest of the tick.
 */
@Mixin(ChunkMap.class)
public abstract class AutosavePaceMixin {
    @Shadow
    @Final
    ServerLevel level;

    @Shadow
    private volatile Long2ObjectLinkedOpenHashMap<ChunkHolder> visibleChunkMap;

    @Shadow
    private boolean saveChunkIfNeeded(ChunkHolder holder) {
        throw new AssertionError();
    }

    /** Server tick in which this pass has had its part. */
    @Unique
    private int incoming$fullAt = -1;

    /** Server tick in which it has saved one. */
    @Unique
    private int incoming$savedAt = -1;

    /** Places of the chunks there were when this round over all of them began, each to have its turn, and how many have had it. Places alone: a round may rest for an hour, and the chunks would stay in memory. */
    @Unique
    private long[] incoming$round = {};
    @Unique
    private int incoming$turn;

    /**
     * The one in any case, where the pass itself had no time. In turn: the pass begins with the same chunks every time, and those that change all the while (crops, machines, fires) would be saved over and over
     * while the rest waits.
     */
    @Inject(method = "processUnloads", at = @At("TAIL"))
    private void incoming$oneAnyway(BooleanSupplier time, CallbackInfo ci) {
        int tick = level.getServer().getTickCount();
        // with time left the pass has looked at all of them
        if (incoming$savedAt == tick || time.getAsBoolean() || !level.hasData(ModAttachments.STRIKE_WORLD)) return;
        for (int left = visibleChunkMap.size(); left > 0; left--) {
            if (incoming$turn == incoming$round.length) {
                incoming$round = visibleChunkMap.keySet().toLongArray();
                incoming$turn = 0;
            }
            // one that has left since is saved as it goes
            ChunkHolder next = visibleChunkMap.get(incoming$round[incoming$turn++]);
            if (next == null || !saveChunkIfNeeded(next)) continue;
            incoming$savedAt = tick;
            return;
        }
    }

    @WrapOperation(method = "processUnloads",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ChunkMap;saveChunkIfNeeded(Lnet/minecraft/server/level/ChunkHolder;)Z"))
    private boolean incoming$leaveTime(ChunkMap map, ChunkHolder holder, Operation<Boolean> save) {
        MinecraftServer server = level.getServer();
        if (server.getTickCount() == incoming$fullAt) return false;
        boolean saved = save.call(map, holder);
        if (saved) incoming$savedAt = server.getTickCount();
        // asked after a save alone: that is what takes the time, and the pass looks at every loaded chunk, thousands a tick
        if (saved && WorkScheduler.savingIsOver(server)) incoming$fullAt = server.getTickCount();
        return saved;
    }
}
