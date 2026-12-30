package ua.zentix.incoming.compat;

import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.net.S2C;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collection;

/**
 * Flashback replay server: integrated server reading a recording and sending its packets to viewers. Mod packets
 * are sent as read ({@code ReplayServer.handleGamePacket}); while seeking, one server tick applies a recording-chunk
 * snapshot (Flashback NeoForge Fixed stores the last packet of each type) and reads packets from its start to the
 * destination, the last 20 ticks one at a time with {@code fastForwarding} set. Each read ends with a server tick
 * ({@code runUpdates} → {@code tickServer}), so at its end the mod sends viewers a {@link S2C.ReplayTick} marker: recording
 * position and whether the server is seeking, from {@code doClientRendering}: snapshot applied or tick-by-tick catch-up.
 * During video export Flashback retains the snapshot flag until export ends — seeking there uses only {@code fastForwarding},
 * and the client detects position jumps itself. The client processes one connection's packets in order, so everything
 * arriving before the marker was read no later than that server tick; Flashback NeoForge Fixed accumulates packets from
 * snapshot start and hands them out over the next replay-server ticks — the marker goes into the same line ({@link #onServerTick});
 * versions without that line sent them at tick end, after all read markers, so the client awaits another marker
 * (deciding whether an event is live, {@code client.replay.Replay}).
 * <p>
 * Flashback has no mod API and is optional and client-only: access public replay-server methods and field through
 * reflection; replay server and client share a JVM and see the same fields. Without Flashback or those
 * members there are no markers, and the client accepts events immediately.
 */
public final class FlashbackReplay {
    private static boolean looked;
    @Nullable
    private static volatile Class<?> serverClass;
    @Nullable
    private static Method place, rendering, viewers;
    private static @Nullable Method line;
    @Nullable
    private static Field fastForwarding, exportJob;
    private static @Nullable Field snapshot;
    /** The last tick's {@link #snapshot} and place. */
    private static boolean wasFresh;
    private static int wasAt;

    private static Method partialPosition, exportPosition, settings, startTick, getConfig, metadata;
    private static Field internal, recent, identifier;

    public record Recording(java.nio.file.Path path, java.util.UUID id) {}

    /** openReplayWorld puts the opened archive first, including recordings outside the replay folder. */
    @Nullable
    public static Recording recording(MinecraftServer server) {
        if (!isReplay(server) || recent == null) return null;
        try {
            Object config = internal.get(getConfig.invoke(null));
            var paths = (java.util.List<?>) recent.get(config);
            if (paths.isEmpty()) return null;
            return new Recording(java.nio.file.Path.of((String) paths.getFirst()),
                    (java.util.UUID) identifier.get(metadata.invoke(server)));
        } catch (ReflectiveOperationException | RuntimeException e) {
            Incoming.LOG.warn("Cannot locate the current Flashback recording", e);
            return null;
        }
    }

    /** The editor's fractional playback tick, or the exact video frame's position during export. */
    public static double position(MinecraftServer server, int marker) {
        if (!isReplay(server)) return marker;
        try {
            Object job = exportJob.get(null);
            if (job != null && startTick != null) return (int) startTick.invoke(settings.invoke(job)) + ((Number) exportPosition.invoke(job)).doubleValue();
            if (partialPosition == null) return marker;
            return ((Number) partialPosition.invoke(server)).doubleValue();
        } catch (ReflectiveOperationException | RuntimeException e) {
            return marker;
        }
    }

    private FlashbackReplay() {}

    // ---- the recording side

    private static boolean recordingLooked;
    /** Flashback's recorder and how to put an action of ours into what it writes; null where it is absent or another. */
    @Nullable
    private static Field recorder;
    @Nullable
    private static Method ready, submit, buffer, start, finish;
    @Nullable
    private static Object action;

    /** The recording going on, else null. Client thread. */
    @Nullable
    public static Object recorder() {
        if (!recordingLooked) findRecorder();
        try {
            return recorder == null ? null : recorder.get(null);
        } catch (IllegalAccessException e) {
            return null;
        }
    }

    /** It takes what is given to it now: it has begun and is not paused. */
    public static boolean writes(Object to) {
        try {
            return (boolean) ready.invoke(to);
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    private static volatile boolean packetsLooked;
    @Nullable
    private static volatile Field recording;
    @Nullable
    private static Method packet;

    /**
     * Vanilla packets into the recording going on, as if the server had just sent them; without one they are not made. A replay's server keeps a world of its own and knows only the game's packets: what
     * a packet of ours writes into the client's chunks would be missing in it after every jump. Any thread: what the network's gives stands among the packets read there.
     */
    public static void also(java.util.function.Supplier<Collection<net.minecraft.network.protocol.Packet<?>>> packets) {
        if (!packetsLooked) synchronized (FlashbackReplay.class) {
            if (!packetsLooked && ModList.get().isLoaded("flashback")) try {
                ClassLoader loader = FlashbackReplay.class.getClassLoader();
                packet = Class.forName("com.moulberry.flashback.record.Recorder", false, loader)
                        .getMethod("writePacketAsync", net.minecraft.network.protocol.Packet.class, net.minecraft.network.ConnectionProtocol.class);
                recording = Class.forName("com.moulberry.flashback.Flashback", false, loader).getField("RECORDER");
            } catch (ReflectiveOperationException | LinkageError e) {
                Incoming.LOG.warn("Flashback: land burnt by a flash is not burnt in a recording ({})", e.toString());
            }
            packetsLooked = true;
        }
        Field from = recording;
        if (from == null) return;
        try {
            Object to = from.get(null);
            if (to == null) return;
            for (var p : packets.get()) packet.invoke(to, p, net.minecraft.network.ConnectionProtocol.PLAY);
        } catch (ReflectiveOperationException | RuntimeException e) {
            recording = null;
            Incoming.LOG.warn("Flashback: land burnt by a flash is not burnt in this recording", e);
        }
    }

    /** Actions of the kind {@code name} into the recording at its present tick; {@code bytes} is asked on Flashback's writing thread. */
    public static void record(Object to, String name, java.util.function.Supplier<Collection<byte[]>> bytes) {
        java.util.function.Consumer<Object> task = writer -> {
            Collection<byte[]> all;
            try {
                all = bytes.get();
            } catch (RuntimeException | LinkageError | OutOfMemoryError e) {
                // an exception that leaves this thread ends the player's recording
                Incoming.LOG.warn("Flashback: {} not written into the recording", name, e);
                return;
            }
            try {
                for (byte[] b : all) {
                    start.invoke(writer, action);
                    ((io.netty.buffer.ByteBuf) buffer.invoke(writer)).writeBytes(b);
                    finish.invoke(writer, action);
                }
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        };
        try {
            submit.invoke(to, task);
        } catch (ReflectiveOperationException e) {
            Incoming.LOG.warn("Flashback: {} not written into the recording", name, e);
        }
    }

    /**
     * Makes an action of ours known to Flashback, before its first recording: a recording's header lists the known ones. Its replay server hands it back to us, and we pass over it: the
     * client reads the recording itself ({@code client/replay/RecordedBursts}). Flashback skips an unknown action whose name ends in {@code optional}.
     */
    public static void register(String name) {
        if (!ModList.get().isLoaded("flashback")) return;
        try {
            ClassLoader loader = FlashbackReplay.class.getClassLoader();
            Class<?> kind = Class.forName("com.moulberry.flashback.action.Action", false, loader);
            var id = net.minecraft.resources.ResourceLocation.parse(name);
            Object made = java.lang.reflect.Proxy.newProxyInstance(loader, new Class<?>[]{kind}, (self, method, args) -> switch (method.getName()) {
                case "name" -> id;
                case "handle" -> {
                    for (Object a : args) if (a instanceof io.netty.buffer.ByteBuf b) b.skipBytes(b.readableBytes());
                    yield null;
                }
                case "equals" -> self == args[0];
                case "hashCode" -> System.identityHashCode(self);
                default -> name;
            });
            Class.forName("com.moulberry.flashback.action.ActionRegistry", true, loader).getMethod("register", kind).invoke(null, made);
            action = made;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            Incoming.LOG.warn("Flashback: a recording cannot keep far land as it was ({})", e.toString());
        }
    }

    private static void findRecorder() {
        recordingLooked = true;
        if (action == null) return;
        try {
            ClassLoader loader = FlashbackReplay.class.getClassLoader();
            Class<?> writer = Class.forName("com.moulberry.flashback.io.ReplayWriter", false, loader), kind = Class.forName("com.moulberry.flashback.action.Action", false, loader);
            Class<?> type = Class.forName("com.moulberry.flashback.record.Recorder", false, loader);
            ready = type.getMethod("readyToWrite");
            submit = type.getMethod("submitCustomTask", java.util.function.Consumer.class);
            buffer = writer.getMethod("friendlyByteBuf");
            start = writer.getMethod("startAction", kind);
            finish = writer.getMethod("finishAction", kind);
            recorder = Class.forName("com.moulberry.flashback.Flashback", false, loader).getField("RECORDER");
        } catch (ReflectiveOperationException | LinkageError e) {
            Incoming.LOG.warn("Flashback: a recording cannot keep far land as it was ({})", e.toString());
        }
    }

    /** {@code s} is a Flashback replay server understood by the mod. */
    public static boolean isReplay(@Nullable MinecraftServer s) {
        if (s == null) return false;
        if (!looked) find();
        Class<?> c = serverClass;
        return c != null && c.isInstance(s);
    }

    /**
     * End of replay-server tick (and each seek read): send viewers a recording-position marker. It speaks of the packets before it, so where the fix mod still holds those back
     * (after a snapshot it hands them out by {@code MAX_CATCHUP_PACKETS_PER_TICK}) the marker takes its place behind them: sent past them, it called a blast of the past news.
     * A snapshot empties that line, and what the client has of the old one ends in the middle: that is told at once, before the new line's first packet.
     */
    public static void onServerTick(ServerTickEvent.Post e) {
        MinecraftServer s = e.getServer();
        if (!isReplay(s)) return;
        try {
            boolean seeking = exportJob.get(null) != null ? fastForwarding.getBoolean(s) : !(boolean) rendering.invoke(s);
            boolean fresh = snapshot != null && snapshot.getBoolean(s);
            int at = (int) place.invoke(s);
            // an export keeps the flag to its end
            boolean cut = line != null && fresh && (!wasFresh || at < wasAt);
            wasFresh = fresh;
            wasAt = at;
            Collection<?> all = (Collection<?>) viewers.invoke(s);
            if (all.isEmpty()) return;
            if (cut) send(all, new S2C.ReplayTick(at, true, S2C.ReplayTick.CUT));
            S2C.ReplayTick tick = new S2C.ReplayTick(at, seeking, line == null && fresh ? S2C.ReplayTick.ANEW : S2C.ReplayTick.SAME);
            if (!waitsInLine(s, new ClientboundCustomPayloadPacket(tick))) send(all, tick);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            off(ex);
        }
    }

    private static void send(Collection<?> viewers, S2C.ReplayTick tick) {
        for (Object v : viewers) if (v instanceof ServerPlayer player) PacketDistributor.sendToPlayer(player, tick);
    }

    /** The fix mod holds back what the recording said before this packet, and has taken it into the same line. */
    static boolean waitsInLine(Object replayServer, Packet<?> packet) throws ReflectiveOperationException {
        return line != null && (boolean) line.invoke(replayServer, packet);
    }

    /** The fix mod's line for packets of a recording, public in the replay server's class it is mixed into; null: a version without it, which sends them at once. */
    static @Nullable Method line(Class<?> replayServer) {
        try {
            return replayServer.getMethod("flashbackNeoForgeFixed$deferUntilSnapshotDelivered", Packet.class);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    /**
     * Flashback exports video ({@code Flashback.EXPORT_JOB}): frames are not real-time, so frame-budget controls
     * (nuclear pall detail) must not reduce quality. Without Flashback: false.
     */
    public static boolean exporting() {
        if (!looked) find();
        Field job = exportJob;
        if (serverClass == null || job == null) return false;
        try {
            return job.get(null) != null;
        } catch (ReflectiveOperationException | RuntimeException ex) {
            return false;
        }
    }

    /**
     * Frames the running export draws and throws away before each one it keeps, over the player's own setting for that ({@code exportRenderDummyFrames}); 0 gives that back. A renderer that
     * draws what it prepared the frame before needs them after a jump.
     */
    public static void throwAway(int frames) {
        try {
            Object job = exportJob.get(null);
            if (job == null) return;
            Object config = getConfig.invoke(null), exporting = config.getClass().getField("exporting").get(config);
            Field dummies = job.getClass().getDeclaredField("extraDummyFrames");
            dummies.setAccessible(true);
            dummies.setInt(job, exporting.getClass().getField("exportRenderDummyFrames").getInt(exporting) + frames);
        } catch (ReflectiveOperationException | RuntimeException e) {
            Incoming.LOG.warn("Flashback: a video's first frame may show the land the replay stood at before ({})", e.toString());
        }
    }

    private static synchronized void find() {
        if (looked) return;
        try {
            if (!ModList.get().isLoaded("flashback")) return;
            // Without class initialization: ordinary gameplay has no replay server.
            Class<?> c = Class.forName("com.moulberry.flashback.playback.ReplayServer", false, FlashbackReplay.class.getClassLoader());
            place = c.getMethod("getReplayTick");
            rendering = c.getMethod("doClientRendering");
            viewers = c.getMethod("getReplayViewers");
            fastForwarding = c.getField("fastForwarding");
            line = line(c);
            try {
                snapshot = c.getDeclaredField("processedSnapshot");
                snapshot.setAccessible(true);
            } catch (ReflectiveOperationException | RuntimeException e) {
                snapshot = null;
                Incoming.LOG.warn("Flashback: a jump far ahead in a recording may leave a fall in the air ({})", e.toString());
            }
            exportJob = Class.forName("com.moulberry.flashback.Flashback", false, FlashbackReplay.class.getClassLoader()).getField("EXPORT_JOB");
            try {
                partialPosition = c.getMethod("getPartialReplayTick");
                metadata = c.getMethod("getMetadata");
                identifier = metadata.getReturnType().getField("replayIdentifier");
                getConfig = exportJob.getDeclaringClass().getMethod("getConfig");
                internal = getConfig.getReturnType().getField("internal");
                recent = internal.getType().getField("recentReplays");
                exportPosition = exportJob.getType().getMethod("getCurrentTickDouble");
                settings = exportJob.getType().getMethod("getSettings");
                startTick = settings.getReturnType().getMethod("startTick");
            } catch (ReflectiveOperationException ex) {
                Incoming.LOG.warn("Flashback recording clock integration is incomplete: {}", ex.toString());
            }
            serverClass = c;
        } catch (ReflectiveOperationException | LinkageError ex) {
            off(ex);
        } finally {
            looked = true;
        }
    }

    private static void off(Throwable ex) {
        if (serverClass == null && looked) return;
        serverClass = null;
        Incoming.LOG.warn("Flashback: cannot read replay server members ({}) — the mod will not detect replay seeking, replay events play as live", ex.toString());
    }
}
