package ua.zentix.incoming.client.fx.layer;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL42;
import org.lwjgl.opengl.GL43;
import org.lwjgl.opengl.GL44;
import org.lwjgl.system.MemoryUtil;
import ua.zentix.incoming.Incoming;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Not to be merged: which way of giving the sheet to the card keeps it whole on NVIDIA 595.84, in numbers in the log ("[sheet]"). */
final class SheetTrial {
    private SheetTrial() {}
    private static final int W = FxAtlas.WIDTH, H = FxAtlas.HEIGHT, L = FxAtlas.MIPS;
    static final String[] WAYS = {"as", "clear", "ones", "storage", "storageclear", "pbo", "whole", "twice", "strips", "compute"};
    static final String HOW = System.getenv().getOrDefault("INCOMING_SHEET", "as");
    private static int[][] truth; private static int live, checks; private static long next;

    /** The live sheet, given the way INCOMING_SHEET names. */
    static int live(int id, NativeImage[] levels) {
        if (HOW.equals("speck")) for (int l = 0; l < levels.length; l++) for (int y = 0; y < H >> l; y += 8) for (int x = 0; x < W >> l; x += 8) if (levels[l].getPixelRGBA(x, y) == 0) levels[l].setPixelRGBA(x, y, 1);
        truth = new int[levels.length][];
        for (int l = 0; l < levels.length; l++) truth[l] = levels[l].getPixelsRGBA();
        Incoming.LOG.info("[sheet] {} | {} | live sheet: {}", GL11.glGetString(GL11.GL_RENDERER), GL11.glGetString(GL11.GL_VERSION), HOW);
        try { for (String w : new String[]{"as"}) { dirty(); int t = give(TextureUtil.generateTextureId(), w, levels); tell("trial " + w, t); GL11.glDeleteTextures(t); } } catch (RuntimeException x) { Incoming.LOG.error("[sheet] trial", x); }
        dirty(); live = give(id < 0 ? TextureUtil.generateTextureId() : id, HOW, levels); tell("live " + HOW, live); checks = 0; next = System.nanoTime() + 5_000_000_000L;
        return live;
    }

    /** The live sheet again, some seconds apart: whether it goes bad later. */
    static void again() {
        if (truth == null || checks >= 12 || System.nanoTime() < next) return;
        checks++; next = System.nanoTime() + (checks < 6 ? 5_000_000_000L : 20_000_000_000L); tell("live again " + checks, live);
    }

    /** Memory of the size the sheet takes, left full of what is no zero. */
    private static void dirty() {
        int[] t = new int[4]; IntBuffer b = MemoryUtil.memAllocInt(W * H); for (int i = 0; i < W * H; i++) b.put(i, 0xC0000000 | (i * 0x9E3779B1) >>> 8 | 0x404040);
        for (int i = 0; i < t.length; i++) { t[i] = GL11.glGenTextures(); bind(t[i]); TextureUtil.prepareImage(t[i], L, W, H); store(); GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, W, H, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, b); }
        MemoryUtil.memFree(b); GL11.glFinish(); for (int x : t) GL11.glDeleteTextures(x); GL11.glFinish();
    }

    /** The game's cache of what is bound knows nothing of names deleted and given again here. */
    private static void bind(int id) { com.mojang.blaze3d.platform.GlStateManager._bindTexture(0); com.mojang.blaze3d.platform.GlStateManager._bindTexture(id); }

    private static void store() {
        GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0); GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0); GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0); GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
    }

    private static int give(int id, String way, NativeImage[] of) {
        if (way.startsWith("storage") || way.equals("compute")) {
            bind(id); GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, L); GL42.glTexStorage2D(GL11.GL_TEXTURE_2D, L + 1, GL11.GL_RGBA8, W, H);
        } else { bind(id); TextureUtil.prepareImage(id, L, W, H); }
        if (way.endsWith("clear")) for (int l = 0; l <= L; l++) GL44.glClearTexImage(id, l, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
        if (way.equals("ones")) for (int l = 0; l <= L; l++) GL44.glClearTexImage(id, l, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, new int[]{0x44332211});
        for (int l = 0; l <= L; l++) {
            NativeImage img = of[l]; int w = W >> l, h = H >> l;
            switch (way) {
                case "pbo" -> {
                    IntBuffer b = MemoryUtil.memAllocInt(w * h).put(truth[l]).flip(); int p = GL15.glGenBuffers(); store();
                    GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, p); GL15.glBufferData(GL21.GL_PIXEL_UNPACK_BUFFER, b, GL15.GL_STREAM_DRAW); GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, l, 0, 0, w, h, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, 0L);
                    GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, 0); GL15.glDeleteBuffers(p); MemoryUtil.memFree(b);
                }
                case "whole" -> { IntBuffer b = MemoryUtil.memAllocInt(w * h).put(truth[l]).flip(); store(); GL11.glTexImage2D(GL11.GL_TEXTURE_2D, l, GL11.GL_RGBA8, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, b); MemoryUtil.memFree(b); }
                case "strips" -> { for (int y = 0; y < h; y += 32) img.upload(l, 0, y, 0, y, w, Math.min(32, h - y), true, true, true, false); }
                case "compute" -> compute(id, l, w, h);
                default -> { img.upload(l, 0, 0, 0, 0, w, h, true, true, true, false); if (way.equals("twice")) img.upload(l, 0, 0, 0, 0, w, h, true, true, true, false); }
            }
        }
        if (way.equals("rubbish")) rubbish();
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR); GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        return id;
    }

    /** What the films show, on any card: the blocks of zeros hold something else, but every sixteenth row of them. */
    private static void rubbish() {
        IntBuffer b = MemoryUtil.memAllocInt(64); for (int i = 0; i < 64; i++) b.put(i, 0x40FFFFFF); store();
        for (int l = 0; l <= L; l++) { int w = W >> l, h = H >> l;
            for (int by = 0; by + 8 <= h; by += 8) for (int bx = 0; bx < w; bx += 8) {
                boolean none = (by / 8 & 15) != 13; for (int y = by; none && y < by + 8; y++) for (int x = bx; x < bx + 8; x++) if (truth[l][y * w + x] != 0) { none = false; break; }
                if (none) GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, l, bx, by, 8, 8, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, b);
            } }
        MemoryUtil.memFree(b);
    }

    private static int reader, writer;
    private static int program(String text) {
        int s = GL20.glCreateShader(GL43.GL_COMPUTE_SHADER); GL20.glShaderSource(s, text); GL20.glCompileShader(s); int p = GL20.glCreateProgram(); GL20.glAttachShader(p, s); GL20.glLinkProgram(p); GL20.glDeleteShader(s);
        if (GL20.glGetProgrami(p, GL20.GL_LINK_STATUS) == 0) throw new IllegalStateException(GL20.glGetProgramInfoLog(p)); return p;
    }

    private static void compute(int id, int l, int w, int h) {
        if (writer == 0) writer = program("#version 430\nlayout(local_size_x=8,local_size_y=8) in; layout(std430,binding=0) readonly buffer B{uint b[];}; layout(rgba8,binding=0) uniform writeonly image2D T; uniform int W;\nvoid main(){ivec2 q=ivec2(gl_GlobalInvocationID.xy); imageStore(T,q,unpackUnorm4x8(b[q.y*W+q.x]));}");
        int was = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM), b = GL15.glGenBuffers(); GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, b); GL15.glBufferData(GL43.GL_SHADER_STORAGE_BUFFER, truth[l], GL15.GL_STREAM_DRAW);
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, 0, b); GL42.glBindImageTexture(0, id, l, false, 0, GL15.GL_WRITE_ONLY, GL11.GL_RGBA8); GL20.glUseProgram(writer); GL20.glUniform1i(GL20.glGetUniformLocation(writer, "W"), w);
        GL43.glDispatchCompute((w + 7) / 8, (h + 7) / 8, 1); GL42.glMemoryBarrier(GL42.GL_ALL_BARRIER_BITS); GL20.glUseProgram(was); GL15.glDeleteBuffers(b);
    }

    /** Every texel as a shader reads it. */
    private static int[] seen(int id, int l, int w, int h) {
        if (reader == 0) reader = program("#version 430\nlayout(local_size_x=8,local_size_y=8) in; layout(std430,binding=0) writeonly buffer B{uint b[];}; uniform sampler2D T; uniform ivec2 W;\nvoid main(){ivec2 q=ivec2(gl_GlobalInvocationID.xy); if(q.x<W.x&&q.y<textureSize(T,W.y).y) b[q.y*W.x+q.x]=packUnorm4x8(texelFetch(T,q,W.y));}");
        int was = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM), b = GL15.glGenBuffers(); int[] out = new int[w * h]; GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, b); GL15.glBufferData(GL43.GL_SHADER_STORAGE_BUFFER, 4L * w * h, GL15.GL_STREAM_READ);
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, 0, b); GL20.glUseProgram(reader); GL20.glUniform1i(GL20.glGetUniformLocation(reader, "T"), activeUnit()); GL20.glUniform2i(GL20.glGetUniformLocation(reader, "W"), w, l);
        GL43.glDispatchCompute((w + 7) / 8, (h + 7) / 8, 1); GL42.glMemoryBarrier(GL42.GL_ALL_BARRIER_BITS); GL15.glGetBufferSubData(GL43.GL_SHADER_STORAGE_BUFFER, 0, out); GL20.glUseProgram(was); GL15.glDeleteBuffers(b); return out;
    }
    private static int activeUnit() { return GL11.glGetInteger(org.lwjgl.opengl.GL13.GL_ACTIVE_TEXTURE) - org.lwjgl.opengl.GL13.GL_TEXTURE0; }

    private static void tell(String what, int id) {
        if (!GL.getCapabilities().OpenGL43) return;
        int bound = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D), ssbo = GL11.glGetInteger(GL43.GL_SHADER_STORAGE_BUFFER_BINDING); bind(id);
        for (int l = 0; l <= L; l++) {
            int w = W >> l, h = H >> l; count(what + " level " + l + " by shader", seen(id, l, w, h), truth[l], w, h);
            int[] got = new int[w * h]; GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 4); GL11.glGetTexImage(GL11.GL_TEXTURE_2D, l, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, got); count(what + " level " + l + " by readback", got, truth[l], w, h);
        }
        bind(bound); GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, ssbo);
        int e = GL11.glGetError(); if (e != 0) Incoming.LOG.info("[sheet] {}: GL error {}", what, e);
    }

    private static void count(String what, int[] got, int[] want, int w, int h) {
        int texels = 0, zero = 0, zeroBad = 0, full = 0, fullBad = 0, first = -1; Map<Integer, Integer> values = new HashMap<>(); int[] rows = new int[16];
        for (int by = 0; by < h; by += 8) for (int bx = 0; bx < w; bx += 8) {
            boolean none = true, bad = false;
            for (int y = by; y < Math.min(by + 8, h); y++) for (int x = bx; x < Math.min(bx + 8, w); x++) { int i = y * w + x; if (want[i] != 0) none = false; if (got[i] != want[i]) { bad = true; texels++; if (first < 0) first = i; values.merge(got[i], 1, Integer::sum); } }
            if (none) { zero++; if (bad) { zeroBad++; rows[by / 8 & 15]++; } } else { full++; if (bad) fullBad++; }
        }
        if (texels == 0) { Incoming.LOG.info("[sheet] {}: whole", what); return; }
        StringBuilder most = new StringBuilder(); values.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(4).forEach(v -> most.append(String.format(Locale.ROOT, " %08x x%d", v.getKey(), v.getValue())));
        Incoming.LOG.info("[sheet] {}: {} texels wrong; blocks of zeros {} of {}, others {} of {}; first at {},{}; {} values, most (abgr){}; by block row of 16 {}", what, texels, zeroBad, zero, fullBad, full, first % w, first / w, values.size(), most, java.util.Arrays.toString(rows));
    }
}
