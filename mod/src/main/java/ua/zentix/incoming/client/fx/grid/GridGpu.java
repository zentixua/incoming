package ua.zentix.incoming.client.fx.grid;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL42;
import org.lwjgl.opengl.GL43;
import org.lwjgl.system.MemoryUtil;
import ua.zentix.incoming.Incoming;

/**
 * GPU side of probe P1 "matter grid" (GL 4.3 compute, {@code shaders/grid}): the brick pool (two RGBA16F atlases of
 * {@link #SLOTS} 16^3 bricks, soot, fine and coarse extinction), each slot's solid cells, per-pass flags (matter and the
 * faces it is near), the kernels (transport, deposit, coarsen, zero) and their counters. Every strike's grid lives in the
 * same pool with its own slots ({@link GridProbe}). Render thread only; raw GL, nothing tracked by {@code GlStateManager}
 * stays bound.
 */
public final class GridGpu {
    private GridGpu() {}

    /** Atlas of 16 x 16 x 16 bricks: 4096 slots, 256^3 texels per copy (134 MB per copy). */
    public static final int SLOTS = 4096, ATLAS = 256;
    /** Words of one slot's solid mask (one bit per cell). */
    static final int SOLID_WORDS = 128;

    static boolean failed, ready;
    static int transport, deposit, coarsen, zero;
    /** The pool's two copies. */
    public static final int[] POOL = new int[2];
    static int solidBuf, workBuf, blobBuf, listBuf, mapBuf, counterBuf;
    static final int[] FLAGS = new int[3];
    static final ArrayDeque<Integer> FREE = new ArrayDeque<>();
    /** Counters read back once a second: stepped bricks, lost and clamped extinction (1e-6 m^2, rounded up per work item: 0 means none). */
    static long steppedBricks, lostMilli, clampedMilli;

    /** Whether the GPU can run the probe (GL 4.3 compute and storage buffers); initialises once. */
    public static boolean ensure() {
        if (ready) return true;
        if (failed) return false;
        try {
            if (!GL.getCapabilities().OpenGL43) throw new IllegalStateException("needs OpenGL 4.3 (compute shaders)");
            String flow = text("flow.glsl");
            transport = compute("transport.comp", flow);
            deposit = compute("deposit.comp", flow);
            coarsen = compute("coarsen.comp", flow);
            zero = compute("zero.comp", flow);
            for (int i = 0; i < 2; i++) {
                POOL[i] = GL11.glGenTextures();
                GL11.glBindTexture(GL12.GL_TEXTURE_3D, POOL[i]);
                GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
                for (int p : new int[] {GL11.GL_TEXTURE_WRAP_S, GL11.GL_TEXTURE_WRAP_T, GL12.GL_TEXTURE_WRAP_R})
                    GL11.glTexParameteri(GL12.GL_TEXTURE_3D, p, GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
                GL42.glTexStorage3D(GL12.GL_TEXTURE_3D, 1, GL30.GL_RGBA16F, ATLAS, ATLAS, ATLAS);
                GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
            }
            solidBuf = buffer((long) SLOTS * SOLID_WORDS * 4);
            for (int i = 0; i < 3; i++) FLAGS[i] = buffer(SLOTS * 4L);
            workBuf = buffer(SLOTS * 32L);
            blobBuf = buffer(1 << 16);
            listBuf = buffer(1 << 16);
            mapBuf = buffer(1 << 16);
            counterBuf = buffer(16);
            for (int s = 0; s < SLOTS; s++) FREE.add(s);
            // every slot empty once (a storage texture starts undefined)
            int[] all = new int[SLOTS];
            for (int s = 0; s < SLOTS; s++) all[s] = s;
            zeroSlots(all, SLOTS);
            ready = true;
            Incoming.LOG.info("[smoke-grid] GPU ready: {} {}", GL11.glGetString(GL11.GL_RENDERER), GL11.glGetString(GL11.GL_VERSION));
            return true;
        } catch (RuntimeException | IOException e) {
            failed = true;
            Incoming.LOG.error("[smoke-grid] GPU init failed, grid probe off", e);
            return false;
        }
    }

    public static boolean failed() {
        return failed;
    }

    static int free() {
        return FREE.size();
    }

    /** A free slot with its solid mask uploaded, or -1 when the pool is full. */
    static int allocate(int[] solidMask) {
        Integer s = FREE.poll();
        if (s == null) return -1;
        IntBuffer b = MemoryUtil.memAllocInt(SOLID_WORDS);
        b.put(solidMask).flip();
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, solidBuf);
        GL15.glBufferSubData(GL43.GL_SHADER_STORAGE_BUFFER, (long) s * SOLID_WORDS * 4, b);
        MemoryUtil.memFree(b);
        IntBuffer z = MemoryUtil.memCallocInt(1);
        for (int f : FLAGS) {
            GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, f);
            GL15.glBufferSubData(GL43.GL_SHADER_STORAGE_BUFFER, s * 4L, z);
        }
        MemoryUtil.memFree(z);
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, 0);
        return s;
    }

    /** Frees slots (emptied first, so a free slot is always empty in both copies). */
    static void release(int[] slots, int n) {
        if (n == 0) return;
        zeroSlots(slots, n);
        for (int i = 0; i < n; i++) FREE.add(slots[i]);
    }

    static void zeroSlots(int[] slots, int n) {
        for (int at = 0; at < n; at += SLOTS) {
            int m = Math.min(SLOTS, n - at);
            IntBuffer b = MemoryUtil.memAllocInt(m);
            b.put(slots, at, m).flip();
            upload(workBuf, b);
            MemoryUtil.memFree(b);
            GL20.glUseProgram(zero);
            GL42.glBindImageTexture(0, POOL[0], 0, true, 0, GL15.GL_WRITE_ONLY, GL30.GL_RGBA16F);
            GL42.glBindImageTexture(1, POOL[1], 0, true, 0, GL15.GL_WRITE_ONLY, GL30.GL_RGBA16F);
            GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, 2, workBuf);
            GL20.glUniform1i(GL20.glGetUniformLocation(zero, "Count"), m);
            GL43.glDispatchCompute(m, 1, 1);
        }
        barrier();
    }

    static void barrier() {
        GL42.glMemoryBarrier(GL42.GL_SHADER_IMAGE_ACCESS_BARRIER_BIT | GL43.GL_SHADER_STORAGE_BARRIER_BIT | GL42.GL_TEXTURE_FETCH_BARRIER_BIT
                | GL42.GL_BUFFER_UPDATE_BARRIER_BIT);
    }

    /** Uploads ints into a storage buffer, growing it as needed. */
    static void upload(int buf, IntBuffer data) {
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, buf);
        long size = GL15.glGetBufferParameteri(GL43.GL_SHADER_STORAGE_BUFFER, GL15.GL_BUFFER_SIZE);
        long need = (long) data.remaining() * 4;
        if (need > size) GL15.glBufferData(GL43.GL_SHADER_STORAGE_BUFFER, Math.max(need, size * 2), GL15.GL_DYNAMIC_DRAW);
        GL15.glBufferSubData(GL43.GL_SHADER_STORAGE_BUFFER, 0, data);
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, 0);
    }

    static void upload(int buf, java.nio.FloatBuffer data) {
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, buf);
        long size = GL15.glGetBufferParameteri(GL43.GL_SHADER_STORAGE_BUFFER, GL15.GL_BUFFER_SIZE);
        long need = (long) data.remaining() * 4;
        if (need > size) GL15.glBufferData(GL43.GL_SHADER_STORAGE_BUFFER, Math.max(need, size * 2), GL15.GL_DYNAMIC_DRAW);
        GL15.glBufferSubData(GL43.GL_SHADER_STORAGE_BUFFER, 0, data);
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, 0);
    }

    /** Reads one flags buffer whole (a synchronous readback: the CPU's brick allocation needs it each step). */
    static void readFlags(int which, int[] out) {
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, FLAGS[which]);
        GL15.glGetBufferSubData(GL43.GL_SHADER_STORAGE_BUFFER, 0, out);
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, 0);
    }

    /** Adds the counters since the last read (stepped bricks, lost, clamped) to the totals and zeroes them on the GPU. */
    static void readCounters() {
        int[] c = new int[4];
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, counterBuf);
        GL15.glGetBufferSubData(GL43.GL_SHADER_STORAGE_BUFFER, 0, c);
        GL15.glBufferSubData(GL43.GL_SHADER_STORAGE_BUFFER, 0, new int[4]);
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, 0);
        steppedBricks += Integer.toUnsignedLong(c[0]);
        lostMilli += Integer.toUnsignedLong(c[1]);
        clampedMilli += Integer.toUnsignedLong(c[2]);
    }

    private static int buffer(long bytes) {
        int b = GL15.glGenBuffers();
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, b);
        GL15.glBufferData(GL43.GL_SHADER_STORAGE_BUFFER, bytes, GL15.GL_DYNAMIC_DRAW);
        ByteBuffer z = MemoryUtil.memCalloc((int) Math.min(bytes, Integer.MAX_VALUE));
        GL15.glBufferSubData(GL43.GL_SHADER_STORAGE_BUFFER, 0, z);
        MemoryUtil.memFree(z);
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, 0);
        return b;
    }

    static String text(String name) throws IOException {
        try (InputStream in = GridGpu.class.getResourceAsStream("/assets/incoming/shaders/grid/" + name)) {
            if (in == null) throw new IOException("missing grid shader " + name);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static int compute(String name, String flow) throws IOException {
        String src = text(name).replace("#include flow", flow);
        int s = GL20.glCreateShader(GL43.GL_COMPUTE_SHADER);
        GL20.glShaderSource(s, src);
        GL20.glCompileShader(s);
        if (GL20.glGetShaderi(s, GL20.GL_COMPILE_STATUS) == 0) throw new IllegalStateException("compile " + name + ": " + GL20.glGetShaderInfoLog(s));
        int p = GL20.glCreateProgram();
        GL20.glAttachShader(p, s);
        GL20.glLinkProgram(p);
        if (GL20.glGetProgrami(p, GL20.GL_LINK_STATUS) == 0) throw new IllegalStateException("link " + name + ": " + GL20.glGetProgramInfoLog(p));
        GL20.glDeleteShader(s);
        return p;
    }
}
