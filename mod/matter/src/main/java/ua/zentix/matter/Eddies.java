package ua.zentix.matter;

import java.io.IOException;
import java.io.InputStream;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;

/** The eddies of a rising ball of hot gas, worked out beforehand by {@code tools/bake_fx/eddies.py}; {@code eddies.glsl} says what they are and reads them. */
final class Eddies {
    /** Places across a frame and frames, as {@code eddies.glsl} has them. */
    static final int SIDE = 32, FRAMES = 28;

    private Eddies() {}

    /** Speeds east, up and south, a signed byte each: x, then y, then z, then frames. */
    static byte[] load() {
        try (InputStream in = Eddies.class.getResourceAsStream("/assets/matter/eddies.bin")) {
            if (in == null) throw new IllegalStateException("no matter/eddies.bin");
            byte[] all = in.readAllBytes(); if (all.length != 3 * SIDE * SIDE * SIDE * FRAMES) throw new IllegalStateException("matter/eddies.bin of " + all.length + " bytes"); return all;
        } catch (IOException e) {
            throw new IllegalStateException("matter/eddies.bin", e);
        }
    }

    /** On the card; the caller frees it. */
    static int volume() {
        byte[] all = load(); int n = all.length / 3, t = MatterGl.volume(GL11C.GL_RGBA8, SIDE, SIDE, SIDE * FRAMES, true); java.nio.ByteBuffer to = org.lwjgl.system.MemoryUtil.memAlloc(4 * n);
        for (int i = 0; i < n; i++) { for (int c = 0; c < 3; c++) to.put(4 * i + c, (byte) (all[3 * i + c] + 128)); to.put(4 * i + 3, (byte) 0); }
        GL11C.glPixelStorei(GL11C.GL_UNPACK_ALIGNMENT, 4); GL12C.glTexSubImage3D(GL12C.GL_TEXTURE_3D, 0, 0, 0, 0, SIDE, SIDE, SIDE * FRAMES, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, to);
        org.lwjgl.system.MemoryUtil.memFree(to); return t;
    }
}
