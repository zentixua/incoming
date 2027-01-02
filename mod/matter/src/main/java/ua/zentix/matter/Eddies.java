package ua.zentix.matter;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.concurrent.CompletableFuture;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

/**
 * The eddies of a rising ball of hot gas, worked out beforehand by {@code tools/bake_fx/eddies.py}; {@code eddies.glsl} says what they are and reads them. An engine's own volume of them: the file is read once, off the
 * render thread (33 ms at the first run), and goes to the card some frames of it a step, for a cloud needs them seconds after its engine is made.
 */
final class Eddies {
    /** Places across a frame and frames, as {@code eddies.glsl} has them; and how many of these go to the card in a step, half a megabyte. */
    static final int SIDE = 32, FRAMES = 28;
    private static final int PIECE = 4;
    private static @Nullable CompletableFuture<ByteBuffer> read;

    private final int volume = MatterGl.volume(GL11C.GL_RGBA8, SIDE, SIDE, SIDE * FRAMES, true);
    private int given;

    Eddies() { read(); }

    /** Begins to read the file, once for all engines. */
    private static CompletableFuture<ByteBuffer> read() { if (read == null) read = CompletableFuture.supplyAsync(() -> texels(load())); return read; }

    /**
     * Speeds east, up and south, a signed byte each: x, then y, then z, then frames. In the picture they are red, green and blue, 128 where the air is still; a row of it is one layer of one z,
     * the lines of places along x side by side, by y.
     */
    static byte[] load() {
        byte[] file;
        try (InputStream in = Eddies.class.getResourceAsStream("/assets/matter/eddies.png")) {
            if (in == null) throw new IllegalStateException("no matter/eddies.png");
            file = in.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException("matter/eddies.png", e);
        }
        ByteBuffer packed = MemoryUtil.memAlloc(file.length).put(0, file), pixels = null;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer w = stack.mallocInt(1), h = stack.mallocInt(1), channels = stack.mallocInt(1);
            pixels = STBImage.stbi_load_from_memory(packed, w, h, channels, 3);
            if (pixels == null) throw new IllegalStateException("matter/eddies.png: " + STBImage.stbi_failure_reason());
            if (w.get(0) != SIDE * SIDE || h.get(0) != SIDE * FRAMES) throw new IllegalStateException("matter/eddies.png of " + w.get(0) + " by " + h.get(0));
            byte[] all = new byte[3 * SIDE * SIDE * SIDE * FRAMES]; pixels.get(0, all); for (int i = 0; i < all.length; i++) all[i] -= (byte) 128; return all;
        } finally {
            if (pixels != null) STBImage.stbi_image_free(pixels);
            MemoryUtil.memFree(packed);
        }
    }

    /** As the card takes them: four bytes a place, 128 where the air is still. */
    static ByteBuffer texels(byte[] all) {
        int n = all.length / 3; ByteBuffer to = ByteBuffer.allocateDirect(4 * n); for (int i = 0; i < n; i++) for (int c = 0; c < 3; c++) to.put(4 * i + c, (byte) (all[3 * i + c] + 128)); return to;
    }

    /** Gives the card one piece more, or all of it at once and waited for with {@code whole}; true: all is there. */
    boolean give(MatterStream stream, boolean whole) {
        if (given == FRAMES) return true; CompletableFuture<ByteBuffer> r = read(); if (!whole && !r.isDone()) return false;
        int n = whole ? FRAMES - given : Math.min(PIECE, FRAMES - given), frame = 4 * SIDE * SIDE * SIDE; stream.room(n * frame).put(0, r.join(), given * frame, n * frame);
        GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, volume); GL11C.glPixelStorei(GL11C.GL_UNPACK_ALIGNMENT, 4); stream.image(GL12C.GL_TEXTURE_3D, 0, 0, 0, SIDE * given, SIDE, SIDE, SIDE * n, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE);
        return (given += n) == FRAMES;
    }

    int volume() { return volume; }
}
