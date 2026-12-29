package ua.zentix.incoming.client.fx.layer;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;

/**
 * The noise the clumps of thin smoke are made of ({@code tube.glsl} {@code tubeNoise}): billows (round lumps with creases between them, the size of
 * gradient noise without its sign) that repeat every {@link #CELLS} cells, baked once into a volume of {@link #SIDE}³ texels, its slope in rgb and its value in a. Read by a card in one fetch a length; worked out in the
 * shader the same three lengths of the ribbon's noise took some two hundred instructions a pixel.
 */
public final class TubeNoise {
    static final int SIDE = 64, CELLS = 8;
    /** What the bytes −1…1 stand for: spreads of the value, and of the value per cell ({@code TUBE_SPREADS}, {@code TUBE_SLOPE}). */
    static final double SPREADS = 4.3, SLOPE = 17.5;
    /** Mean and spread of the size of {@link #raw}'s value over the volume: baked they are 0 and 1. */
    static final double MEAN = 0.15395, SPREAD = 0.10712;
    private static byte[] baked;
    private static int texture = -1;

    private TubeNoise() {}

    /** The texels, rgba; made on the first call (a tenth of a second: {@code StrikeWarm} asks in the background). */
    public static synchronized byte[] texels() {
        if (baked != null) return baked;
        byte[] b = new byte[4 * SIDE * SIDE * SIDE];
        double[] v = new double[4];
        for (int z = 0, o = 0; z < SIDE; z++) for (int y = 0; y < SIDE; y++) for (int x = 0; x < SIDE; x++, o += 4) {
            double s = (double) CELLS / SIDE;
            raw((x + 0.5) * s, (y + 0.5) * s, (z + 0.5) * s, v);
            for (int c = 0; c < 3; c++) b[o + c] = unorm(Math.signum(v[3]) * v[c] / SPREAD / SLOPE);
            b[o + 3] = unorm((Math.abs(v[3]) - MEAN) / SPREAD / SPREADS);
        }
        return baked = b;
    }

    private static byte unorm(double v) {
        return (byte) Math.round(Math.clamp(0.5 + 0.5 * v, 0, 1) * 255);
    }

    /** Gradient noise (Perlin 2002) at a place, cells: slope and value into out. */
    static void raw(double x, double y, double z, double[] out) {
        int i = (int) Math.floor(x), j = (int) Math.floor(y), k = (int) Math.floor(z);
        double fx = x - i, fy = y - j, fz = z - k;
        java.util.Arrays.fill(out, 0);
        for (int c = 0; c < 8; c++) {
            int a = c & 1, b = c >> 1 & 1, d = c >> 2;
            double px = fx - a, py = fy - b, pz = fz - d;
            int h = hash(Math.floorMod(i + a, CELLS), Math.floorMod(j + b, CELLS), Math.floorMod(k + d, CELLS));
            // a direction even over the sphere
            double u = 2 * ((h & 0xFFFF) + 0.5) / 65536 - 1, w = 2 * Math.PI * (h >>> 16) / 65536, r = Math.sqrt(1 - u * u);
            double gx = r * Math.cos(w), gy = r * Math.sin(w), gz = u, dot = gx * px + gy * py + gz * pz;
            double wx = fade(a == 0 ? 1 - fx : fx), wy = fade(b == 0 ? 1 - fy : fy), wz = fade(d == 0 ? 1 - fz : fz);
            double sx = slope(fx) * (a == 0 ? -1 : 1), sy = slope(fy) * (b == 0 ? -1 : 1), sz = slope(fz) * (d == 0 ? -1 : 1);
            out[0] += wx * wy * wz * gx + sx * wy * wz * dot;
            out[1] += wx * wy * wz * gy + wx * sy * wz * dot;
            out[2] += wx * wy * wz * gz + wx * wy * sz * dot;
            out[3] += wx * wy * wz * dot;
        }
    }

    private static double fade(double t) {
        return t * t * t * (t * (6 * t - 15) + 10);
    }

    private static double slope(double t) {
        return 30 * t * t * (t * (t - 2) + 1);
    }

    private static int hash(int i, int j, int k) {
        int h = i * 0x8da6b343 ^ j * 0xd8163841 ^ k * 0xcb1ab31f;
        h ^= h >>> 16;
        h *= 0x7feb352d;
        h ^= h >>> 15;
        h *= 0x846ca68b;
        return h ^ h >>> 16;
    }

    /** The volume, made on first use (render thread). */
    static int texture() {
        if (texture >= 0) return texture;
        int was = GL11.glGetInteger(GL12.GL_TEXTURE_BINDING_3D);
        texture = GL11.glGenTextures();
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, texture);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        for (int wrap : new int[]{GL11.GL_TEXTURE_WRAP_S, GL11.GL_TEXTURE_WRAP_T, GL12.GL_TEXTURE_WRAP_R}) GL11.glTexParameteri(GL12.GL_TEXTURE_3D, wrap, GL11.GL_REPEAT);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
        byte[] b = texels();
        ByteBuffer data = MemoryUtil.memAlloc(b.length);
        data.put(b).flip();
        int[] state = {GL11.GL_UNPACK_ROW_LENGTH, GL11.GL_UNPACK_SKIP_PIXELS, GL11.GL_UNPACK_SKIP_ROWS, GL12.GL_UNPACK_IMAGE_HEIGHT, GL12.GL_UNPACK_SKIP_IMAGES}, old = new int[state.length];
        for (int i = 0; i < state.length; i++) {
            old[i] = GL11.glGetInteger(state[i]);
            GL11.glPixelStorei(state[i], 0);
        }
        GL12.glTexImage3D(GL12.GL_TEXTURE_3D, 0, GL11.GL_RGBA8, SIDE, SIDE, SIDE, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, data);
        for (int i = 0; i < state.length; i++) GL11.glPixelStorei(state[i], old[i]);
        MemoryUtil.memFree(data);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, was);
        return texture;
    }

    /** The unit past the cached ones, as {@code MatterPass}'s. */
    private static final int UNIT = GL13.GL_TEXTURE0 + TubePass.NOISE_UNIT;

    static void bind() {
        int unit = com.mojang.blaze3d.platform.GlStateManager._getActiveTexture();
        com.mojang.blaze3d.platform.GlStateManager._activeTexture(UNIT);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, texture());
        com.mojang.blaze3d.platform.GlStateManager._activeTexture(unit);
    }
}
