package ua.zentix.incoming.client.matter;

import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL43C;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Compute programs and textures of the engine on raw GL 4.3: Veil and Iris rewrite the game's own shaders, not these. */
final class MatterGl {
    private MatterGl() {}

    static final class Program {
        final int id; final String name;
        private final Map<String, Integer> places = new HashMap<>();

        Program(String name, String... defines) {
            this.name = name;
            StringBuilder head = new StringBuilder();
            for (String d : defines) head.append("#define ").append(d).append('\n');
            String text = source(name + ".csh");
            int line = text.indexOf('\n', text.indexOf("#version")) + 1;
            text = text.substring(0, line) + head + text.substring(line);
            int s = GL20C.glCreateShader(GL43C.GL_COMPUTE_SHADER);
            GL20C.glShaderSource(s, text); GL20C.glCompileShader(s);
            if (GL20C.glGetShaderi(s, GL20C.GL_COMPILE_STATUS) == 0) throw new IllegalStateException("matter/" + name + ": " + GL20C.glGetShaderInfoLog(s));
            id = GL20C.glCreateProgram();
            GL20C.glAttachShader(id, s); GL20C.glLinkProgram(id); GL20C.glDeleteShader(s);
            if (GL20C.glGetProgrami(id, GL20C.GL_LINK_STATUS) == 0) throw new IllegalStateException("matter/" + name + ": " + GL20C.glGetProgramInfoLog(id));
        }

        int at(String uniform) { return places.computeIfAbsent(uniform, u -> GL20C.glGetUniformLocation(id, u)); }
        void use() { GL20C.glUseProgram(id); }
        void i(String u, int v) { GL20C.glUniform1i(at(u), v); }
        void f(String u, float v) { GL20C.glUniform1f(at(u), v); }
        void f3(String u, float x, float y, float z) { GL20C.glUniform3f(at(u), x, y, z); }
        void f4(String u, float x, float y, float z, float w) { GL20C.glUniform4f(at(u), x, y, z, w); }
        void i3(String u, int x, int y, int z) { GL20C.glUniform3i(at(u), x, y, z); }
    }

    /** Programs outlive the engine: compiling them takes the frame thread too long to do again at a blast. */
    private static final Map<String, Program> PROGRAMS = new HashMap<>();

    /** The program of a file, compiled once a session. */
    static Program program(String name, String... defines) {
        return PROGRAMS.computeIfAbsent(name + String.join(";", defines), k -> new Program(name, defines));
    }

    /** Text of a shader of {@code shaders/matter} with its {@code #include name} lines replaced by the files. */
    static String source(String file) {
        try (InputStream in = MatterGl.class.getResourceAsStream("/assets/incoming/shaders/matter/" + file)) {
            if (in == null) throw new IllegalStateException("no shader matter/" + file);
            StringBuilder out = new StringBuilder();
            for (String l : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n"))
                out.append(l.startsWith("#include ") ? source(l.substring(9).trim() + ".glsl") : l + "\n");
            return out.toString();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static int picture(String vertex, String fragment) {
        int id = GL20C.glCreateProgram(); String[] files = {vertex, fragment}; int[] kinds = {GL20C.GL_VERTEX_SHADER, GL20C.GL_FRAGMENT_SHADER};
        for (int i = 0; i < 2; i++) {
            int s = GL20C.glCreateShader(kinds[i]); GL20C.glShaderSource(s, source(files[i])); GL20C.glCompileShader(s);
            if (GL20C.glGetShaderi(s, GL20C.GL_COMPILE_STATUS) == 0) throw new IllegalStateException("matter/" + files[i] + ": " + GL20C.glGetShaderInfoLog(s));
            GL20C.glAttachShader(id, s); GL20C.glDeleteShader(s);
        }
        GL20C.glLinkProgram(id);
        if (GL20C.glGetProgrami(id, GL20C.GL_LINK_STATUS) == 0) throw new IllegalStateException("matter/" + vertex + ": " + GL20C.glGetProgramInfoLog(id));
        return id;
    }

    static int volume(int format, int x, int y, int z, boolean linear) {
        int t = GL11C.glGenTextures();
        GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, t);
        GL42C.glTexStorage3D(GL12C.GL_TEXTURE_3D, 1, format, x, y, z);
        int f = linear ? GL11C.GL_LINEAR : GL11C.GL_NEAREST;
        GL11C.glTexParameteri(GL12C.GL_TEXTURE_3D, GL11C.GL_TEXTURE_MIN_FILTER, f);
        GL11C.glTexParameteri(GL12C.GL_TEXTURE_3D, GL11C.GL_TEXTURE_MAG_FILTER, f);
        for (int a : new int[]{GL11C.GL_TEXTURE_WRAP_S, GL11C.GL_TEXTURE_WRAP_T, GL12C.GL_TEXTURE_WRAP_R})
            GL11C.glTexParameteri(GL12C.GL_TEXTURE_3D, a, GL12C.GL_CLAMP_TO_EDGE);
        clear(t, format, x, y, z);
        return t;
    }

    /** A new texture holds whatever was in its memory, not-a-numbers included. */
    private static void clear(int t, int format, int x, int y, int z) {
        boolean whole = format == GL30C.GL_R16UI;
        var can = org.lwjgl.opengl.GL.getCapabilities();
        if (can.glClearTexImage != 0) {
            org.lwjgl.opengl.ARBClearTexture.glClearTexImage(t, 0, whole ? GL30C.GL_RED_INTEGER : format == R32F ? GL11C.GL_RED : GL11C.GL_RGBA,
                    whole ? GL11C.GL_UNSIGNED_SHORT : format == R32F ? GL11C.GL_FLOAT : GL11C.GL_UNSIGNED_BYTE, (java.nio.ByteBuffer) null);
            return;
        }
        java.nio.ByteBuffer none = org.lwjgl.system.MemoryUtil.memCalloc(x * y, 4);
        GL11C.glPixelStorei(GL11C.GL_UNPACK_ALIGNMENT, 1);
        for (int k = 0; k < z; k++)
            GL12C.glTexSubImage3D(GL12C.GL_TEXTURE_3D, 0, 0, 0, k, x, y, 1, whole ? GL30C.GL_RED_INTEGER : format == R32F ? GL11C.GL_RED : GL11C.GL_RGBA,
                    whole ? GL11C.GL_UNSIGNED_SHORT : format == R32F ? GL11C.GL_FLOAT : GL11C.GL_UNSIGNED_BYTE, none);
        org.lwjgl.system.MemoryUtil.memFree(none);
    }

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
        int b = GL15C.glGenBuffers();
        GL15C.glBindBuffer(target, b); GL15C.glBufferData(target, bytes, usage);
        return b;
    }

    static final int RGBA16F = GL30C.GL_RGBA16F, R32F = GL30C.GL_R32F;
}
