import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;
import jdk.jfr.consumer.*;

/**
 * What each system of the server costs, from a Java recording: {@code java tools/ServerCost.java <file.jfr> [cores=<n>] [<name>:<from>:<to> …]}, windows in ms of the epoch (none: the whole
 * recording). One line of JSON a window; {@code tools/server_bench.py cost} makes tables of it. The ticks are the mod's own events (zentix.Tick, {@code base/inside/TickTrace}); the parts
 * of a tick are the samples of the server thread taken inside it, times the processor time of the ticks: with few samples a small part is a guess, so their number is told.
 * Native work (zlib) gives fewer samples than it takes: for threads other than the server's the cores are exact, the shares are not.
 */
class ServerCost {
    /** Ours, by package or class: the innermost frame of ours that is in this list names the system. The longest prefix that fits holds. */
    private static final Map<String, String> OURS = new HashMap<>();
    /** What serves every system: named only when nobody else of ours is on the stack. */
    private static final List<String> SERVE = List.of("ua.zentix.base.", "ua.zentix.incoming.util.", "ua.zentix.incoming.work.WorkScheduler", "ua.zentix.incoming.strike.StrikeWorld", "ua.zentix.incoming.strike.ImpactWork",
            "ua.zentix.incoming.mixin.", "ua.zentix.incoming.IncomingConfig", "ua.zentix.incoming.Incoming", "ua.zentix.incoming.net.");

    static {
        String i = "ua.zentix.incoming.";
        for (String p : List.of("strike.", "entity.", "guidance.", "launcher.", "target.", "util.TerrainSurvey", "util.Relief", "sound.", "claim.", "item.")) OURS.put(i + p, "strikes and flight");
        OURS.put(i + "defense.", "air defense");
        OURS.put(i + "warhead.", "warheads");
        OURS.put("ua.zentix.blast.", "warheads");
        OURS.put(i + "nuclear.", "nuclear");
        OURS.put(i + "nuclear.world.", "ruins");
        OURS.put(i + "nuclear.fright.", "fright of mobs");
        OURS.put(i + "nuclear.MobPanic", "fright of mobs");
        OURS.put("ua.zentix.destruction.", "falls");
        // an item of the game's that a fall left, with a tick of ours: beside the others
        OURS.put("ua.zentix.destruction.game.Heap", "entities of the game: items on the ground");
        OURS.put("ua.zentix.fire.", "fires");
        OURS.put("ua.zentix.fires.", "fires");
        OURS.put("ua.zentix.explosions.", "warheads");
        OURS.put(i + "nuclear.world.NukeFires", "fires");
        OURS.put(i + "legacy.", "fires");
        OURS.put(i + "grid.", "blackout");
        for (String p : List.of("work.ChunkDelivery", "work.BlockLighting", "work.ChunkLoadPace", "compat.Dh", "compat.Voxy", "compat.Lod", "compat.CopyLight", "net.ChunkLine")) OURS.put(i + p, "our chunks to players, light");
        OURS.put(i + "compat.", "our links to other mods");
        OURS.put(i + "rig.", "the bench itself");
    }

    private static final class Window {
        String name;
        long from, to;
        final List<RecordedEvent> ticks = new ArrayList<>();
        final TreeMap<Long, long[]> spans = new TreeMap<>();
        final Map<String, Part> in = new HashMap<>(), out = new HashMap<>(), background = new HashMap<>(), heap = new HashMap<>(), waited = new HashMap<>();
        final Map<String, Double> cores = new HashMap<>();
        final Map<Long, Map<String, Integer>> byTick = new HashMap<>();
        final Map<Long, Double> standing = new HashMap<>(), collected = new HashMap<>();
        int samplesIn, samplesOut, samplesBack, pauses, cut;
        double allocated, paused, longest;
        long used, most;
    }

    /** Weight of a system, and of the methods that hold it. */
    private static final class Part {
        double n;
        final Map<String, Double> methods = new HashMap<>();
        final Map<String, Double> pools = new HashMap<>();

        void add(double w, String method, String pool) {
            n += w;
            methods.merge(method, w, Double::sum);
            pools.merge(pool, w, Double::sum);
        }
    }

    private record Found(String system, String method) {}

    public static void main(String[] a) throws Exception {
        List<Window> windows = new ArrayList<>();
        int cpus = 0;
        for (String s : List.of(a).subList(1, a.length)) {
            // what the server was allowed: the load of a thread is a share of that, and the recording names the whole machine
            if (s.startsWith("cores=")) {
                cpus = Integer.parseInt(s.substring(6));
                continue;
            }
            String[] p = s.split(":");
            Window w = new Window();
            w.name = p[0];
            w.from = Long.parseLong(p[1]);
            w.to = Long.parseLong(p[2]);
            windows.add(w);
        }
        if (windows.isEmpty()) {
            Window w = new Window();
            w.name = "all";
            w.to = Long.MAX_VALUE;
            windows.add(w);
        }
        // events are not in order: the ticks first
        try (RecordingFile f = new RecordingFile(Path.of(a[0]))) {
            while (f.hasMoreEvents()) {
                RecordedEvent e = f.readEvent();
                String type = e.getEventType().getName();
                if (cpus == 0 && type.equals("jdk.CPUInformation")) cpus = e.getInt("hwThreads");
                if (!type.equals("zentix.Tick")) continue;
                for (Window w : windows) if (in(w, e)) {
                    w.ticks.add(e);
                    w.spans.put(nanos(e.getStartTime()), new long[]{nanos(e.getEndTime()), w.ticks.size()});
                }
            }
        }
        Set<Long> allocated = new HashSet<>();
        try (RecordingFile f = new RecordingFile(Path.of(a[0]))) {
            while (f.hasMoreEvents()) {
                RecordedEvent e = f.readEvent();
                // a thread's first weighs all it allocated since it began, before the recording too
                if (e.getEventType().getName().equals("jdk.ObjectAllocationSample") && (e.getThread() == null || allocated.add(e.getThread().getId()))) continue;
                for (Window w : windows) if (in(w, e)) take(w, e, cpus);
            }
        }
        for (Window w : windows) System.out.println(json(w));
    }

    private static boolean in(Window w, RecordedEvent e) {
        long at = e.getStartTime().toEpochMilli();
        return at >= w.from && at < w.to;
    }

    private static long nanos(java.time.Instant t) {
        return t.getEpochSecond() * 1_000_000_000L + t.getNano();
    }

    private static void take(Window w, RecordedEvent e, int cpus) {
        switch (e.getEventType().getName()) {
            case "jdk.ExecutionSample", "jdk.NativeMethodSample" -> {
                RecordedThread t = e.getThread("sampledThread");
                if (t == null || e.getStackTrace() == null) return;
                if (waits(e.getStackTrace().getFrames())) return;
                if (e.getStackTrace().isTruncated()) w.cut++;
                Found is = system(e.getStackTrace().getFrames());
                if (!"Server thread".equals(t.getJavaName())) {
                    if (pool(t).equals("Bench sink")) return;
                    w.samplesBack++;
                    w.background.computeIfAbsent(is.system, k -> new Part()).add(1, is.method, pool(t));
                    return;
                }
                long at = nanos(e.getStartTime());
                var tick = w.spans.floorEntry(at);
                if (tick != null && at <= tick.getValue()[0]) {
                    w.samplesIn++;
                    w.in.computeIfAbsent(is.system, k -> new Part()).add(1, is.method, "");
                    w.byTick.computeIfAbsent(tick.getKey(), k -> new HashMap<>()).merge(is.system + ": " + is.method, 1, Integer::sum);
                } else {
                    w.samplesOut++;
                    w.out.computeIfAbsent(is.system, k -> new Part()).add(1, is.method, "");
                }
            }
            // the server's thread stands still inside a tick: for a lock, for another thread's result
            case "jdk.ThreadPark", "jdk.JavaMonitorEnter", "jdk.JavaMonitorWait" -> {
                if (e.getStackTrace() == null || e.getThread() == null || !"Server thread".equals(e.getThread().getJavaName())) return;
                var tick = w.spans.floorEntry(nanos(e.getStartTime()));
                if (tick == null || nanos(e.getStartTime()) > tick.getValue()[0]) return;
                Found is = system(e.getStackTrace().getFrames());
                w.waited.computeIfAbsent(is.system, k -> new Part()).add(e.getDuration().toNanos() / 1e6, is.method, "");
                w.standing.merge(tick.getKey(), e.getDuration().toNanos() / 1e6, Double::sum);
            }
            case "jdk.ObjectAllocationSample" -> {
                double b = e.getLong("weight");
                w.allocated += b;
                if (e.getStackTrace() == null) return;
                Found is = system(e.getStackTrace().getFrames());
                w.heap.computeIfAbsent(is.system, k -> new Part()).add(b, is.method + " (" + e.getClass("objectClass").getName().replaceAll(".*\\.", "") + ")", pool(e.getThread()));
            }
            case "jdk.ThreadCPULoad" -> {
                // a share of the whole machine since the thread's last such event, ten seconds or, for a thread that ended, less
                w.cores.merge(pool(e.getThread()), (e.getFloat("user") + e.getFloat("system")) * (double) cpus, Double::sum);
            }
            case "jdk.GCPhasePause" -> {
                long from = nanos(e.getStartTime()), to = nanos(e.getEndTime());
                var tick = w.spans.floorEntry(to);
                if (tick != null && from < tick.getValue()[0]) w.collected.merge(tick.getKey(), (Math.min(to, tick.getValue()[0]) - Math.max(from, tick.getKey())) / 1e6, Double::sum);
            }
            // the collector's threads are nobody's in the events above; at its pauses only
            case "jdk.GCCPUTime" -> w.cores.merge("collector, in its pauses", (e.getDuration("userTime").toNanos() + e.getDuration("systemTime").toNanos()) / 1e10, Double::sum);
            case "jdk.GarbageCollection" -> {
                w.pauses++;
                w.paused += e.getDuration("sumOfPauses").toNanos() / 1e6;
                w.longest = Math.max(w.longest, e.getDuration("longestPause").toNanos() / 1e6);
            }
            case "jdk.GCHeapSummary" -> {
                if (!e.getString("when").equals("After GC")) return;
                w.used = e.getLong("heapUsed");
                w.most = Math.max(w.most, w.used);
            }
            default -> { }
        }
    }

    /** A thread that waits in a native call works as little as one that is parked, and so does the server between its ticks. */
    private static boolean waits(List<RecordedFrame> stack) {
        String t = name(stack.get(0)), m = stack.get(0).getMethod().getName();
        if (t.startsWith("sun.nio.ch.") && (m.startsWith("wait") || m.startsWith("epollWait") || m.startsWith("poll") || m.startsWith("accept") || m.startsWith("read"))) return true;
        if (m.equals("park") && t.endsWith(".Unsafe") || m.equals("wait0") || m.equals("sleep0") || m.equals("readBytes") && t.equals("java.io.FileInputStream") || m.equals("waitForReferencePendingList")) return true;
        for (RecordedFrame f : stack) if (f.getMethod().getName().equals("waitForTasks") && name(f).startsWith("net.minecraft.")) return true;
        return false;
    }

    private static String pool(RecordedThread t) {
        if (t == null || t.getJavaName() == null) return "the Java machine";
        return t.getJavaName().replaceAll("[-# ]*\\d+$", "");
    }

    private static String name(RecordedFrame f) {
        return f.getMethod().getType().getName();
    }

    private static String brief(RecordedFrame f) {
        String t = name(f);
        // a lambda's class has a number for a name, another one in each run
        return t.substring(t.lastIndexOf('.') + 1).replaceAll("^0x\\w+$", "lambda") + "." + f.getMethod().getName().replaceAll("lambda\\$(\\w+)\\$\\d+", "$1");
    }

    private static String ours(String type) {
        String best = null, is = null;
        for (var o : OURS.entrySet()) if (type.startsWith(o.getKey()) && (best == null || o.getKey().length() > best.length())) {
            best = o.getKey();
            is = o.getValue();
        }
        // a longer name in the list of those that serve outweighs a shorter of a system
        for (String s : SERVE) if (type.startsWith(s) && (best == null || s.length() > best.length())) return null;
        return is;
    }

    private static Found system(List<RecordedFrame> stack) {
        String top = brief(stack.get(0));
        RecordedFrame served = null;
        for (RecordedFrame f : stack) {
            String t = name(f);
            // the rig's own watch stands round every asking for a chunk
            if (!t.startsWith("ua.zentix.") || t.startsWith("ua.zentix.incoming.rig.SyncWait") || f.getMethod().getName().contains("incoming$waits")) continue;
            String is = ours(t);
            if (is != null) return new Found(is, brief(f) + (brief(f).equals(top) ? "" : " > " + top));
            if (served == null) served = f;
        }
        // a listener of ours that only looks is not the cause of what the game does under the tick's events, but what is under it is ours
        if (served != null) return new Found("shared parts of ours", brief(served) + " > " + top);
        for (int i = stack.size() - 1; i >= 0; i--) {
            String t = name(stack.get(i));
            if (t.startsWith("com.simibubi.") || t.startsWith("dev.ryanhcode.") || t.startsWith("dev.simulated") || t.startsWith("dev.eriksonn") || t.startsWith("foundry.veil") || t.startsWith("dev.engine_room") || t.startsWith("me.lucko"))
                return new Found("other mods", brief(stack.get(i)) + " > " + top);
        }
        String entity = null;
        boolean entities = false;
        for (int i = stack.size() - 1; i >= 0; i--) {
            RecordedFrame f = stack.get(i);
            String t = name(f), m = f.getMethod().getName();
            if (!t.startsWith("net.minecraft.") && !t.startsWith("net.neoforged.")) continue;
            String c = t.substring(t.lastIndexOf('.') + 1);
            if (entities && t.startsWith("net.minecraft.world.entity.") && m.equals("tick") && !c.equals("Entity")) {
                entity = c;
                break;
            }
            if (c.equals("ServerLevel") && (m.equals("tickNonPassenger") || m.equals("tickPassenger"))) entities = true;
            if (entities) continue;
            String is = switch (c) {
                case "ServerConnectionListener", "Connection", "ServerCommonPacketListenerImpl", "PlayerChunkSender", "ServerEntity", "PacketEncoder", "CompressionEncoder" -> "network";
                case "ChunkMap$TrackedEntity" -> "network";
                case "ChunkHolder" -> m.startsWith("broadcast") ? "network" : null;
                case "ChunkMap" -> m.equals("tick") && i > 0 && name(stack.get(i - 1)).contains("TrackedEntity") ? "network" : m.equals("save") ? "saving" : null;
                case "MinecraftServer" -> m.startsWith("save") || m.startsWith("autoSave") ? "saving" : null;
                case "PersistentEntitySectionManager", "EntitySectionStorage" -> "entities of the game: coming and going";
                case "LevelTicks" -> "blocks of the game: scheduled ticks";
                case "ThreadedLevelLightEngine", "LevelLightEngine", "LightEngine" -> "chunks and light of the game";
                case "NaturalSpawner" -> "mobs of the game: spawning";
                case "ServerLevel" -> m.equals("tickChunk") ? "blocks of the game: random ticks" : m.equals("runBlockEvents") ? "blocks of the game: scheduled ticks" : null;
                case "Level" -> m.equals("tickBlockEntities") ? "blocks of the game: block entities" : null;
                case "Commands" -> "commands (the bench's)";
                default -> null;
            };
            if (is != null) return new Found(is, brief(f) + " > " + top);
        }
        if (entity != null) return new Found(switch (entity) {
            case "ItemEntity" -> "entities of the game: items on the ground";
            case "PrimedTnt" -> "entities of the game: lit TNT";
            case "FallingBlockEntity" -> "entities of the game: falling blocks";
            case "ServerPlayer", "Player" -> "network";
            default -> "entities of the game: mobs and the rest";
        }, entity + ".tick > " + top);
        if (entities) return new Found("entities of the game: mobs and the rest", top);
        for (RecordedFrame f : stack) {
            String t = name(f);
            if (t.startsWith("net.minecraft.server.level.") || t.startsWith("net.minecraft.world.level.chunk.") || t.startsWith("net.minecraft.world.level.lighting.") || t.startsWith("net.minecraft.world.level.levelgen.") || t.startsWith("net.minecraft.util.thread."))
                return new Found("chunks and light of the game", brief(f) + " > " + top);
        }
        for (RecordedFrame f : stack) if (name(f).startsWith("net.minecraft.")) return new Found("the rest of the game", brief(f) + " > " + top);
        return new Found("the rest", top);
    }

    // --- telling

    private static String json(Window w) {
        double cpu = 0, ms = 0;
        List<Double> all = new ArrayList<>();
        double bytes = 0;
        for (RecordedEvent t : w.ticks) {
            double d = t.getDuration().toNanos() / 1e6;
            all.add(d);
            ms += d;
            cpu += t.getDuration("cpu").toNanos() / 1e6;
            bytes += t.getLong("allocated");
        }
        int n = Math.max(1, all.size());
        double seconds = w.ticks.isEmpty() ? 0 : (nanos(w.ticks.stream().map(RecordedEvent::getEndTime).max(Comparator.naturalOrder()).get()) - nanos(w.ticks.stream().map(RecordedEvent::getStartTime).min(Comparator.naturalOrder()).get())) / 1e9;
        Collections.sort(all);
        double perSample = w.samplesIn == 0 ? 0 : cpu / w.samplesIn / n;
        StringBuilder b = new StringBuilder("{").append(q("name")).append(':').append(q(w.name));
        num(b, "ticks", all.size());
        num(b, "seconds", seconds);
        num(b, "avg", ms / n);
        num(b, "cpu", cpu / n);
        num(b, "p50", all.isEmpty() ? 0 : all.get(n / 2));
        num(b, "p95", all.isEmpty() ? 0 : all.get((int) (n * .95)));
        num(b, "p99", all.isEmpty() ? 0 : all.get((int) (n * .99)));
        num(b, "worst", all.isEmpty() ? 0 : all.get(n - 1));
        num(b, "over50", all.stream().filter(d -> d > 50).count());
        num(b, "samples", w.samplesIn);
        num(b, "cut", (double) w.cut / Math.max(1, w.samplesIn + w.samplesOut + w.samplesBack));
        num(b, "tickAllocatedMb", bytes / (1 << 20));
        num(b, "allocatedMb", w.allocated / (1 << 20));
        num(b, "pauses", w.pauses);
        num(b, "pausedMs", w.paused);
        num(b, "collectedInTick", w.collected.values().stream().mapToDouble(x -> x).sum() / n);
        num(b, "longestPause", w.longest);
        num(b, "heapAfterMb", w.used >> 20);
        num(b, "heapMostMb", w.most >> 20);
        parts(b, "systems", w.in, perSample);
        parts(b, "between", w.out, perSample);
        parts(b, "waits", w.waited, 1. / n);
        parts(b, "background", w.background, 1. / Math.max(1, w.samplesBack));
        parts(b, "allocation", w.heap, 1. / (1 << 20));
        b.append(',').append(q("cores")).append(":{");
        double periods = Math.max(1, seconds / 10);
        b.append(w.cores.entrySet().stream().sorted((x, y) -> Double.compare(y.getValue(), x.getValue())).map(c -> q(c.getKey()) + ":" + f(c.getValue() / periods)).collect(Collectors.joining(",")));
        b.append("},").append(q("slowest")).append(":[");
        List<RecordedEvent> slow = new ArrayList<>(w.ticks);
        slow.sort((x, y) -> y.getDuration().compareTo(x.getDuration()));
        long begun = w.ticks.isEmpty() ? 0 : w.ticks.stream().mapToLong(t -> nanos(t.getStartTime())).min().getAsLong();
        b.append(slow.stream().limit(5).map(t -> {
            Map<String, Integer> of = w.byTick.getOrDefault(nanos(t.getStartTime()), Map.of());
            int sum = Math.max(1, of.values().stream().mapToInt(x -> x).sum());
            return "{" + q("ms") + ":" + f(t.getDuration().toNanos() / 1e6) + "," + q("cpu") + ":" + f(t.getDuration("cpu").toNanos() / 1e6) + "," + q("stood") + ":" + f(w.standing.getOrDefault(nanos(t.getStartTime()), 0.)) + "," + q("collected") + ":" + f(w.collected.getOrDefault(nanos(t.getStartTime()), 0.)) + "," + q("at") + ":" + f((nanos(t.getStartTime()) - begun) / 1e9) + "," + q("held") + ":["
                    + of.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(4).map(x -> q(x.getKey() + " " + 100 * x.getValue() / sum + " %")).collect(Collectors.joining(",")) + "]}";
        }).collect(Collectors.joining(",")));
        return b.append("]}").toString();
    }

    private static void parts(StringBuilder b, String name, Map<String, Part> parts, double scale) {
        b.append(',').append(q(name)).append(":[").append(parts.entrySet().stream().sorted((x, y) -> Double.compare(y.getValue().n, x.getValue().n)).map(p ->
                "{" + q("system") + ":" + q(p.getKey()) + "," + q("cost") + ":" + f(p.getValue().n * scale) + "," + q("methods") + ":" + most(p.getValue().methods, 6, scale) + "," + q("threads") + ":" + most(p.getValue().pools, 3, scale) + "}").collect(Collectors.joining(","))).append(']');
    }

    private static String most(Map<String, Double> of, int n, double scale) {
        return "{" + of.entrySet().stream().sorted((x, y) -> Double.compare(y.getValue(), x.getValue())).limit(n).map(m -> q(m.getKey()) + ":" + f(m.getValue() * scale)).collect(Collectors.joining(",")) + "}";
    }

    private static void num(StringBuilder b, String name, double v) {
        b.append(',').append(q(name)).append(':').append(f(v));
    }

    private static String f(double v) {
        return String.format(Locale.ROOT, "%.4f", v);
    }

    private static String q(String s) {
        return '"' + s.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
    }
}
