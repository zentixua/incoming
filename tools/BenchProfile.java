import java.nio.file.*;
import java.util.*;
import java.util.function.Function;
import jdk.jfr.consumer.*;

/**
 * Whose processor time and whose garbage a recording of async-profiler holds between two moments, by system of the mod: {@code java tools/BenchProfile.java <recording.jfr> <from ms> <to ms> <sample ms>},
 * for tools/client_bench.sh. A sample belongs to the innermost code of ours on its stack that is no common helper ({@link #SYSTEMS}, the first that fits), once; what has none of ours is the game's.
 * On the render thread the client's tick stands apart from the frame, and what was spent inside the driver apart from our own code: on a processor that draws, the driver's part means nothing for a card.
 * <p>
 * Lines, by tabs: {@code cpu <thread> <where> <system> <ms> <of it in the driver>}, {@code method <thread> <where> <system> <class.method> <ms>}, {@code bytes <thread> <where> <system> <share>},
 * {@code maker <thread> <system> <class.method> <what> <share>}.
 */
class BenchProfile {
    /** System and the classes of it, as the beginnings of their names after {@code ua.zentix.}; the zones of docs and tasks. */
    private static final String[][] SYSTEMS = {
            {"the bench itself", "incoming.client.fx.layer.FrameChain", "incoming.client.fx.layer.GpuTimer", "incoming.scenario"},
            {"scars", "incoming.client.nuclear.FlashMarks", "incoming.client.FlashBurn", "incoming.client.BurntAhead", "incoming.client.BurntChunk", "incoming.client.FlashSections", "incoming.client.SectionMarks",
                    "incoming.client.KeptSection", "incoming.client.Bare", "incoming.client.sodium", "incoming.client.Finished", "incoming.nuclear.world.ColumnScar", "incoming.nuclear.world.ScarQueue", "incoming.nuclear.world.Scorch",
                    "incoming.nuclear.world.Flash"},
            {"ruins", "incoming.client.RuinsAhead", "incoming.client.WaveFalls", "incoming.nuclear.world"},
            {"nuke-light", "incoming.client.nuclear.NukeLight", "incoming.client.nuclear.NukeBall", "incoming.client.nuclear.NukeSky", "incoming.client.nuclear.NukeExposure", "incoming.client.nuclear.NukeFlash",
                    "incoming.client.nuclear.PallLight", "incoming.client.fx.layer.Ball", "incoming.client.fx.layer.Solid", "incoming.client.nuclear.Eye", "incoming.client.nuclear.moment", "incoming.client.nuclear.NukeMoment"},
            {"nuke-sound", "incoming.client.nuclear.NukeSounds", "incoming.client.nuclear.NukeEchoes", "incoming.client.nuclear.TremorSounds", "incoming.client.nuclear.WaveVoice", "incoming.client.nuclear.FlashSounds",
                    "incoming.client.nuclear.FrightVoices", "incoming.client.nuclear.Deafness", "incoming.client.nuclear.AnimalSilence", "incoming.client.nuclear.Geiger"},
            {"nuke-air", "incoming.client.nuclear"},
            {"smoke", "matter.", "incoming.client.matter", "incoming.client.fx.smoke", "incoming.client.fx.layer.TubePass", "incoming.client.fx.layer.TubeNoise", "incoming.client.fx.layer.PallAir",
                    "incoming.client.far.SmokeTubes"},
            {"fx-passes", "incoming.client.fx.layer"},
            {"far", "incoming.client.far", "incoming.client.replay", "incoming.client.lod", "incoming.client.Voxy", "incoming.client.LssVoxyWatch", "incoming.client.ClientLodBatches"},
            {"flight", "incoming.client.flight", "incoming.entity", "incoming.guidance", "incoming.client.fx.Exhaust", "incoming.client.fx.plume"},
            {"models", "incoming.client.render"},
            {"fire", "fire.", "incoming.client.fx.Fire"},
            {"fx-effects", "incoming.client.fx"},
            {"ui", "incoming.client.hud", "incoming.client.map", "incoming.client.screen", "incoming.client.ui", "incoming.client.aim", "incoming.client.cam"},
            {"sound", "incoming.client.sound", "incoming.sound", "scene.sound", "base.api.sound", "blast.client.BlastSound"},
            {"debris", "destruction."},
            {"blast", "blast."},
            {"scene", "scene."},
            {"nuke-server", "incoming.nuclear"},
            {"warhead", "incoming.warhead"},
            {"strike", "incoming.strike", "incoming.defense", "incoming.launcher", "incoming.grid", "incoming.target", "incoming.progress"},
            {"net-start", "incoming.net", "incoming.registry", "incoming.client.StrikeWarm"},
    };
    /** Between the caller and the work: whoever called them pays. */
    private static final List<String> COMMON = List.of("base.", "incoming.util", "incoming.work", "incoming.client.IncomingClient", "incoming.client.ClientTicks");
    /** The game's own work, by whatever of it is on the stack: a burst makes the game load, light and send chunks, and that is asked by us though nothing of ours is on the stack. */
    private static final String[][] GAME = {{"light", "net.minecraft.world.level.lighting.", "net.minecraft.server.level.ThreadedLevelLightEngine"}, {"building sections", "net.minecraft.client.renderer.chunk.", "net.caffeinemc.mods.sodium.client.render.chunk.compile"},
            {"chunks, made and read", "net.minecraft.world.level.chunk.status", "net.minecraft.world.level.chunk.storage", "net.minecraft.world.level.levelgen", "net.minecraft.server.level.ChunkMap", "net.minecraft.server.level.ChunkTaskPriorityQueue", "net.minecraft.server.level.ChunkGenerationTask", "net.minecraft.server.level.DistanceManager"},
            {"network", "net.minecraft.network.", "io.netty."}, {"entities", "net.minecraft.world.entity."}};
    private static final Map<String, String> KNOWN = new HashMap<>();

    private static String system(String type) {
        return KNOWN.computeIfAbsent(type, t -> {
            String name = t.substring("ua.zentix.".length());
            for (String c : COMMON) if (name.startsWith(c)) return "";
            for (String[] s : SYSTEMS) for (int i = 1; i < s.length; i++) if (name.startsWith(s[i])) return s[0];
            return "other of ours";
        });
    }

    private record Whose(String system, String method, boolean driver, boolean tick) {}

    private static String shorter(RecordedFrame f) {
        String type = f.getMethod().getType().getName();
        return type.substring(type.lastIndexOf('.') + 1).replaceAll("\\$\\$Lambda.*", "") + "." + f.getMethod().getName().replaceAll("lambda\\$(\\w+)\\$\\d+", "$1");
    }

    private static Whose whose(RecordedStackTrace trace) {
        String system = null, method = null, common = null, shared = null;
        int part = GAME.length;
        boolean driver = false, tick = false, wrapped = false;
        for (RecordedFrame f : trace.getFrames()) {
            if (f.getMethod() == null || f.getMethod().getType() == null) continue;
            String type = f.getMethod().getType().getName(), name = f.getMethod().getName();
            // what a wrapper of ours lets the game do is the game's
            if (name.contains("mixinextras$bridge") || type.startsWith("com.llamalad7.mixinextras")) wrapped = true;
            // only while nothing above it was Java: the driver under the call, not a caller of one
            if (system == null && type.startsWith("org.lwjgl.opengl")) driver = true;
            if (system == null && type.startsWith("ua.zentix.")) {
                String s = system(type);
                if (s.isEmpty()) { if (common == null) { common = shorter(f); shared = type.startsWith("ua.zentix.incoming.work") ? "work" : type.startsWith("ua.zentix.base") ? "base" : "other of ours"; } }
                else { system = s; method = shorter(f); }
            } else if (system == null && !wrapped && (name.contains("$incoming$") || name.contains("$zentix") || name.contains("$matter$"))) { system = "mixins"; method = shorter(f); }
            for (int i = 0; i < part; i++) for (int k = 1; k < GAME[i].length; k++) if (i < part && type.startsWith(GAME[i][k])) part = i;
            if (type.equals("net.minecraft.client.Minecraft") && name.equals("tick")) tick = true;
        }
        if (system == null) { system = common != null ? shared : part < GAME.length ? "game: " + GAME[part][0] : "game"; method = common; }
        return new Whose(system, method == null ? "" : method, driver, tick);
    }

    /** The machine's own threads and the driver's have no Java name: they are known by what is on their stack. */
    private static String thread(RecordedThread t, RecordedStackTrace trace) {
        if (t == null || t.getJavaName() == null) for (RecordedFrame f : trace.getFrames()) {
            if (f.getMethod() == null) continue;
            String n = f.getMethod().getType().getName() + "." + f.getMethod().getName();
            if (n.contains("CompileBroker") || n.contains("Compilation::") || n.contains("Compile::")) return "compiler";
            if (n.contains("GCThread") || n.contains("WorkerThread::run") || n.contains("G1")) return "collector";
            if (n.contains("gallium") || n.contains("llvmpipe") || n.contains("swrast")) return "drawing";
        }
        if (t == null) return "other";
        String n = Objects.requireNonNullElse(t.getJavaName(), Objects.requireNonNullElse(t.getOSName(), "other"));
        if (n.equals("Render thread") || n.equals("main") || t.getJavaThreadId() == 1) return "render";
        if (n.equals("Server thread")) return "server";
        if (n.startsWith("llvmpipe") || n.startsWith("java:")) return "drawing";
        if (n.startsWith("C1") || n.startsWith("C2")) return "compiler";
        if (n.startsWith("G1") || n.startsWith("GC") || n.startsWith("ZWorker") || n.contains("Shenandoah")) return "collector";
        return "background";
    }

    public static void main(String[] a) throws Exception {
        long from = Long.parseLong(a[1]), to = Long.parseLong(a[2]);
        double ms = Double.parseDouble(a[3]);
        Map<String, double[]> cpu = new TreeMap<>();
        Map<String, Double> methods = new HashMap<>(), bytes = new TreeMap<>(), makers = new HashMap<>(), whole = new HashMap<>();
        try (RecordingFile f = new RecordingFile(Path.of(a[0]))) {
            while (f.hasMoreEvents()) {
                RecordedEvent e = f.readEvent();
                long at = e.getStartTime().toEpochMilli();
                if (at < from || at > to || e.getStackTrace() == null) continue;
                String type = e.getEventType().getName();
                if (type.equals("jdk.ExecutionSample")) {
                    String t = thread(e.getThread("sampledThread"), e.getStackTrace());
                    Whose w = whose(e.getStackTrace());
                    String where = t.equals("render") ? w.tick ? "tick" : "frame" : "-", key = t + "\t" + where + "\t" + w.system;
                    double[] c = cpu.computeIfAbsent(key, k -> new double[2]);
                    c[0] += ms; if (w.driver) c[1] += ms;
                    if (!w.system.startsWith("game") && !w.system.equals("the bench itself")) methods.merge(key + "\t" + w.method, ms, Double::sum);
                } else if (type.equals("jdk.ObjectAllocationInNewTLAB") || type.equals("jdk.ObjectAllocationOutsideTLAB")) {
                    String t = thread(e.getThread(), e.getStackTrace());
                    Whose w = whose(e.getStackTrace());
                    double n = type.endsWith("InNewTLAB") ? e.getLong("tlabSize") : e.getLong("allocationSize");
                    whole.merge(t, n, Double::sum);
                    bytes.merge(t + "\t" + (t.equals("render") ? w.tick ? "tick" : "frame" : "-") + "\t" + w.system, n, Double::sum);
                    if (!w.system.startsWith("game")) makers.merge(t + "\t" + w.system + "\t" + w.method + "\t" + e.getClass("objectClass").getName(), n, Double::sum);
                }
            }
        }
        cpu.forEach((k, v) -> System.out.printf(Locale.ROOT, "cpu\t%s\t%.0f\t%.0f%n", k, v[0], v[1]));
        top(methods, 60, v -> v).forEach((k, v) -> System.out.printf(Locale.ROOT, "method\t%s\t%.0f%n", k, v));
        whole.forEach((t, v) -> System.out.printf(Locale.ROOT, "allocated\t%s\t%.0f%n", t, v));
        bytes.forEach((k, v) -> System.out.printf(Locale.ROOT, "bytes\t%s\t%.0f%n", k, v));
        top(makers, 40, v -> v).forEach((k, v) -> System.out.printf(Locale.ROOT, "maker\t%s\t%.0f%n", k, v));
    }

    private static Map<String, Double> top(Map<String, Double> of, int n, Function<Double, Double> by) {
        Map<String, Double> out = new LinkedHashMap<>();
        of.entrySet().stream().sorted(Comparator.comparing(e -> -by.apply(e.getValue()))).limit(n).forEach(e -> out.put(e.getKey(), e.getValue()));
        return out;
    }
}
