package ua.zentix.matter;

import org.lwjgl.opengl.ARBBufferStorage;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL21C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL32C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.GL45C;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayDeque;

/**
 * Data between the render thread and the card, neither ever waiting for the other. {@code glGetBufferSubData} and {@code glBufferSubData} on what queued
 * frames still use leave it to the driver to wait for those frames. Here the thread only touches memory the card is not using, mapped all the time, and the
 * card copies between it and its own in the order of its other work. Without persistent mapping (GL 4.4) the same memory is mapped for each use, unsynchronized.
 */
public final class MatterStream {
    /** Bytes of a piece of upload memory; a larger upload gets a piece of its own. Pieces kept for the next uploads. */
    private static final int PIECE = 1 << 21, KEPT = 8;
    private static final int WRITE = GL30C.GL_MAP_WRITE_BIT, READ = GL30C.GL_MAP_READ_BIT;

    /** Memory both sides see; {@code fence}: the card is done with it when this is signalled. */
    private static final class Piece {
        final int buffer = GL15C.glGenBuffers(), size; final ByteBuffer map; int used; long fence;

        Piece(int size, int way, boolean lasting) {
            this.size = size; MatterCalls.first("mapped memory"); GL15C.glBindBuffer(GL21C.GL_PIXEL_UNPACK_BUFFER, buffer); int flags = way | ARBBufferStorage.GL_MAP_PERSISTENT_BIT | ARBBufferStorage.GL_MAP_COHERENT_BIT;
            if (lasting) {
                ARBBufferStorage.glBufferStorage(GL21C.GL_PIXEL_UNPACK_BUFFER, size, flags | (way == READ ? ARBBufferStorage.GL_CLIENT_STORAGE_BIT : 0));
                map = GL30C.glMapBufferRange(GL21C.GL_PIXEL_UNPACK_BUFFER, 0, size, flags); if (map == null) throw new IllegalStateException("the driver maps no memory");
            } else { GL15C.glBufferData(GL21C.GL_PIXEL_UNPACK_BUFFER, size, way == READ ? GL15C.GL_STREAM_READ : GL15C.GL_STREAM_DRAW); map = null; }
            GL15C.glBindBuffer(GL21C.GL_PIXEL_UNPACK_BUFFER, 0);
        }

        boolean done() { int s = GL32C.glClientWaitSync(fence, 0, 0); return s == GL32C.GL_ALREADY_SIGNALED || s == GL32C.GL_CONDITION_SATISFIED; }

        void free() { if (fence != 0) GL32C.glDeleteSync(fence); fence = 0; GL15C.glDeleteBuffers(buffer); }
    }

    /** Mapped all the time; {@code -Dmatter.unmapped=true}: checks, as where the driver cannot. */
    private final boolean lasting = GL.getCapabilities().glBufferStorage != 0 && !Boolean.getBoolean("matter.unmapped");
    private final ArrayDeque<Piece> full = new ArrayDeque<>(), empty = new ArrayDeque<>();
    private Piece piece; private int from; private boolean open;

    /** Room for the next upload: fill it, then send it with {@link #to} or {@link #image}, as often as wanted. Never read from it. */
    public ByteBuffer room(int bytes) {
        land(); int at = piece == null ? 0 : piece.used + 15 & ~15;
        if (piece == null || at + bytes > piece.size) { turn(bytes); at = 0; }
        from = at; piece.used = at + bytes;
        if (lasting) return piece.map.slice(at, bytes).order(ByteOrder.nativeOrder());
        GL15C.glBindBuffer(GL21C.GL_PIXEL_UNPACK_BUFFER, piece.buffer);
        ByteBuffer b = GL30C.glMapBufferRange(GL21C.GL_PIXEL_UNPACK_BUFFER, at, bytes, WRITE | GL30C.GL_MAP_INVALIDATE_RANGE_BIT | GL30C.GL_MAP_UNSYNCHRONIZED_BIT);
        GL15C.glBindBuffer(GL21C.GL_PIXEL_UNPACK_BUFFER, 0); if (b == null) throw new IllegalStateException("the driver maps no memory"); open = true; return b;
    }

    /** The piece at hand is full: the card says when it has read it. Where all are still to be read there will be one more. */
    private void turn(int bytes) {
        if (piece != null) { piece.fence = GL32C.glFenceSync(GL32C.GL_SYNC_GPU_COMMANDS_COMPLETE, 0); full.add(piece); }
        while (!full.isEmpty() && full.peek().done()) { Piece p = full.poll(); GL32C.glDeleteSync(p.fence); p.fence = 0; p.used = 0; if (p.size > PIECE || empty.size() >= KEPT) p.free(); else empty.add(p); }
        piece = bytes > PIECE || empty.isEmpty() ? new Piece(Math.max(bytes, PIECE), WRITE, lasting) : empty.poll();
    }

    /** Without lasting mapping: the card may read only what is no longer mapped. */
    private void land() {
        if (!open) return;
        open = false; GL15C.glBindBuffer(GL21C.GL_PIXEL_UNPACK_BUFFER, piece.buffer); GL15C.glUnmapBuffer(GL21C.GL_PIXEL_UNPACK_BUFFER); GL15C.glBindBuffer(GL21C.GL_PIXEL_UNPACK_BUFFER, 0);
    }

    /** What the programs wrote before is written before the uploads that follow. */
    static void after() { GL42C.glMemoryBarrier(GL42C.GL_BUFFER_UPDATE_BARRIER_BIT | GL42C.GL_TEXTURE_UPDATE_BARRIER_BIT); }

    /** {@code bytes} of the room, from {@code at} in it, to {@code offset} of a buffer; its place among the card's work is here. */
    void to(int buffer, long offset, int at, int bytes) {
        land(); GL15C.glBindBuffer(GL21C.GL_PIXEL_UNPACK_BUFFER, piece.buffer); GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, buffer);
        GL31C.glCopyBufferSubData(GL21C.GL_PIXEL_UNPACK_BUFFER, GL43C.GL_SHADER_STORAGE_BUFFER, from + at, offset, bytes); GL15C.glBindBuffer(GL21C.GL_PIXEL_UNPACK_BUFFER, 0);
    }

    /** The room from {@code at} in it to a box of the bound texture, rows without gaps (the caller sets the alignment of rows). */
    public void image(int target, int at, int x, int y, int z, int w, int h, int d, int format, int type) {
        land(); GL15C.glBindBuffer(GL21C.GL_PIXEL_UNPACK_BUFFER, piece.buffer);
        GL12C.glTexSubImage3D(target, 0, x, y, z, w, h, d, format, type, (long) from + at); GL15C.glBindBuffer(GL21C.GL_PIXEL_UNPACK_BUFFER, 0);
    }

    /** An answer of the card: a copy of a buffer as it was when asked. */
    final class Answer {
        private final Piece p; private final boolean kept;
        private Answer(Piece p, boolean kept) { this.p = p; this.kept = kept; }

        /** Whether it is there; {@code wait}: only checks may. A joiner's past takes many steps in one frame, so what was asked is sent off here, not first by the frame's end. */
        boolean ready(boolean wait) { GL32C.glClientWaitSync(p.fence, GL32C.GL_SYNC_FLUSH_COMMANDS_BIT, wait ? 1_000_000_000L : 0); return p.done(); }

        /** Takes it, once it is {@link #ready}. */
        void take(ByteBuffer into) {
            GL32C.glDeleteSync(p.fence); p.fence = 0;
            if (p.map != null) into.put(0, p.map, 0, into.capacity());
            else { GL15C.glBindBuffer(GL21C.GL_PIXEL_UNPACK_BUFFER, p.buffer); into.put(0, GL30C.glMapBufferRange(GL21C.GL_PIXEL_UNPACK_BUFFER, 0, into.capacity(), READ), 0, into.capacity()); GL15C.glUnmapBuffer(GL21C.GL_PIXEL_UNPACK_BUFFER); GL15C.glBindBuffer(GL21C.GL_PIXEL_UNPACK_BUFFER, 0); }
            if (kept) answers.add(p); else p.free();
        }

        void free() { p.free(); }
    }

    private final ArrayDeque<Piece> answers = new ArrayDeque<>();

    /** Pieces for uploads made before the first: a frame in which many bricks come fills some, and the driver may hold the thread 10 ms for each new one. */
    static final int READY = 5;

    /** Makes one more piece ahead of the first use, until there are {@code asks} for answers of {@code bytes} and {@code uploads}; false: there are more to make. */
    boolean stock(int bytes, int asks, int uploads) {
        if (answers.size() < asks) answers.add(new Piece(bytes, READ, lasting));
        else if (empty.size() + full.size() + (piece == null ? 0 : 1) < uploads) empty.add(new Piece(PIECE, WRITE, lasting));
        else return true;
        return false;
    }

    /** Asks for the first {@code bytes} of a buffer, always as many. */
    Answer ask(int buffer, int bytes) {
        Piece p = answers.isEmpty() ? new Piece(bytes, READ, lasting) : answers.poll();
        GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, buffer); GL15C.glBindBuffer(GL21C.GL_PIXEL_UNPACK_BUFFER, p.buffer);
        GL31C.glCopyBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, GL21C.GL_PIXEL_UNPACK_BUFFER, 0, 0, bytes); GL15C.glBindBuffer(GL21C.GL_PIXEL_UNPACK_BUFFER, 0);
        p.fence = GL32C.glFenceSync(GL32C.GL_SYNC_GPU_COMMANDS_COMPLETE, 0); return new Answer(p, true);
    }

    private static final int[] PACK = {GL11C.GL_PACK_ALIGNMENT, GL11C.GL_PACK_ROW_LENGTH, GL11C.GL_PACK_SKIP_ROWS, GL11C.GL_PACK_SKIP_PIXELS, GL12C.GL_PACK_IMAGE_HEIGHT, GL12C.GL_PACK_SKIP_IMAGES};

    /** Asks for the same box, {@code n} cells each way, of some volumes: {@code of} has each one's name, format and type as the card holds it, which it copies without a turn to the processor; one after another in the answer, {@code bytes} in all. Null: the driver gives no part of a volume. */
    @org.jetbrains.annotations.Nullable Answer box(int x, int y, int z, int n, int bytes, int[]... of) {
        if (!GL.getCapabilities().OpenGL45) return null;
        int bound = GL11C.glGetInteger(GL21C.GL_PIXEL_PACK_BUFFER_BINDING); int[] was = new int[PACK.length]; for (int i = 0; i < was.length; i++) { was[i] = GL11C.glGetInteger(PACK[i]); GL11C.glPixelStorei(PACK[i], i == 0 ? 4 : 0); }
        Piece p = new Piece(bytes, READ, lasting); long at = 0; GL42C.glMemoryBarrier(GL42C.GL_TEXTURE_UPDATE_BARRIER_BIT | GL42C.GL_PIXEL_BUFFER_BARRIER_BIT); GL15C.glBindBuffer(GL21C.GL_PIXEL_PACK_BUFFER, p.buffer);
        for (int[] v : of) { GL45C.nglGetTextureSubImage(v[0], 0, x, y, z, n, n, n, v[1], v[2], (int) (bytes - at), at); at += (long) n * n * n * v[3]; }
        GL15C.glBindBuffer(GL21C.GL_PIXEL_PACK_BUFFER, bound); for (int i = 0; i < was.length; i++) GL11C.glPixelStorei(PACK[i], was[i]);
        p.fence = GL32C.glFenceSync(GL32C.GL_SYNC_GPU_COMMANDS_COMPLETE, 0); return new Answer(p, false);
    }

    void close() { if (piece != null) piece.free(); piece = null; for (ArrayDeque<Piece> q : java.util.List.of(full, empty, answers)) { q.forEach(Piece::free); q.clear(); } }
}
