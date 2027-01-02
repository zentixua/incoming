import java.nio.file.*;
import java.util.*;
import java.util.function.Function;
import jdk.jfr.consumer.*;

/**
 * Whose processor time and whose garbage a recording of async-profiler holds between two moments, by system of the mod: {@code java tools/BenchProfile.java <recording.jfr> <from ms> <to ms> <sample ms> [<scene.tsv> <stops.log>]},
 * for tools/client_bench.sh. A sample belongs to the innermost code of ours on its stack that is no common helper ({@link #SYSTEMS}, the first that fits), once; what has none of ours is the game's.
 * On the render thread the client's tick stands apart from the frame, and what was spent inside the driver apart from our own code: on a processor that draws, the driver's part means nothing for a card.
 * <p>
 * With the scene's own file ({@code <scene.tsv>}) and the log of the machine's stops ({@code -Xlog:safepoint:file=…:utctime}) also every one of its longest frames and ticks: {@code long <kind> <at, s of the window> <ms>
 * <processor ms> <ms all threads stood still> <which stops> <pieces> <ms it stood ready without a core>}, under each {@code stood <ms> <innermost two of ours, what runs inside them, the two outermost>}, by samples of that thread in that very time.
 * <p>
 * From the same log {@code gc <at> <stop> <what it found>}, and {@code large <times> <MB> <largest, MB> <thread> <what> <who>}: arrays of half a megabyte and more.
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
            if (system == null && (type.startsWith("org.lwjgl.opengl") || type.startsWith("org.lwjgl.glfw"))) driver = true;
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
        // another native one (sound, the driver's workers) has the system's name of the thread that made it, the render thread's as a rule
        if (t == null || t.getJavaName() == null) return "native";
        String n = t.getJavaName();
        if (n.equals("Render thread") || n.equals("main") || t.getJavaThreadId() == 1) return "render";
        if (n.equals("Server thread")) return "server";
        return "background";
    }

    /** One of the longest frames or ticks. */
    private static final class Long1 {
        String kind, pieces; double from, took, cpu, wait;
        final Map<String, Integer> stood = new HashMap<>();
        int samples;
    }
    private record Stop(double from, double to, String why) {}

    private static List<Long1> longest(Path scene) throws Exception {
        List<Long1> out = new ArrayList<>();
        for (String l : Files.readAllLines(scene)) {
            String[] p = l.split("\t", -1);
            if (!p[0].equals("long")) continue;
            Long1 x = new Long1(); x.kind = p[1]; x.from = Double.parseDouble(p[2]); x.took = Double.parseDouble(p[3]); x.cpu = Double.parseDouble(p[4]); x.wait = Double.parseDouble(p[5]); x.pieces = p[6];
            out.add(x);
        }
        return out;
    }

    /** A line is written when the stop is over, with its whole length. */
    private static List<Stop> stops(Path log) throws Exception {
        List<Stop> out = new ArrayList<>();
        var line = java.util.regex.Pattern.compile("^\\[([^]]+)].*Safepoint \"([^\"]+)\".* Total: +(\\d+) ns");
        for (String l : Files.readAllLines(log)) {
            var m = line.matcher(l);
            if (!m.find()) continue;
            double end = time(m.group(1));
            out.add(new Stop(end - Double.parseDouble(m.group(3)) / 1e6, end, m.group(2)));
        }
        return out;
    }

    /** The collector's own words on each of its stops: why it came and what it found alive ({@code -Xlog:gc*}). */
    private static List<String> collections(Path log, double from, double to) throws Exception {
        List<String> out = new ArrayList<>();
        Map<String, String> alive = new HashMap<>();
        var line = java.util.regex.Pattern.compile("^\\[([^]]+)].*GC\\((\\d+)\\) +(.*)");
        for (String l : Files.readAllLines(log)) {
            var m = line.matcher(l);
            if (!m.find()) continue;
            String said = m.group(3).strip();
            if (said.matches("(Eden|Survivor|Old|Humongous) regions: .*|Using \\d+ workers.*evacuation|(Pre Evacuate|Evacuate|Merge|Post).*ms|.*[Rr]egion [Ss]ize.*")) alive.merge(m.group(2), said.replaceAll(" +", " "), (a, b) -> a + ", " + b);
            if (!said.matches("Pause .*ms")) continue;
            double at = time(m.group(1));
            if (at >= from && at <= to) out.add(String.format(Locale.ROOT, "gc\t%.2f\t%s\t%s", (at - from) / 1e3, said, alive.getOrDefault(m.group(2), "")));
        }
        return out;
    }

    private static double time(String stamp) {
        return java.time.OffsetDateTime.parse(stamp, java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSZ")).toInstant().toEpochMilli();
    }

    /** One array of half a region of the heap begins a whole cycle of the collector; a region is 1 to 4 MB with the heaps players have. */
    private static final long LARGE = 1 << 19;

    /** Innermost two of ours, what runs inside them, and the two outermost: who asked for it. */
    private static String stack(RecordedStackTrace trace) {
        List<String> ours = new ArrayList<>();
        String top = null, game = null;
        for (RecordedFrame f : trace.getFrames()) {
            if (f.getMethod() == null || f.getMethod().getType() == null) continue;
            String type = f.getMethod().getType().getName(), name = shorter(f);
            if (top == null) top = name;
            if (type.startsWith("ua.zentix.")) { if (!ours.contains(name) && !name.startsWith("0x") && !(type.endsWith(".IncomingClient") && !ours.isEmpty())) ours.add(name); }
            else if (ours.isEmpty() && game == null && (type.startsWith("net.minecraft.") || type.startsWith("net.caffeinemc."))) game = name;
        }
        String inside = game == null || game.equals(top) ? top : game + " > " + top;
        int n = ours.size();
        String who = n <= 4 ? String.join(" < ", ours) : ours.get(0) + " < " + ours.get(1) + " < .. < " + ours.get(n - 2) + " < " + ours.get(n - 1);
        return ours.isEmpty() ? "game: " + inside : who + (ours.get(0).equals(top) ? "" : " [" + inside + "]");
    }

    public static void main(String[] a) throws Exception {
        long from = Long.parseLong(a[1]), to = Long.parseLong(a[2]);
        double ms = Double.parseDouble(a[3]);
        Map<String, double[]> cpu = new TreeMap<>(), large = new HashMap<>();
        Map<String, Double> methods = new HashMap<>(), bytes = new TreeMap<>(), makers = new HashMap<>(), whole = new HashMap<>();
        List<Long1> longest = a.length > 4 ? longest(Path.of(a[4])) : List.of();
        List<Stop> stops = a.length > 5 && Files.exists(Path.of(a[5])) ? stops(Path.of(a[5])) : List.of();
        try (RecordingFile f = new RecordingFile(Path.of(a[0]))) {
            while (f.hasMoreEvents()) {
                RecordedEvent e = f.readEvent();
                long at = e.getStartTime().toEpochMilli();
                if (at < from || at > to || e.getStackTrace() == null) continue;
                String type = e.getEventType().getName();
                if (type.equals("jdk.ExecutionSample")) {
                    String t = thread(e.getThread("sampledThread"), e.getStackTrace());
                    double when = e.getStartTime().getEpochSecond() * 1e3 + e.getStartTime().getNano() / 1e6;
                    for (Long1 x : longest) if (when >= x.from && when <= x.from + x.took && t.equals(x.kind.equals("server tick") ? "server" : "render")) { x.samples++; x.stood.merge(stack(e.getStackTrace()), 1, Integer::sum); }
                    Whose w = whose(e.getStackTrace());
                    String where = t.equals("render") ? w.tick ? "tick" : "frame" : "-", key = t + "\t" + where + "\t" + w.system;
                    double[] c = cpu.computeIfAbsent(key, k -> new double[2]);
                    c[0] += ms; if (w.driver) c[1] += ms;
                    if (!w.system.startsWith("game") && !w.system.equals("the bench itself")) methods.merge(key + "\t" + w.method, ms, Double::sum);
                } else if (type.equals("jdk.ObjectAllocationInNewTLAB") || type.equals("jdk.ObjectAllocationOutsideTLAB")) {
                    String t = thread(e.getThread(), e.getStackTrace());
                    Whose w = whose(e.getStackTrace());
                    double n = type.endsWith("InNewTLAB") ? e.getLong("tlabSize") : e.getLong("allocationSize");
                    if (e.getEventType().getName().endsWith("OutsideTLAB") && n >= LARGE) {
                        double[] d = large.computeIfAbsent(t + "\t" + e.getClass("objectClass").getName() + "\t" + stack(e.getStackTrace()), k -> new double[3]);
                        d[0]++; d[1] += n; d[2] = Math.max(d[2], n);
                    }
                    whole.merge(t, n, Double::sum);
                    bytes.merge(t + "\t" + (t.equals("render") ? w.tick ? "tick" : "frame" : "-") + "\t" + w.system, n, Double::sum);
                    if (!w.system.startsWith("game")) makers.merge(t + "\t" + w.system + "\t" + w.method + "\t" + e.getClass("objectClass").getName(), n, Double::sum);
                }
            }
        }
        if (a.length > 5 && Files.exists(Path.of(a[5]))) collections(Path.of(a[5]), from, to).forEach(System.out::println);
        large.entrySet().stream().sorted((p, q) -> Double.compare(q.getValue()[1], p.getValue()[1])).limit(30)
                .forEach(x -> System.out.printf(Locale.ROOT, "large\t%.0f\t%.1f\t%.2f\t%s%n", x.getValue()[0], x.getValue()[1] / 1048576, x.getValue()[2] / 1048576, x.getKey()));
        for (Long1 x : longest) {
            double still = 0;
            Map<String, Double> why = new TreeMap<>();
            for (Stop s : stops) {
                double both = Math.min(s.to, x.from + x.took) - Math.max(s.from, x.from);
                if (both > .05) { still += both; why.merge(s.why, both, Double::sum); }
            }
            StringBuilder names = new StringBuilder();
            why.forEach((k, v) -> names.append(names.isEmpty() ? "" : ", ").append(k).append(String.format(Locale.ROOT, " %.1f", v)));
            System.out.printf(Locale.ROOT, "long\t%s\t%.2f\t%.1f\t%.1f\t%.1f\t%s\t%s\t%.1f%n", x.kind, (x.from - from) / 1e3, x.took, x.cpu, still, names, x.pieces, x.wait);
            x.stood.entrySet().stream().sorted((p, q) -> q.getValue() - p.getValue()).limit(8).forEach(s -> System.out.printf(Locale.ROOT, "stood\t%.1f\t%s%n", x.cpu * s.getValue() / x.samples, s.getKey()));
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
