package ua.zentix.matter;

import org.lwjgl.opengl.ARBParallelShaderCompile;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.KHRParallelShaderCompile;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Compute programs and textures of the engine on raw GL 4.3: Veil and Iris rewrite the game's own shaders, not these. */
final class MatterGl {
    private MatterGl() {}

    /** What the engine holds on the card: textures and buffers by name, bytes. A name not in them is another's by now and is never deleted. */
    private static final Map<Integer, Long> TEXTURES = new HashMap<>(), BUFFERS = new HashMap<>();
    private static final java.util.Set<Integer> PROGRAMS = new java.util.HashSet<>();

    /** Bytes of the textures and buffers held now. */
    static long held() { long sum = 0; for (long b : TEXTURES.values()) sum += b; for (long b : BUFFERS.values()) sum += b; return sum; }

    static int texel(int format) {
        return switch (format) {
            case GL30C.GL_RGBA32F -> 16;
            case GL30C.GL_RGBA16F, GL11C.GL_RGBA16 -> 8;
            case GL30C.GL_R16UI, GL30C.GL_R16F -> 2;
            case GL30C.GL_R8 -> 1;
            case GL30C.GL_RG8 -> 2;
            case GL30C.GL_R32F, GL30C.GL_RG16F, GL11C.GL_RGBA8 -> 4;
            default -> throw new IllegalArgumentException("format " + format);
        };
    }

    static int texture(int t, int format, long texels) { TEXTURES.put(t, texels * texel(format)); return t; }
    static void free(int... textures) { for (int t : textures) if (TEXTURES.remove(t) != null) GL11C.glDeleteTextures(t); }
    static void freeBuffers(int... buffers) { for (int b : buffers) if (BUFFERS.remove(b) != null) GL15C.glDeleteBuffers(b); }

    /** Volumes made ahead for {@link #volume}, and pictures for {@link #flat} (depth 0), by format and size: the driver takes in the memory of a whole engine for 10 to 20 ms. */
    private static final Map<List<Integer>, java.util.ArrayDeque<Integer>> SPARE = new HashMap<>();

    /** Makes one of the volumes {@code of} (format, x, y, z) ahead; false: all are there. */
    static boolean stock(int[][] of) {
        Map<List<Integer>, Integer> met = new HashMap<>();
        for (int[] v : of) {
            List<Integer> k = List.of(v[0], v[1], v[2], v[3]); java.util.ArrayDeque<Integer> have = SPARE.computeIfAbsent(k, x -> new java.util.ArrayDeque<>());
            if (met.merge(k, 1, Integer::sum) > have.size()) { have.add(v[3] == 0 ? sheet(v[0], v[1], v[2]) : empty(v[0], v[1], v[2], v[3])); return true; }
        }
        return false;
    }

    /** Frees what was made ahead and never taken. */
    static boolean stocked() { return SPARE.values().stream().anyMatch(l -> !l.isEmpty()); }

    static void unstock() { for (var l : SPARE.values()) for (int t : l) free(t); SPARE.clear(); }

    /** Frees what was made ahead of {@code of}: it is of a size nobody will ask for. */
    static void unstock(int[][] of) { for (int[] v : of) { var l = SPARE.remove(List.of(v[0], v[1], v[2], v[3])); if (l != null) for (int t : l) free(t); } }

    private static int sheet(int format, int w, int h) {
        int t = texture(GL11C.glGenTextures(), format, (long) w * h); MatterCalls.first("picture"); GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, t); GL42C.glTexStorage2D(GL11C.GL_TEXTURE_2D, 1, format, w, h); return t;
    }

    /** A picture, bound: one made ahead, else a new one. What is in it is anybody's. */
    static int flat(int format, int w, int h) { java.util.ArrayDeque<Integer> made = SPARE.get(List.of(format, w, h, 0)); int t = made == null || made.isEmpty() ? sheet(format, w, h) : made.poll(); GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, t); return t; }

    private static int empty(int format, int x, int y, int z) {
        int t = texture(GL11C.glGenTextures(), format, (long) x * y * z); MatterCalls.first("volume"); GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, t);
        GL42C.glTexStorage3D(GL12C.GL_TEXTURE_3D, 1, format, x, y, z); wipe(t, format, x, y, z); return t;
    }

    /** Everything at once, what a constructor that failed half way left included. */
    static void freeAll() {
        freeMemory(); for (int p : PROGRAMS) GL20C.glDeleteProgram(p);
        PROGRAMS.clear(); KEPT.clear(); DRAWERS.clear(); FIRSTS.forget(); used = null;
    }

    /** The textures and buffers alone; the programs stay. */
    static void freeMemory() {
        for (int t : TEXTURES.keySet()) GL11C.glDeleteTextures(t);
        for (int b : BUFFERS.keySet()) GL15C.glDeleteBuffers(b);
        TEXTURES.clear(); BUFFERS.clear(); SPARE.clear();
    }

    /** Errors others left behind are not the engine's. */
    static void forgetErrors() { for (int i = 0; i < 64 && GL11C.glGetError() != 0; i++) ; }

    /** A volume the card had no memory for stays without storage and says so only here. */
    static void check(String what) {
        int e = GL11C.glGetError();
        if (e != 0) throw new IllegalStateException(what + ": " + (e == GL11C.GL_OUT_OF_MEMORY ? "the graphics card is out of memory" : "GL error 0x" + Integer.toHexString(e)) + ", " + (held() >> 20) + " MB held");
    }

    /** A call that made a program and held its thread for longer than this, ns, is told in the log. */
    static final long HELD = 50_000_000;

    /** What {@code call} for {@code program} took since {@code from}; now, ns. */
    private static long told(String program, String call, long from) {
        long now = System.nanoTime(); if (now - from > HELD) Matter.LOG.info("[matter] {} of {} held {} for {} ms", call, program, Thread.currentThread().getName(), (now - from) / 1_000_000);
        return now;
    }

    static final class Program {
        final int id; final String name, key;
        private final Map<String, Integer> places = new HashMap<>();

        Program(String name, String... defines) {
            this.name = name; key = key(name, defines);
            StringBuilder head = new StringBuilder();
            for (String d : defines) head.append("#define ").append(d.replace("_", " ")).append('\n');
            String text = source(name + ".csh");
            int line = text.indexOf('\n', text.indexOf("#version")) + 1;
            text = text.substring(0, line) + head + text.substring(line);
            given = System.nanoTime(); shader = GL20C.glCreateShader(GL43C.GL_COMPUTE_SHADER);
            GL20C.glShaderSource(shader, text); long t = told(key, "source", given); GL20C.glCompileShader(shader); t = told(key, "compile", t);
            id = GL20C.glCreateProgram(); PROGRAMS.add(id);
            GL20C.glAttachShader(id, shader); GL20C.glLinkProgram(id); t = told(key, "link", t); GL20C.glDeleteShader(shader); told(key, "delete of the shader", t);       // it goes with the program
            if (!apart()) whole();
        }

        /** Its shader until the driver's word on it was heard, then 0. */
        private int shader;
        private final long given;

        /** Hears whether it was made, and waits for the driver where that is still at it. */
        private void whole() {
            if (shader == 0) return;
            int s = shader; shader = 0; long t = System.nanoTime(); int compiled = GL20C.glGetShaderi(s, GL20C.GL_COMPILE_STATUS); t = told(key, "compile status", t); int linked = GL20C.glGetProgrami(id, GL20C.GL_LINK_STATUS); told(key, "link status", t);
            if (compiled == 0) throw new IllegalStateException("matter/" + name + ": " + GL20C.glGetShaderInfoLog(s));
            if (linked == 0) throw new IllegalStateException("matter/" + name + ": " + GL20C.glGetProgramInfoLog(id));
            long now = System.nanoTime() - given; if (now > took) { took = now; slowest = key; }
        }

        /** After this, ns, it is waited for: a driver may never say that it has done. */
        private static final long ENOUGH = 180_000_000_000L;

        /** Whether the driver has done with it; asks without waiting. */
        private boolean there() {
            if (shader != 0 && apart() && System.nanoTime() - given < ENOUGH) {
                long t = System.nanoTime(); int has = GL20C.glGetProgrami(id, KHRParallelShaderCompile.GL_COMPLETION_STATUS_KHR); told(key, "completion status", t); if (has == 0) return false;
            }
            whole(); return true;
        }

        int at(String uniform) { whole(); return places.computeIfAbsent(uniform, u -> GL20C.glGetUniformLocation(id, u)); }
        void use() { whole(); GL20C.glUseProgram(id); used = this; }
        void i(String u, int v) { GL20C.glUniform1i(at(u), v); }
        void f(String u, float v) { GL20C.glUniform1f(at(u), v); }
        void f2(String u, float x, float y) { GL20C.glUniform2f(at(u), x, y); }
        void f3(String u, float x, float y, float z) { GL20C.glUniform3f(at(u), x, y, z); }
        void f4(String u, float x, float y, float z, float w) { GL20C.glUniform4f(at(u), x, y, z, w); }
        void i3(String u, int x, int y, int z) { GL20C.glUniform3i(at(u), x, y, z); }
    }

    /** Programs outlive the engine: compiling them takes the frame thread too long to do again at an event. */
    private static final Map<String, Program> KEPT = new HashMap<>();

    /** How long the driver was at the program it took longest over, ns, as far as was looked. */
    private static long took;
    private static String slowest = "";

    private static @org.jetbrains.annotations.Nullable Boolean apart;

    /** Whether the driver compiles on threads of its own and says without a wait when it has done; else a program is waited for as it is made. */
    static boolean apart() {
        if (apart == null) {
            var can = org.lwjgl.opengl.GL.getCapabilities(); apart = can.GL_KHR_parallel_shader_compile || can.GL_ARB_parallel_shader_compile;
            // as many threads as it likes, which is what it begins with by the standard
            if (can.GL_KHR_parallel_shader_compile) KHRParallelShaderCompile.glMaxShaderCompilerThreadsKHR(-1); else if (apart) ARBParallelShaderCompile.glMaxShaderCompilerThreadsARB(-1);
        }
        return apart;
    }

    /** Programs the driver is still at, as far as is known: once a call has held the thread the others are asked another time. */
    static int coming() {
        int n = 0; long from = System.nanoTime();
        for (Program p : KEPT.values()) if (p.shader != 0 && (System.nanoTime() - from > Handing.TURN || !p.there())) n++;
        return n;
    }

    /** For the log. */
    static String compiled() { return String.format(java.util.Locale.ROOT, "%d programs %s, the longest %.1f s (%s)", KEPT.size() + DRAWERS.size(), apart() ? "by the driver's own threads" : "one at a time", took / 1e9, slowest); }

    /** The program of a file, given to the driver once a session. It is waited for where it is used before the driver has done. */
    static Program program(String name, String... defines) {
        return KEPT.computeIfAbsent(key(name, defines), k -> new Program(name, defines));
    }

    private static String key(String name, String... defines) { return defines.length == 0 ? name : name + ":" + String.join(";", defines); }

    static final Firsts FIRSTS = new Firsts();
    private static @org.jetbrains.annotations.Nullable Program used;

    /** Runs the program in use over so many groups. */
    static void run(int x, int y, int z) {
        if (x <= 0 || y <= 0 || z <= 0) return;
        boolean fresh = used != null && !FIRSTS.met(used.key); if (used != null && !FIRSTS.may(used.key)) return;
        named(used == null ? null : used.name); if (runs != null && used != null) runs.accept(used);
        long t = fresh ? System.nanoTime() : 0; GL43C.glDispatchCompute(x, y, z); if (fresh) told(used.key, "first run", t);
    }

    /** The same over as many groups as the card has written into {@code buffer} at {@code offset}, bytes. */
    static void run(int buffer, long offset) {
        boolean fresh = used != null && !FIRSTS.met(used.key); if (used != null && !FIRSTS.may(used.key)) return;
        named(used == null ? null : used.name); if (runs != null && used != null) runs.accept(used);
        long t = fresh ? System.nanoTime() : 0; GL15C.glBindBuffer(GL43C.GL_DISPATCH_INDIRECT_BUFFER, buffer); GL43C.glDispatchComputeIndirect(offset); GL15C.glBindBuffer(GL43C.GL_DISPATCH_INDIRECT_BUFFER, 0); if (fresh) told(used.key, "first run", t);
    }

    /** Checks: hears of every program about to run ({@code Bound}, matterLab); null in the game. */
    static @org.jetbrains.annotations.Nullable java.util.function.Consumer<Program> runs;
    static boolean ours(int name, boolean buffer) { return (buffer ? BUFFERS : TEXTURES).containsKey(name); }

    /** What these programs are for is not done here: the rehearsal is not to wait for their first run. */
    static void without(Program... programs) { for (Program p : programs) FIRSTS.without(p.key); }

    /** The programs that are there and never ran. */
    static List<String> strangers() { return java.util.stream.Stream.concat(KEPT.keySet().stream(), DRAWERS.keySet().stream()).filter(k -> !FIRSTS.met(k)).sorted().toList(); }

    /** Text of a shader of {@code assets/matter/shaders} with its {@code #include name} lines replaced by the files. */
    static String source(String file) {
        try (InputStream in = MatterGl.class.getResourceAsStream("/assets/matter/shaders/" + file)) {
            if (in == null) throw new IllegalStateException("no shader matter/" + file);
            StringBuilder out = new StringBuilder();
            for (String l : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n"))
                out.append(l.startsWith("#include ") ? source(l.substring(9).trim() + ".glsl") : l + "\n");
            return out.toString();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Programs that draw, by name; as the others compiled once a session, and rehearsed. */
    private static final Map<String, Integer> DRAWERS = new HashMap<>();
    static int drawer(String name) { return DRAWERS.getOrDefault(name, 0); }

    static int picture(String name, String vertex, String fragment) {
        long from = System.nanoTime(); int id = GL20C.glCreateProgram(); PROGRAMS.add(id); String[] files = {vertex, fragment}; int[] kinds = {GL20C.GL_VERTEX_SHADER, GL20C.GL_FRAGMENT_SHADER};
        for (int i = 0; i < 2; i++) {
            int s = GL20C.glCreateShader(kinds[i]); GL20C.glShaderSource(s, source(files[i])); GL20C.glCompileShader(s);
            if (GL20C.glGetShaderi(s, GL20C.GL_COMPILE_STATUS) == 0) throw new IllegalStateException("matter/" + files[i] + ": " + GL20C.glGetShaderInfoLog(s));
            GL20C.glAttachShader(id, s); GL20C.glDeleteShader(s);
        }
        GL20C.glLinkProgram(id);
        if (GL20C.glGetProgrami(id, GL20C.GL_LINK_STATUS) == 0) throw new IllegalStateException("matter/" + vertex + ": " + GL20C.glGetProgramInfoLog(id));
        told(name, "all", from); DRAWERS.put(name, id); return id;
    }

    static int volume(int format, int x, int y, int z, boolean linear) {
        java.util.ArrayDeque<Integer> made = SPARE.get(List.of(format, x, y, z)); int t = made == null || made.isEmpty() ? empty(format, x, y, z) : made.poll();
        GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, t);
        int f = linear ? GL11C.GL_LINEAR : GL11C.GL_NEAREST;
        GL11C.glTexParameteri(GL12C.GL_TEXTURE_3D, GL11C.GL_TEXTURE_MIN_FILTER, f);
        GL11C.glTexParameteri(GL12C.GL_TEXTURE_3D, GL11C.GL_TEXTURE_MAG_FILTER, f);
        for (int a : new int[]{GL11C.GL_TEXTURE_WRAP_S, GL11C.GL_TEXTURE_WRAP_T, GL12C.GL_TEXTURE_WRAP_R})
            GL11C.glTexParameteri(GL12C.GL_TEXTURE_3D, a, GL12C.GL_CLAMP_TO_EDGE);
        return t;
    }

    /** Fills a volume with nothing: a new one holds whatever was in its memory, not-a-numbers included. */
    static void wipe(int t, int format, int x, int y, int z) {
        boolean whole = format == GL30C.GL_R16UI;
        var can = org.lwjgl.opengl.GL.getCapabilities();
        if (can.glClearTexImage != 0) {
            org.lwjgl.opengl.ARBClearTexture.glClearTexImage(t, 0, whole ? GL30C.GL_RED_INTEGER : format == R32F ? GL11C.GL_RED : GL11C.GL_RGBA,
                    whole ? GL11C.GL_UNSIGNED_SHORT : format == R32F ? GL11C.GL_FLOAT : GL11C.GL_UNSIGNED_BYTE, (java.nio.ByteBuffer) null);
            return;
        }
        GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, t);
        java.nio.ByteBuffer none = org.lwjgl.system.MemoryUtil.memCalloc(x * y, 4);
        GL11C.glPixelStorei(GL11C.GL_UNPACK_ALIGNMENT, 1);
        for (int k = 0; k < z; k++)
            GL12C.glTexSubImage3D(GL12C.GL_TEXTURE_3D, 0, 0, 0, k, x, y, 1, whole ? GL30C.GL_RED_INTEGER : format == R32F ? GL11C.GL_RED : GL11C.GL_RGBA,
                    whole ? GL11C.GL_UNSIGNED_SHORT : format == R32F ? GL11C.GL_FLOAT : GL11C.GL_UNSIGNED_BYTE, none);
        org.lwjgl.system.MemoryUtil.memFree(none);
    }

    /** Layers of maps, for a unit. */
    static void reads(int unit, int array) { GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + unit); GL11C.glBindTexture(GL30C.GL_TEXTURE_2D_ARRAY, array); }
    static void read(int unit, int texture) {
        GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + unit);
        GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, texture);
    }

    static void write(int unit, int texture, int format) {
        GL42C.glBindImageTexture(unit, texture, 0, true, 0, GL15C.GL_READ_WRITE, format);
    }

    static void barrier() {
        GL42C.glMemoryBarrier(GL42C.GL_SHADER_IMAGE_ACCESS_BARRIER_BIT | GL42C.GL_TEXTURE_FETCH_BARRIER_BIT);
    }

    static int buffer(int target, long bytes, int usage) {
        int b = GL15C.glGenBuffers(); buffer(b, target, bytes, usage); return b;
    }

    /**
     * Gives a buffer new storage, all of it 0: it would hold whatever was in its memory. The first bricks are lit before a frame has counted its fires,
     * and a count left there by someone else kept the card busy for seconds until the driver stopped it (Xid 109).
     */
    static void buffer(int b, int target, long bytes, int usage) {
        MatterCalls.first("buffer"); GL15C.glBindBuffer(target, b); GL15C.glBufferData(target, bytes, usage); BUFFERS.put(b, bytes);
        GL43C.glClearBufferData(target, GL30C.GL_R32UI, GL30C.GL_RED_INTEGER, GL11C.GL_UNSIGNED_INT, (java.nio.ByteBuffer) null);
    }

    static final int RGBA16F = GL30C.GL_RGBA16F, R32F = GL30C.GL_R32F;

    /** Checks: the card's time by pass, from its own stamps between the passes; nothing waits for the card until {@link #sum}. */
    static final class Watch {
        private final List<Integer> stamps = new ArrayList<>(), idle = new ArrayList<>(); private final List<String> names = new ArrayList<>();

        /** What the card did since the last stamp was {@code pass}; null: nobody's, a beginning. */
        void mark(@org.jetbrains.annotations.Nullable String pass) {
            int q = idle.isEmpty() ? GL15C.glGenQueries() : idle.removeLast();
            GL33C.glQueryCounter(q, GL33C.GL_TIMESTAMP); stamps.add(q); names.add(pass);
        }

        private static final String FRAME = "|";

        /** A frame ends here, for {@link #frames}. */
        void frame() { mark(FRAME); }

        /** Milliseconds by pass since the last call; waits for the card. */
        Map<String, Double> sum() { return frames().stream().reduce(new java.util.TreeMap<>(), (a, b) -> { b.forEach((k, v) -> a.merge(k, v, Double::sum)); return a; }); }

        /** The same for each frame ended since. */
        List<Map<String, Double>> frames() {
            List<Map<String, Double>> all = new ArrayList<>(); Map<String, Double> r = new java.util.TreeMap<>(); all.add(r); long was = 0;
            for (int i = 0; i < stamps.size(); i++) {
                long now = GL33C.glGetQueryObjectui64(stamps.get(i), GL15C.GL_QUERY_RESULT);
                if (FRAME.equals(names.get(i))) { if (i < stamps.size() - 1) all.add(r = new java.util.TreeMap<>()); was = now; continue; }
                if (names.get(i) != null) r.merge(names.get(i), (now - was) / 1e6, Double::sum);
                was = now;
            }
            idle.addAll(stamps); stamps.clear(); names.clear(); return all;
        }
    }

    /** Checks ({@code -Dmatter.names=true}): a program's runs in a row are a named group, for a tool that looks at the card's work from outside (tools/nsight.sh). */
    private static final boolean NAMES = Boolean.getBoolean("matter.names");
    private static @org.jetbrains.annotations.Nullable String named;

    /** What the card is given from here on is {@code name}'s; null: nobody's. */
    static void named(@org.jetbrains.annotations.Nullable String name) {
        if (!NAMES || java.util.Objects.equals(name, named)) return;
        if (named != null) GL43C.glPopDebugGroup();
        named = name; if (name != null) GL43C.glPushDebugGroup(GL43C.GL_DEBUG_SOURCE_APPLICATION, 0, "matter " + name);
    }

    /** The watch in force; null in the game. */
    static @org.jetbrains.annotations.Nullable Watch watch;

    static void mark(@org.jetbrains.annotations.Nullable String pass) { named(null); MatterCalls.mark(pass); if (watch != null) watch.mark(pass); }
}
