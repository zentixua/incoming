package ua.zentix.incoming.scenario;

import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.system.MemoryUtil;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.fx.layer.FrameChain;
import ua.zentix.incoming.client.nuclear.ClientNuclear;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * {@code bench}: one scene of {@code tools/client_bench.sh}. Between two seconds of it every frame is cut into pieces without a gap ({@link FrameChain}), ours apart from the game's, each with its time on the
 * card and on the processor, its calls of the driver, bytes given to the card and bytes allocated; beside them the client's ticks, the server's, the collections and the card's memory. Into a file that
 * {@code tools/client_bench.py} reads with the profiler's recording of the same seconds.
 * <p>
 * The calls of the driver are counted by a layer under LWJGL ({@code tools/gl_count}); without it those numbers are left out.
 */
final class DevBench extends DevTake {
    /** Of {@code tools/gl_count/count.c}, in its order. */
    private static final String[] CALLS = {"draws", "dispatches", "uploads", "upload_bytes", "programs", "waits", "made_bytes"};
    /** Of the same: the programs; and what are no sums, bytes of the textures and of the buffers that live now. */
    private static final int PROGRAMS = 4, TEXTURES = CALLS.length, BUFFERS = TEXTURES + 1;
    private static final com.sun.management.ThreadMXBean THREADS = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
    private static final com.sun.management.OperatingSystemMXBean PROCESS = (com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();

    /** How many of the longest frames and ticks are told one by one. */
    private static final int LONGEST = 16;

    private record Step(double at, String line) {}

    private final boolean flash;
    private final double from, seconds;
    private final List<Step> steps = new ArrayList<>();
    private final Path out;
    private final long armed = System.nanoTime(), calls = calls();
    private final CardClock card = new CardClock();
    /**
     * Sums by piece and only the longest frames themselves: all of a scene's frames kept to its end were a quarter of a gigabyte that every collection copied, and its stops were the longest frames.
     */
    private final Map<String, double[]> pieces = new LinkedHashMap<>();
    private record Kept(long begin, double ms, FrameChain.Frame frame) {}
    private final java.util.PriorityQueue<Kept> kept = new java.util.PriorityQueue<>(java.util.Comparator.comparingDouble(Kept::ms));
    private long behind;
    private int cut;
    private final List<Consumer<? extends Event>> listeners = new ArrayList<>();
    private @Nullable ClientNuclear.Active before;
    private long zero, sent, start;
    private int next;
    private String refused = "";

    private double[] lengths = new double[1 << 12];
    /** Of every frame: its end and the render thread's processor time up to there, ns; of every client tick: begin, length, processor time. */
    private long[] ends = new long[1 << 12], cpus = new long[1 << 12], waits = new long[1 << 12];
    private final CoreWait wait = new CoreWait();
    private final List<long[]> clientTicks = new ArrayList<>();
    private long tickCpu, startCpu, tickWait, startWait, held;
    private int shown;
    private long last;
    /** Of the client's ticks since the window opened: how many, all of them, the longest, our listeners' part, ns; allocated in them, bytes. */
    private long ticks, tickSum, tickMax, tickOurs, tickBytes, tickBegan, tickMark, tickHeld;
    private long collections, collecting, allRender, all, cpuRender, cpuServer, cpuAll, programs, heapMost, cardLeast = Long.MAX_VALUE, texturesMost, buffersMost, asked;

    /** {@code script}: commands of the scene, the first at its zero, each further one after {@code ;; @<s>}; one that begins with {@code ui} opens the console ({@link UiScene}). */
    DevBench(String zero, double from, double seconds, String script, Path out, Consumer<String> answer) {
        super(zero, seconds, 0, 0, 0, script.isBlank() ? "none" : script, out, answer);
        flash = zero.equals("flash"); this.from = from; this.seconds = seconds; this.out = out;
        for (String s : script.split(";;")) {
            String line = s.strip();
            if (line.isEmpty()) continue;
            double at = 0;
            if (line.startsWith("@")) { int gap = line.indexOf(' '); at = Double.parseDouble(line.substring(1, gap)); line = line.substring(gap + 1).strip(); }
            steps.add(new Step(at, line));
        }
        // the first listener of an event ends the game's piece, the last ends ours
        on(EventPriority.HIGHEST, RenderFrameEvent.Pre.class, e -> FrameChain.begin());
        on(EventPriority.LOWEST, RenderFrameEvent.Pre.class, e -> FrameChain.mark("ours: before the frame"));
        on(EventPriority.HIGHEST, RenderLevelStageEvent.class, e -> FrameChain.mark(stage(e, false)));
        on(EventPriority.LOWEST, RenderLevelStageEvent.class, e -> FrameChain.mark(stage(e, true)));
        on(EventPriority.HIGHEST, RenderGuiEvent.Pre.class, e -> FrameChain.mark("game: hand and end of the world"));
        on(EventPriority.HIGHEST, RenderGuiLayerEvent.Pre.class, e -> { if (ours(e)) FrameChain.mark("game: gui"); });
        on(EventPriority.LOWEST, RenderGuiLayerEvent.Post.class, e -> { if (ours(e)) FrameChain.mark("ours: gui " + e.getName().getPath()); });
        on(EventPriority.HIGHEST, ScreenEvent.Render.Pre.class, e -> FrameChain.mark("game: gui"));
        on(EventPriority.LOWEST, ScreenEvent.Render.Post.class, e -> FrameChain.mark("screen " + e.getScreen().getClass().getSimpleName()));
        on(EventPriority.HIGHEST, RenderFrameEvent.Post.class, e -> FrameChain.end());
        on(EventPriority.HIGHEST, ClientTickEvent.Pre.class, e -> { tickBegan = tickMark = System.nanoTime(); tickHeld = THREADS.getCurrentThreadAllocatedBytes(); tickCpu = THREADS.getCurrentThreadCpuTime(); tickWait = wait.nanos(); });
        on(EventPriority.LOWEST, ClientTickEvent.Pre.class, e -> ourPart());
        on(EventPriority.HIGHEST, ClientTickEvent.Post.class, e -> tickMark = System.nanoTime());
        on(EventPriority.LOWEST, ClientTickEvent.Post.class, e -> ticked());
    }

    private <E extends Event> void on(EventPriority when, Class<E> what, Consumer<E> does) {
        listeners.add(does);
        NeoForge.EVENT_BUS.addListener(when, true, what, does);
    }

    private static final Map<RenderLevelStageEvent.Stage, String[]> STAGES = new java.util.IdentityHashMap<>();

    /** Made once a stage: the strings of every frame were garbage of the bench's own. */
    private static String stage(RenderLevelStageEvent e, boolean ours) {
        return STAGES.computeIfAbsent(e.getStage(), s -> { String n = s.toString().replace("minecraft:", ""); return new String[]{"game: " + n, "ours: at " + n}; })[ours ? 1 : 0];
    }

    private static boolean ours(RenderGuiLayerEvent e) { return e.getName().getNamespace().equals(Incoming.MOD_ID); }

    private void ourPart() { if (start != 0) tickOurs += System.nanoTime() - tickMark; }

    private void ticked() {
        if (start == 0 || tickBegan < start) return;
        ourPart();
        long took = System.nanoTime() - tickBegan;
        clientTicks.add(new long[]{tickBegan, took, THREADS.getCurrentThreadCpuTime() - tickCpu, wait.nanos() - tickWait});
        ticks++; tickSum += took; tickMax = Math.max(tickMax, took); tickBytes += THREADS.getCurrentThreadAllocatedBytes() - tickHeld;
    }

    /** Where the layer under LWJGL counts; 0 without it. */
    private static long calls() {
        return System.getProperty("org.lwjgl.opengl.libname", "").contains("glcount") ? GL.getFunctionProvider().getFunctionAddress("benchCounts") : 0;
    }

    private void count(long[] into) {
        if (calls != 0) for (int i = 0; i < CALLS.length; i++) into[i] = MemoryUtil.memGetLong(calls + 8L * i);
        into[CALLS.length] = THREADS.getCurrentThreadAllocatedBytes();
    }

    /** A frame's pieces come some frames after it, so its whole length is known: from the end of the one before it to its own. A piece: the card, the processor, ms, then the calls and the bytes allocated. */
    private void cut(FrameChain.Frame f) {
        cut++; behind += f.behind();
        for (int i = 0; i < f.names().length; i++) {
            double[] p = pieces.computeIfAbsent(f.names()[i], n -> new double[CALLS.length + 3]);
            p[0] += f.card()[i] / 1e6; p[1] += f.work()[i] / 1e6;
            for (int c = 0; c <= CALLS.length; c++) p[2 + c] += f.more()[i][c];
        }
        int k = shown - 1;
        while (k >= 0 && begin(k) > f.at()) k--;
        if (k < 0 || kept.size() == LONGEST && kept.peek().ms >= lengths[k]) return;
        kept.add(new Kept(begin(k), lengths[k], f));
        if (kept.size() > LONGEST) kept.remove();
    }

    private long begin(int frame) { return ends[frame] - (long) (lengths[frame] * 1e6); }

    private static @Nullable ClientNuclear.Active newest() { var l = ClientNuclear.detonations(); return l.isEmpty() ? null : l.getLast(); }

    /** A command of the scene that the game refuses is no end of it (a tenth strike of a raid): the file tells. */
    @Override
    void refuse(String why) { if (refused.length() < 400) refused += (refused.isEmpty() ? "" : " | ") + why; }

    private void play(Minecraft mc, long now) {
        while (next < steps.size() && (now - sent) / 1e9 >= steps.get(next).at) {
            String line = steps.get(next++).line;
            if (line.startsWith("ui ")) UiScene.show(mc, mc.player.position(), List.of(line.substring(3).split(" +")));
            else mc.player.connection.sendCommand(line);
        }
    }

    @Override
    boolean frame(Minecraft mc) {
        long now = System.nanoTime();
        if (mc.player == null) return end("error the world is closed");
        if (sent == 0) {
            if ((now - armed) / 1e9 < 5) return false;
            before = newest(); sent = now;
            if (!flash) zero = now;
        }
        play(mc, now);
        if (zero == 0) {
            var a = newest();
            if (!refused.isEmpty()) return end("error " + refused);
            if ((now - sent) / 1e9 > 300) return end("error no detonation within 300 s");
            if (a == null || a == before) return false;
            zero = now - (long) (a.seconds(0) * 1e9);
        }
        double at = (now - zero) / 1e9;
        if (at < from) return false;
        if (start == 0) {
            FrameChain.start(this::cut, CALLS.length + 1, this::count);
            card.count(); collections = -collected(false); collecting = -collected(true);
            allRender = -THREADS.getCurrentThreadAllocatedBytes(); all = -THREADS.getTotalThreadAllocatedBytes();
            cpuRender = -THREADS.getCurrentThreadCpuTime(); cpuServer = -server(mc); cpuAll = -PROCESS.getProcessCpuTime();
            // they are made in ticks too, outside the pieces of a frame
            if (calls != 0) programs = -MemoryUtil.memGetLong(calls + 8L * PROGRAMS);
            startCpu = THREADS.getCurrentThreadCpuTime(); startWait = wait.nanos(); held = -CoreWait.held();
            start = last = now;
            return false;
        }
        if (shown == lengths.length) { lengths = Arrays.copyOf(lengths, shown * 2); ends = Arrays.copyOf(ends, shown * 2); cpus = Arrays.copyOf(cpus, shown * 2); waits = Arrays.copyOf(waits, shown * 2); }
        ends[shown] = now; cpus[shown] = THREADS.getCurrentThreadCpuTime(); waits[shown] = wait.nanos();
        lengths[shown++] = (now - last) / 1e6; last = now;
        if (now - asked > 1_000_000_000L) {
            asked = now;
            heapMost = Math.max(heapMost, Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory());
            // GPU_MEMORY_INFO_CURRENT_AVAILABLE_VIDMEM_NVX, KB; a processor that draws answers too
            if (GL.getCapabilities().GL_NVX_gpu_memory_info && !GL11C.glGetString(GL11C.GL_RENDERER).contains("llvmpipe")) cardLeast = Math.min(cardLeast, GL11C.glGetInteger(0x9049) * 1024L);
            if (calls != 0) { texturesMost = Math.max(texturesMost, MemoryUtil.memGetLong(calls + 8L * TEXTURES)); buffersMost = Math.max(buffersMost, MemoryUtil.memGetLong(calls + 8L * BUFFERS)); }
        }
        return at >= from + seconds && end(report(mc, now));
    }

    /** Processor time of the world's own server, ns. */
    private static long server(Minecraft mc) { var s = mc.getSingleplayerServer(); return s == null ? 0 : THREADS.getThreadCpuTime(s.getRunningThread().threadId()); }

    private static long collected(boolean time) {
        return ManagementFactory.getGarbageCollectorMXBeans().stream().mapToLong(b -> time ? b.getCollectionTime() : b.getCollectionCount()).sum();
    }

    private String report(Minecraft mc, long now) {
        collections += collected(false); collecting += collected(true);
        allRender += THREADS.getCurrentThreadAllocatedBytes(); all += THREADS.getTotalThreadAllocatedBytes();
        cpuRender += THREADS.getCurrentThreadCpuTime(); cpuServer += server(mc); cpuAll += PROCESS.getProcessCpuTime();
        double[] clock = card.stop(), server = serverTicks(start, now);
        double span = (now - start) / 1e9;
        long epoch = System.currentTimeMillis() - (System.nanoTime() - start) / 1_000_000;
        Map<String, Object> say = new LinkedHashMap<>();
        say.put("from_ms", epoch); say.put("to_ms", epoch + (now - start) / 1_000_000); say.put("seconds", span); say.put("frames", shown);
        double[] sorted = Arrays.copyOf(lengths, shown);
        Arrays.sort(sorted);
        say.put("frame_p50", at(sorted, .5)); say.put("frame_p95", at(sorted, .95)); say.put("frame_p99", at(sorted, .99)); say.put("frame_max", at(sorted, 1));
        say.put("ticks", ticks); say.put("tick_mean", tickSum / 1e6 / Math.max(ticks, 1)); say.put("tick_max", tickMax / 1e6);
        say.put("tick_ours", tickOurs / 1e6 / Math.max(ticks, 1)); say.put("tick_bytes", tickBytes / Math.max(ticks, 1));
        say.put("server_ticks", server.length); say.put("server_mean", Arrays.stream(server).average().orElse(0)); say.put("server_p95", at(server, .95)); say.put("server_max", at(server, 1));
        say.put("collections", collections); say.put("collecting_ms", collecting); say.put("heap_most", heapMost);
        // the profiler's samples are shares of these
        say.put("cpu_render_ms", cpuRender / 1e6); say.put("cpu_server_ms", cpuServer / 1e6); say.put("cpu_all_ms", cpuAll / 1e6);
        say.put("bytes_render", allRender); say.put("bytes_all", all);
        if (cardLeast != Long.MAX_VALUE) say.put("card_free_least", cardLeast);
        if (calls != 0) { say.put("programs", programs + MemoryUtil.memGetLong(calls + 8L * PROGRAMS)); say.put("card_textures_most", texturesMost); say.put("card_buffers_most", buffersMost); }
        if (clock[2] > 0) { say.put("card_mhz", clock[0] / clock[2]); say.put("card_watts", clock[1] / clock[2]); }
        if (!refused.isEmpty()) say.put("refused", refused.replaceAll("\\s+", " "));
        int cut = Math.max(this.cut, 1);
        say.put("without_core_ms", (wait.nanos() - startWait) / 1e6); say.put("held_ms", (held + CoreWait.held()) / 1e6);
        say.put("cut", this.cut); say.put("behind", behind / 1e6 / cut);
        StringBuilder s = new StringBuilder();
        say.forEach((k, v) -> s.append(k).append('\t').append(v instanceof Double d ? String.format(Locale.ROOT, "%.4f", d) : v).append('\n'));
        s.append("columns\tcard_ms\twork_ms\t").append(String.join("\t", CALLS)).append("\tbytes\n");
        pieces.forEach((name, p) -> {
            s.append("piece\t").append(name);
            for (double v : p) s.append(String.format(Locale.ROOT, "\t%.5f", v / cut));
            s.append('\n');
        });
        longest(s, now);
        try {
            Files.createDirectories(out.getParent());
            Files.writeString(out, s);
        } catch (IOException e) {
            return "error " + out + ": " + e;
        }
        return String.format(Locale.ROOT, "ok %s: %d frames in %.1f s", out.getFileName(), shown, span);
    }

    /** The longest frames, client and server ticks one by one: when, how long, the thread's own processor time in it, its time without a core, and of a frame its pieces; tools/BenchProfile.java says what stood in each. */
    private void longest(StringBuilder s, long now) {
        List<long[]> shownFrames = new ArrayList<>();
        for (int i = 0; i < shown; i++) { shownFrames.add(new long[]{begin(i), (long) (lengths[i] * 1e6), cpus[i] - (i == 0 ? startCpu : cpus[i - 1]), waits[i] - (i == 0 ? startWait : waits[i - 1])}); }
        var instant = java.time.Instant.now();
        double epoch = instant.getEpochSecond() * 1e3 + instant.getNano() / 1e6 - System.nanoTime() / 1e6;
        Map<String, List<long[]>> all = new LinkedHashMap<>();
        all.put("frame", shownFrames); all.put("client tick", clientTicks); all.put("server tick", serverTickList(start, now));
        all.forEach((kind, list) -> list.stream().sorted((a, b) -> Long.compare(b[1], a[1])).limit(LONGEST).forEach(l -> {
            s.append(String.format(Locale.ROOT, "long\t%s\t%.3f\t%.2f\t%.2f\t%.2f\t", kind, epoch + l[0] / 1e6, l[1] / 1e6, l[2] / 1e6, l[3] / 1e6));
            // a frame is counted from the end of one to the end of the next: what its pieces do not hold stood before its drawing, with the ticks and the packets
            if (kind.equals("frame")) for (Kept k : kept) if (k.begin == l[0]) {
                FrameChain.Frame f = k.frame;
                s.append(String.format(Locale.ROOT, "before the drawing %.1f", (f.at() - l[0]) / 1e6));
                for (int i = 0; i < f.names().length; i++) if (f.work()[i] > 1_000_000) s.append(String.format(Locale.ROOT, ", %s %.1f", f.names()[i], f.work()[i] / 1e6));
                s.append(String.format(Locale.ROOT, "; card %.1f", Arrays.stream(f.card()).sum() / 1e6));
            }
            s.append('\n');
        }));
    }

    private static double at(double[] sorted, double part) { return sorted.length == 0 ? 0 : sorted[(int) Math.min(sorted.length - 1, sorted.length * part)]; }

    @Override
    boolean end(String result) {
        FrameChain.stop(); card.close(); wait.close();
        listeners.forEach(NeoForge.EVENT_BUS::unregister);
        return super.end(result);
    }
}
