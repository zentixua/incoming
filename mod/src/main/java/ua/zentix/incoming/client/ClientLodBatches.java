package ua.zentix.incoming.client;

import io.netty.util.AttributeKey;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.client.replay.Replay;
import ua.zentix.incoming.net.C2S;
import ua.zentix.incoming.net.LodDiag;
import ua.zentix.incoming.net.S2C;

import java.util.concurrent.TimeUnit;

/**
 * Acknowledges Voxy LOD batch marks on the network thread that ingested their chunks, cumulatively (the newest mark
 * covers every earlier one). Several batches are in flight; an acknowledgement waits only while Voxy's ingest queue is
 * deeper than LSS's own halt mark ({@link VoxyIngest#INGEST_HALT_SECTIONS}), so the server sends no faster than Voxy
 * takes sections in. Jobs already running remain bounded by Voxy's worker pool. State belongs to the connection.
 */
public final class ClientLodBatches {
    private static final AttributeKey<ClientLodBatches> STATE = AttributeKey.valueOf("incoming:lod_batches");
    /**
     * Newest mark received and newest acknowledged. One server sender numbers its marks upward, in order on the
     * connection; a mark not above the last one comes from a new server session on the same client channel (a proxy
     * moved the player to another backend), whose sender starts again at 1.
     */
    private int marked, acknowledged;
    private boolean polling;
    /** {@link LodDiag}: when the oldest unacknowledged mark arrived, polls while Voxy was behind, its deepest queue. */
    private long diagSince;
    private int diagPolls, diagQueueMax;

    ClientLodBatches() {}

    /** CPU time of the game so far, ns, or -1. Its own counter: {@code getCpuLoad} has one sample for the whole JVM, which other mods take too. */
    private static final java.util.function.LongSupplier PROCESS = java.lang.management.ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean os
            ? os::getProcessCpuTime : () -> -1;
    /** The load is measured over no less than this, and over no more: a longer time holds the quiet before a strike. */
    private static final long LOAD_LEAST = 500_000_000, LOAD_MOST = 2_000_000_000;
    private long loadWall, loadProcess;
    private boolean measuring;

    /** Percent of {@code cores} the game has used since the last measure; -1: it is too soon, or too long ago. */
    int load(long wall, long process, int cores) {
        long past = wall - loadWall;
        if (process < 0 || measuring && past < LOAD_LEAST) return -1;
        boolean good = measuring && past <= LOAD_MOST;
        long used = process - loadProcess;
        measuring = true;
        loadWall = wall;
        loadProcess = process;
        return good ? Math.clamp(100 * used / (past * cores), 0, 100) : -1;
    }

    /** Record a mark; a lower ID than the last starts a new server session. */
    void mark(S2C.LodBatchFinished packet) {
        if (packet.id() <= marked) acknowledged = 0;
        if (LodDiag.ON) {
            if (marked == acknowledged) diagSince = LodDiag.now();
            LodDiag.log("cli mark batch=%d chunks=%d bytes=%d ingestCallMs=%.1f voxyQueue=%d", packet.id(), packet.chunks(),
                    VoxyIngest.diagBytes(), VoxyIngest.diagIngestNanos() / 1e6, VoxyIngest.taskCount());
            VoxyIngest.diagReset();
        }
        marked = packet.id();
    }

    /** Acknowledgement of every mark so far, unless nothing new arrived or Voxy is behind. */
    @Nullable
    C2S.LodBatchReceived acknowledge(boolean backlogged) {
        if (marked == acknowledged || backlogged) return null;
        acknowledged = marked;
        if (LodDiag.ON) {
            LodDiag.log("cli ack batch=%d waitMs=%d polls=%d voxyQueueMax=%d", acknowledged, LodDiag.now() - diagSince, diagPolls, diagQueueMax);
            diagPolls = 0;
            diagQueueMax = 0;
        }
        return new C2S.LodBatchReceived(acknowledged, load(System.nanoTime(), PROCESS.getAsLong(), Runtime.getRuntime().availableProcessors()));
    }

    static void finish(S2C.LodBatchFinished packet, IPayloadContext context) {
        if (Replay.active()) return;
        var attribute = context.connection().channel().attr(STATE);
        ClientLodBatches state = attribute.get();
        if (state == null) {
            state = new ClientLodBatches();
            attribute.set(state);
        }
        state.mark(packet);
        state.replyWhenReady(context);
    }

    private void replyWhenReady(IPayloadContext context) {
        var channel = context.connection().channel();
        if (!channel.isActive()) return;
        boolean busy = VoxyIngest.backlogged();
        if (LodDiag.ON && busy) {
            diagPolls++;
            diagQueueMax = Math.max(diagQueueMax, VoxyIngest.taskCount());
        }
        C2S.LodBatchReceived ack = acknowledge(busy);
        if (ack != null) {
            if (!VoxyIngest.available()) context.reply(new C2S.LodMods(false));
            context.reply(ack);
        } else if (busy && !polling) {
            // One poll per tick, on the event loop: never wait/block here or queue work on the game thread.
            polling = true;
            channel.eventLoop().schedule(() -> {
                polling = false;
                replyWhenReady(context);
            }, 50, TimeUnit.MILLISECONDS);
        }
    }
}
