package ua.zentix.scene.view;

import com.mojang.blaze3d.platform.GlStateManager;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.lwjgl.opengl.ARBBufferStorage;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL21C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL32C;

/**
 * Small pictures read back from the card some frames later: nothing waits for them. The pixels go to memory of the card first, then by a copy of its own to memory both sides see, mapped all the time, and a
 * fence says when they are there (pixel buffer, fence, a ring of buffers): a reading that has to turn one kind of number into another, or a buffer mapped anew for each, may have the driver bring card and
 * processor together, and then both stand still. So ask for the very numbers the picture has.
 */
public final class Readback {
    /** Readings under way at once. */
    public static final int SLOTS = 3;

    /** What came: in which slot, and the bytes, native order, good until this returns. */
    @FunctionalInterface
    public interface Reader { void read(int slot, ByteBuffer bytes); }

    private static final int[] GAPS = {GL11C.GL_PACK_ROW_LENGTH, GL11C.GL_PACK_SKIP_ROWS, GL11C.GL_PACK_SKIP_PIXELS};
    private final int bytes;
    private final long[] fence = new long[SLOTS];
    private final int[] buffer = new int[SLOTS];
    /** Mapped for good; null where the driver cannot (before GL 4.4). */
    private final ByteBuffer[] map = new ByteBuffer[SLOTS];
    private int onCard, next;

    public Readback(int bytes) { this.bytes = bytes; }

    /** The slot the next reading goes to, −1: all are under way. */
    public int slot() { return fence[next] == 0 ? next : -1; }

    /** Reads into {@link #slot}, which must be free: {@code pixels} calls {@code glReadPixels} with offsets into the buffer, rows without gaps. */
    public void ask(Runnable pixels) {
        rehearse(pixels);
        fence[next] = GL32C.glFenceSync(GL32C.GL_SYNC_GPU_COMMANDS_COMPLETE, 0); next = (next + 1) % SLOTS;
    }

    /** The same with nobody waiting for the answer: its memory and the driver's own work are made before they are needed. */
    public void rehearse(Runnable pixels) {
        if (onCard == 0) make();
        // the game sets the alignment itself and needs the rest at 0
        GlStateManager._pixelStore(GL11C.GL_PACK_ALIGNMENT, 4);
        for (int gap : GAPS) GlStateManager._pixelStore(gap, 0);
        GL15C.glBindBuffer(GL21C.GL_PIXEL_PACK_BUFFER, onCard);
        pixels.run();
        GL15C.glBindBuffer(GL21C.GL_PIXEL_PACK_BUFFER, 0);
        GL15C.glBindBuffer(GL31C.GL_COPY_READ_BUFFER, onCard); GL15C.glBindBuffer(GL31C.GL_COPY_WRITE_BUFFER, buffer[next]);
        GL31C.glCopyBufferSubData(GL31C.GL_COPY_READ_BUFFER, GL31C.GL_COPY_WRITE_BUFFER, 0, 0, bytes);
        GL15C.glBindBuffer(GL31C.GL_COPY_READ_BUFFER, 0); GL15C.glBindBuffer(GL31C.GL_COPY_WRITE_BUFFER, 0);
    }

    /** Hands on what the card has finished, the oldest first; it is never waited for. */
    public void arrived(Reader to) {
        for (int o = 0; o < SLOTS; o++) {
            int i = (next + o) % SLOTS;
            if (fence[i] == 0) continue;
            int is = GL32C.glClientWaitSync(fence[i], 0, 0);
            if (is != GL32C.GL_ALREADY_SIGNALED && is != GL32C.GL_CONDITION_SATISFIED) return;
            GL32C.glDeleteSync(fence[i]); fence[i] = 0;
            ByteBuffer b = map[i];
            if (b == null) {
                GL15C.glBindBuffer(GL31C.GL_COPY_READ_BUFFER, buffer[i]);
                b = GL30C.glMapBufferRange(GL31C.GL_COPY_READ_BUFFER, 0, bytes, GL30C.GL_MAP_READ_BIT);
            }
            if (b != null) to.read(i, b.order(ByteOrder.nativeOrder()));
            if (map[i] == null) { if (b != null) GL15C.glUnmapBuffer(GL31C.GL_COPY_READ_BUFFER); GL15C.glBindBuffer(GL31C.GL_COPY_READ_BUFFER, 0); }
        }
    }

    /** What is under way is of no use any more. */
    public void forget() {
        for (int i = 0; i < SLOTS; i++) if (fence[i] != 0) { GL32C.glDeleteSync(fence[i]); fence[i] = 0; }
    }

    private void make() {
        GL15C.glBindBuffer(GL31C.GL_COPY_WRITE_BUFFER, onCard = GL15C.glGenBuffers());
        GL15C.glBufferData(GL31C.GL_COPY_WRITE_BUFFER, bytes, GL15C.GL_STREAM_COPY);
        boolean lasting = GL.getCapabilities().glBufferStorage != 0;
        int way = GL30C.GL_MAP_READ_BIT | ARBBufferStorage.GL_MAP_PERSISTENT_BIT | ARBBufferStorage.GL_MAP_COHERENT_BIT;
        for (int i = 0; i < SLOTS; i++) {
            GL15C.glBindBuffer(GL31C.GL_COPY_WRITE_BUFFER, buffer[i] = GL15C.glGenBuffers());
            if (lasting) {
                ARBBufferStorage.glBufferStorage(GL31C.GL_COPY_WRITE_BUFFER, bytes, way | ARBBufferStorage.GL_CLIENT_STORAGE_BIT);
                map[i] = GL30C.glMapBufferRange(GL31C.GL_COPY_WRITE_BUFFER, 0, bytes, way);
            } else GL15C.glBufferData(GL31C.GL_COPY_WRITE_BUFFER, bytes, GL15C.GL_STREAM_READ);
        }
        GL15C.glBindBuffer(GL31C.GL_COPY_WRITE_BUFFER, 0);
    }
}
