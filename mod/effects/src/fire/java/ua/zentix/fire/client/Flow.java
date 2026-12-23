package ua.zentix.fire.client;

import com.mojang.blaze3d.platform.GlStateManager;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL42;
import org.lwjgl.opengl.GL43;
import org.lwjgl.opengl.GL44;
import org.lwjgl.system.MemoryUtil;

/**
 * Burning gas in one box of the world, on the card: given off by burning faces, it rises by its heat, curls, goes round blocks, leans with the wind and burns
 * out (Stam's stable fluids with MacCormack for what is seen, vorticity confinement, a few Jacobi steps with the last pressure as the first guess).
 */
final class Flow {
    private static final String[] PARTS = {"curl", "advect", "div", "jacobi", "project", "fill"};
    private static final int CURL = 0, ADVECT = 1, DIV = 2, JACOBI = 3, PROJECT = 4, FILL = 5, PRESSURE = 10;
    /** Seconds a parcel burns; how fast it cools, 1/s; its lift, m/s² (hot gas: 1.7 g); curl; push off the face, m/s²; swelling, 1/s: tuned by the picture. */
    private static final float LIFE = .85f, COOL = 1.5f, LIFT = 17, SWIRL = 5, GUSH = 30, SWELL = 2.5f;

    /** Shared by all boxes, made with the first. */
    private static final int[] STEP = new int[PARTS.length];
    private static int draw, vao, noise;
    private static final Map<Long, Integer> NAMES = new HashMap<>();
    /** Frames after which the card is surely done with a volume: deleting one it still works on stops the frame until it is. */
    private static final int DONE = 8;
    /** Volumes given up, oldest first, with the frame of it. */
    private static final ArrayDeque<Gone> GONE = new ArrayDeque<>();
    private static long frame;

    private record Gone(long frame, int[] textures) {}

    /** Corner and size in blocks; cells in a metre; size in cells. */
    final int x0, y0, z0, bx, by, bz, fine, nx, ny, nz;
    private final int[] v, s, x;
    private final int blocks, curl;

    /** @param from the box before this one, whose gas stays where it is; it must be of the same fineness to be kept, and is given up */
    Flow(int x0, int y0, int z0, int bx, int by, int bz, int fine, @Nullable Flow from) {
        make();
        this.x0 = x0;
        this.y0 = y0;
        this.z0 = z0;
        this.bx = bx;
        this.by = by;
        this.bz = bz;
        this.fine = fine;
        nx = bx * fine;
        ny = by * fine;
        nz = bz * fine;
        v = new int[] {gas(), gas()};
        s = new int[] {gas(), gas()};
        x = new int[] {gas(), gas()};
        curl = gas();
        blocks = volume(nx, ny, nz, GL30.GL_RG8);
        if (from == null) return;
        if (from.fine == fine) {
            int[] a = {Math.max(x0, from.x0), Math.max(y0, from.y0), Math.max(z0, from.z0)};
            int[] n = {Math.min(x0 + bx, from.x0 + from.bx) - a[0], Math.min(y0 + by, from.y0 + from.by) - a[1], Math.min(z0 + bz, from.z0 + from.bz) - a[2]};
            if (n[0] > 0 && n[1] > 0 && n[2] > 0) {
                for (int[] k : new int[][] {{from.v[0], v[0]}, {from.s[0], s[0]}}) {
                    GL43.glCopyImageSubData(k[0], GL12.GL_TEXTURE_3D, 0, (a[0] - from.x0) * fine, (a[1] - from.y0) * fine, (a[2] - from.z0) * fine,
                            k[1], GL12.GL_TEXTURE_3D, 0, (a[0] - x0) * fine, (a[1] - y0) * fine, (a[2] - z0) * fine, n[0] * fine, n[1] * fine, n[2] * fine);
                }
            }
        }
        from.free();
    }

    int cells() {
        return nx * ny * nz;
    }

    void free() {
        GONE.add(new Gone(frame, new int[] {v[0], v[1], s[0], s[1], x[0], x[1], blocks, curl}));
    }

    /** Once a frame: deletes what was given up long enough ago. */
    static void sweep() {
        frame++;
        while (!GONE.isEmpty() && GONE.peek().frame <= frame - DONE) GL11.glDeleteTextures(GONE.poll().textures);
    }

    /** Deletes all that was given up, at once. */
    static void sweepAll() {
        while (!GONE.isEmpty()) GL11.glDeleteTextures(GONE.poll().textures);
    }

    /** Solid and burning, two bytes a cell, x first, then y, then z; layers {@code from..to} of z, in cells. */
    void blocks(ByteBuffer cells, int from, int to) {
        for (int k : new int[] {GL11.GL_UNPACK_ROW_LENGTH, GL11.GL_UNPACK_SKIP_ROWS, GL11.GL_UNPACK_SKIP_PIXELS, GL12.GL_UNPACK_IMAGE_HEIGHT, GL12.GL_UNPACK_SKIP_IMAGES}) GlStateManager._pixelStore(k, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 1);
        read(0, blocks);
        GL12.glTexSubImage3D(GL12.GL_TEXTURE_3D, 0, 0, 0, from, nx, ny, to - from, GL30.GL_RG, GL11.GL_UNSIGNED_BYTE, MemoryUtil.memSlice(cells, from * nx * ny * 2, (to - from) * nx * ny * 2));
        read(0, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
    }

    void step(double dt, double time, double windX, double windZ) {
        read(2, blocks);
        read(4, noise);
        read(0, v[0]);
        read(1, s[0]);
        run(CURL, dt, time, curl);
        read(3, curl);
        int p = STEP[ADVECT];
        GlStateManager._glUseProgram(p);
        GL20.glUniform3f(name(p, "wind"), (float) windX, 0, (float) windZ);
        GL20.glUniform1f(name(p, "LIFE"), LIFE);
        GL20.glUniform1f(name(p, "COOL"), COOL);
        GL20.glUniform1f(name(p, "LIFT"), LIFT);
        GL20.glUniform1f(name(p, "SWIRL"), SWIRL);
        GL20.glUniform1f(name(p, "GUSH"), GUSH);
        run(ADVECT, dt, time, v[1], s[1]);
        swap(v);
        swap(s);
        read(0, v[0]);
        read(1, s[0]);
        GlStateManager._glUseProgram(STEP[DIV]);
        GL20.glUniform1f(name(STEP[DIV], "SWELL"), SWELL);
        run(DIV, dt, time, x[1]);
        swap(x);
        for (int i = 0; i < PRESSURE; i++) {
            read(3, x[0]);
            run(JACOBI, dt, time, x[1]);
            swap(x);
        }
        read(3, x[0]);
        run(PROJECT, dt, time, v[1]);
        swap(v);
        run(FILL, dt, time, s[1]);
        swap(s);
        done();
    }

    /**
     * To the target that is bound, colour and depth.
     *
     * @param m from places relative to the eye to the screen
     * @param behind depth of what stands there already
     */
    void draw(Matrix4f m, double eyeX, double eyeY, double eyeZ, int behind, double time) {
        read(0, v[0]);
        read(1, s[0]);
        read(4, noise);
        GlStateManager._activeTexture(GL13.GL_TEXTURE2);
        GlStateManager._bindTexture(behind);
        GlStateManager._glUseProgram(draw);
        GlStateManager._glBindVertexArray(vao);
        GL20.glUniform1f(name(draw, "t"), (float) time);
        GL20.glUniform1f(name(draw, "h"), 1f / fine);
        GL20.glUniform3f(name(draw, "org"), near(x0), near(y0), near(z0));
        GL20.glUniform3f(name(draw, "lo"), (float) (x0 - eyeX), (float) (y0 - eyeY), (float) (z0 - eyeZ));
        GL20.glUniform3f(name(draw, "size"), bx, by, bz);
        float[] all = new float[16];
        GL20.glUniformMatrix4fv(name(draw, "M"), false, m.get(all));
        GL20.glUniformMatrix4fv(name(draw, "I"), false, new Matrix4f(m).invert().get(all));
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
        GlStateManager._bindTexture(0);
        done();
        GlStateManager._glBindVertexArray(0);
    }

    private static void run(int part, double dt, double time, Flow f, int... out) {
        int p = STEP[part];
        GlStateManager._glUseProgram(p);
        GL20.glUniform3i(name(p, "N"), f.nx, f.ny, f.nz);
        GL20.glUniform1f(name(p, "dt"), (float) dt);
        GL20.glUniform1f(name(p, "t"), (float) time);
        GL20.glUniform1f(name(p, "h"), 1f / f.fine);
        GL20.glUniform3f(name(p, "org"), near(f.x0), near(f.y0), near(f.z0));
        for (int i = 0; i < out.length; i++) GL42.glBindImageTexture(i, out[i], 0, true, 0, GL15.GL_WRITE_ONLY, GL30.GL_RGBA16F);
        GL43.glDispatchCompute((f.nx + 7) / 8, (f.ny + 7) / 8, (f.nz + 7) / 8);
        GL42.glMemoryBarrier(GL42.GL_TEXTURE_FETCH_BARRIER_BIT | GL42.GL_SHADER_IMAGE_ACCESS_BARRIER_BIT | GL42.GL_TEXTURE_UPDATE_BARRIER_BIT);
    }

    private void run(int part, double dt, double time, int... out) {
        run(part, dt, time, this, out);
    }

    /** Far from the middle of the world a float has no room for parts of a metre. */
    private static float near(int v) {
        return Math.floorMod(v, 1024);
    }

    private static void done() {
        for (int i = 4; i >= 0; i--) read(i, 0);
        for (int i = 0; i < 2; i++) GL42.glBindImageTexture(i, 0, 0, true, 0, GL15.GL_WRITE_ONLY, GL30.GL_RGBA16F);
        GlStateManager._glUseProgram(0);
    }

    private static void swap(int[] a) {
        int b = a[0];
        a[0] = a[1];
        a[1] = b;
    }

    private static void read(int unit, int texture) {
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + unit);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, texture);
    }

    private static int name(int program, String n) {
        return NAMES.computeIfAbsent((long) program << 32 | n.hashCode() & 0xffffffffL, k -> GL20.glGetUniformLocation(program, n));
    }

    private int gas() {
        return volume(nx, ny, nz, GL30.GL_RGBA16F);
    }

    private static int volume(int w, int h, int d, int kind) {
        int t = GL11.glGenTextures();
        read(0, t);
        GL42.glTexStorage3D(GL12.GL_TEXTURE_3D, 1, kind, w, h, d);
        GL44.glClearTexImage(t, 0, kind == GL30.GL_RG8 ? GL30.GL_RG : kind == GL30.GL_R8 ? GL11.GL_RED : GL11.GL_RGBA, GL11.GL_FLOAT, (ByteBuffer) null);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        for (int way : new int[] {GL11.GL_TEXTURE_WRAP_S, GL11.GL_TEXTURE_WRAP_T, GL12.GL_TEXTURE_WRAP_R}) {
            GL11.glTexParameteri(GL12.GL_TEXTURE_3D, way, kind == GL30.GL_R8 ? GL11.GL_REPEAT : GL12.GL_CLAMP_TO_EDGE);
        }
        read(0, 0);
        return t;
    }

    // ---- once ----

    private static final int NOISE = 64;
    /** A fifth of a second of work: done behind the game's start, not in the frame of the first flame. */
    private static final CompletableFuture<byte[]> READY = CompletableFuture.supplyAsync(() -> noise(NOISE), Util.backgroundExecutor());

    /** Starts what can be done ahead: the class is loaded by it. */
    static void begin() {}

    /** Programs and noise for all boxes; called on the way into a world, so that the first flame costs no more than the next. */
    static void make() {
        if (vao != 0) return;
        String common = text("common.glsl");
        for (int i = 0; i < PARTS.length; i++) STEP[i] = program(shader(GL43.GL_COMPUTE_SHADER, common + text(PARTS[i] + ".glsl")));
        draw = program(shader(GL20.GL_VERTEX_SHADER, "#version 330\nvoid main(){vec2 p=vec2(gl_VertexID==1?3.:-1.,gl_VertexID==2?3.:-1.);gl_Position=vec4(p,0.,1.);}"),
                shader(GL20.GL_FRAGMENT_SHADER, text("draw.fsh")));
        int n = NOISE;
        noise = volume(n, n, n, GL30.GL_R8);
        ByteBuffer b = MemoryUtil.memAlloc(n * n * n);
        b.put(0, READY.join());
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 1);
        for (int k : new int[] {GL11.GL_UNPACK_ROW_LENGTH, GL11.GL_UNPACK_SKIP_ROWS, GL11.GL_UNPACK_SKIP_PIXELS, GL12.GL_UNPACK_IMAGE_HEIGHT, GL12.GL_UNPACK_SKIP_IMAGES}) GlStateManager._pixelStore(k, 0);
        read(0, noise);
        GL12.glTexSubImage3D(GL12.GL_TEXTURE_3D, 0, 0, 0, 0, n, n, n, GL11.GL_RED, GL11.GL_UNSIGNED_BYTE, b);
        read(0, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
        MemoryUtil.memFree(b);
        vao = GL30.glGenVertexArrays();
    }

    /** Three octaves that repeat, spread so that every value is as frequent: a threshold cuts out the share it names. */
    private static byte[] noise(int n) {
        double[] a = new double[n * n * n];
        Random r = new Random(3);
        double[] share = {.5, .3, .2};
        for (int o = 8, k = 0; k < 3; k++, o *= 2) {
            double[] g = r.doubles((long) o * o * o).toArray();
            for (int z = 0; z < n; z++) {
                for (int y = 0; y < n; y++) {
                    for (int x = 0; x < n; x++) {
                        double[] c = {(double) x * o / n, (double) y * o / n, (double) z * o / n};
                        double sum = 0;
                        for (int q = 0; q < 8; q++) {
                            double w = 1;
                            int[] at = new int[3];
                            for (int d = 0; d < 3; d++) {
                                int i = (int) c[d], up = q >> d & 1;
                                double f = c[d] - i;
                                f = f * f * (3 - 2 * f);
                                w *= up == 1 ? f : 1 - f;
                                at[d] = (i + up) % o;
                            }
                            sum += w * g[at[0] + o * (at[1] + o * at[2])];
                        }
                        a[x + n * (y + n * z)] += share[k] * sum;
                    }
                }
            }
        }
        double[] sorted = a.clone();
        Arrays.sort(sorted);
        byte[] to = new byte[a.length];
        for (int i = 0; i < a.length; i++) to[i] = (byte) (255L * Math.max(0, Arrays.binarySearch(sorted, a[i])) / a.length);
        return to;
    }

    private static String text(String file) {
        try (var in = Flow.class.getResourceAsStream("/assets/zentix_effects/flame/" + file)) {
            return new String(Objects.requireNonNull(in, file).readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static int shader(int kind, String code) {
        int k = GL20.glCreateShader(kind);
        GL20.glShaderSource(k, code);
        GL20.glCompileShader(k);
        if (GL20.glGetShaderi(k, GL20.GL_COMPILE_STATUS) == 0) throw new IllegalStateException(GL20.glGetShaderInfoLog(k));
        return k;
    }

    private static int program(int... shaders) {
        int p = GL20.glCreateProgram();
        for (int k : shaders) GL20.glAttachShader(p, k);
        GL20.glLinkProgram(p);
        if (GL20.glGetProgrami(p, GL20.GL_LINK_STATUS) == 0) throw new IllegalStateException(GL20.glGetProgramInfoLog(p));
        for (int k : shaders) GL20.glDeleteShader(k);
        return p;
    }
}
