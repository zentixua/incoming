package ua.zentix.matter;

import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;

/**
 * How many bricks the card has memory for. A card that runs out does not say so: the driver moves textures to the computer's memory and back, and frames stop for tens of
 * milliseconds at a time. The world, a shader pack and distant terrain may leave little of 6 or 8 GB; then the cells grow a little instead ({@link MatterEngine#tight}).
 */
final class MatterMemory {
    private MatterMemory() {}

    /** Bytes of a brick and of what every engine has (docs/design/matter/picture.md), kept free for the game, of the pictures of a view by its pixels. */
    private static final long BRICK = 700_000, FIXED = 62_000_000, SPARE = 300_000_000, PIXEL = 29;
    /** With fewer, matter close to the eye has cells of metres. */
    static final int LEAST = 256;

    /** Of {@code wanted} bricks as many as fit into {@code free} bytes beside the pictures of a view of so many pixels; below 0: not known, all of them. */
    static int fit(int wanted, long free, long pixels) {
        if (free < 0 || wanted <= LEAST) return wanted;
        long room = free - SPARE - FIXED - PIXEL * pixels; return Math.clamp(room / BRICK / 64 * 64, LEAST, wanted);
    }

    /** Bytes free on the card now; -1 where its driver does not tell. Asks the driver and may wait for it: once an engine, never a frame. */
    static long free() {
        var can = GL.getCapabilities();
        if (can.GL_NVX_gpu_memory_info) return GL11C.glGetInteger(0x9049) * 1024L;       // GPU_MEMORY_INFO_CURRENT_AVAILABLE_VIDMEM_NVX, KB
        if (can.GL_ATI_meminfo) { int[] all = new int[4]; GL11C.glGetIntegerv(0x87FC, all); return all[0] * 1024L; }        // TEXTURE_FREE_MEMORY_ATI: all of the pool, KB
        return -1;
    }
}
