package ua.zentix.incoming.mixin.level;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import java.util.function.BooleanSupplier;
import net.minecraft.Util;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ua.zentix.incoming.work.WorkScheduler;

/**
 * On a server that has seen an order of ours, vanilla saves and unloads chunks only until the part of the tick that is the strikes' begins ({@code performance.work_ms_per_tick} before its end), with a strike at
 * work or without; chunks that leave have 2 ms in any case. One changed chunk a tick it saves in any case, on a server that runs behind too.
 * <p>
 * Why it is ours: vanilla writes down chunks that changed or leave with all the time left in the tick, and the entities of the world, the listeners after it
 * and our own queues come behind. A strike changes hundreds of chunks and loads hundreds that leave again, each takes milliseconds to write down, so tick after tick for a minute after it was filled to its end and
 * ran over with the rest: the longest ticks of every scene, 50 to 65 ms ({@code client_bench.sh}, 2.1.2027). A chunk that leaves while its neighbours are still being made is asked again and again until the time is out,
 * and then no time is left to make them. By time and not by number: what is still unsaved at the five-minute save is written in one tick. Pause, exit, {@code /save-all} and {@code /tick sprint} save as ever.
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

    /** Time for chunks that leave in any tick vanilla has time in, ns, one or two of them: the worlds tick in turn, and behind a long first one the others would never have any. They are in no save but the one
     *  they leave by. */
    @Unique
    private static final long incoming$LEAVING = 2_000_000;

    /** In the tick's own pass: the last chunk was only looked at, nothing took time; the saving's time was out when the clock was last read; so the pass over the chunks ends. */
    @Unique
    private boolean incoming$looked, incoming$over, incoming$done;

    /** Server tick in which the pass has saved one, and in which one had its turn. */
    @Unique
    private int incoming$savedAt = -1, incoming$turnAt = -1;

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
        // with time left the pass has looked at all of them; one that its time cut short began with the same as ever, whatever it saved
        if (incoming$turnAt == tick || !incoming$over && (incoming$savedAt == tick || time.getAsBoolean()) || !WorkScheduler.strikesSeen(level.getServer())) return;
        for (int left = visibleChunkMap.size(); left > 0; left--) {
            if (incoming$turn == incoming$round.length) {
                incoming$round = visibleChunkMap.keySet().toLongArray();
                incoming$turn = 0;
            }
            // one that has left since is saved as it goes
            ChunkHolder next = visibleChunkMap.get(incoming$round[incoming$turn++]);
            if (next == null || !saveChunkIfNeeded(next)) continue;
            incoming$turnAt = tick;
            return;
        }
    }

    /**
     * The tick alone asks here: what saves everything asks the pass itself. The clock is read where something was done since it was last read: the pass looks at every loaded chunk, thousands a tick, and the clock
     * asked for each was .4 ms of every tick.
     */
    @ModifyVariable(method = "tick(Ljava/util/function/BooleanSupplier;)V", at = @At("HEAD"), argsOnly = true)
    private BooleanSupplier incoming$leaveTime(BooleanSupplier time) {
        incoming$looked = incoming$over = incoming$done = false;
        long end = WorkScheduler.savingEnds(level.getServer());
        if (end == Long.MAX_VALUE) return time;
        long leaving = Math.max(end, Util.getNanos() + incoming$LEAVING);
        return () -> {
            if (incoming$done) return false;
            if (incoming$looked) {
                incoming$looked = false;
                return true;
            }
            long now = Util.getNanos();
            incoming$over = now >= end;
            return now < leaving && time.getAsBoolean();
        };
    }

    @Inject(method = "tick(Ljava/util/function/BooleanSupplier;)V", at = @At("RETURN"))
    private void incoming$ticked(BooleanSupplier time, CallbackInfo ci) {
        incoming$looked = incoming$over = incoming$done = false;
    }

    /** The time past the end is for chunks that leave; the one saved then is of {@link #incoming$oneAnyway}, in its turn. */
    @WrapOperation(method = "processUnloads",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ChunkMap;saveChunkIfNeeded(Lnet/minecraft/server/level/ChunkHolder;)Z"))
    private boolean incoming$save(ChunkMap map, ChunkHolder holder, Operation<Boolean> save) {
        if (incoming$over) {
            incoming$done = true;
            return false;
        }
        boolean saved = save.call(map, holder);
        if (saved) incoming$savedAt = level.getServer().getTickCount();
        else incoming$looked = true;
        return saved;
    }
}
