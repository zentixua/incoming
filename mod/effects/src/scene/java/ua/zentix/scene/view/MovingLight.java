package ua.zentix.scene.view;

import net.minecraft.core.BlockPos;
import org.lwjgl.opengl.GL11;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.Arrays;

/**
 * Light carried by entities near the eye ({@link DynamicLights}: a held torch with LambDynamicLights) over the light engine's
 * block light in {@link OpenAir}'s window, as the larger of the two (as that mod lights blocks). A box of {@link #SIZE}³
 * blocks around the eye block: that mod's light reaches 7.75 blocks from its source ({@code DynamicLightingEngine.MAX_RADIUS}),
 * so a light the player carries is whole in it; lights of other entities farther away are left out. The level is asked on a
 * grid of {@link #STEP} blocks (its falloff is smooth, linear in distance) and interpolated in between: {@value #POINTS}³
 * questions a tick (that mod moves its lights once in each) and wherever the eye takes the box, and none while the mod tracks no light. The box is
 * sent when its light is another than in the texture: where it was goes back to the light engine's light ({@link OpenAir} mirror).
 */
public final class MovingLight {
    /** Grid step, blocks; grid points per axis; box side, blocks (eye block ± 8). */
    static final int STEP = 2, POINTS = 9, SIZE = (POINTS - 1) * STEP + 1;
    static final float[] GRID = new float[POINTS * POINTS * POINTS];
    private static ByteBuffer upload;

    private MovingLight() {}

    /** What of it one view's texture holds. */
    static final class Box {
        /** Lower corner (world blocks), and the light on the grid from there. */
        int x, y, z;
        final float[] grid = new float[GRID.length];
        /** It is in the texture; but a section it lies in was sent since, without it. */
        boolean had, lost;
        /** The tick and the corner that mod was last asked for. */
        private int asked = -1, askedX, askedY, askedZ;

        /** A section went into the texture anew. */
        void sent(int sx, int sy, int sz) {
            lost |= had && sx * 16 < x + SIZE && x < sx * 16 + 16 && sy * 16 < y + SIZE && y < sy * 16 + 16 && sz * 16 < z + SIZE && z < sz * 16 + 16;
        }
    }

    /** Of the client: that mod moves its lights once in each, so between two of them its answers are the same. */
    private static int ticks;

    public static void tick() {
        ticks++;
    }

    /**
     * Overlay for this frame, eye at block (ex, ey, ez); OpenAir's texture bound to {@code GL_TEXTURE_3D}, its sections for this
     * frame uploaded. Only what is another than in the texture is sent.
     */
    static void overlay(Box box, int ex, int ey, int ez) {
        int x = Math.floorDiv(ex - SIZE / 2, STEP) * STEP, y = Math.floorDiv(ey - SIZE / 2, STEP) * STEP, z = Math.floorDiv(ez - SIZE / 2, STEP) * STEP;
        boolean ask = box.asked != ticks || x != box.askedX || y != box.askedY || z != box.askedZ;
        if (!ask && !box.lost) return;
        boolean lit = box.had;
        if (ask) {
            box.asked = ticks;
            box.askedX = x;
            box.askedY = y;
            box.askedZ = z;
            lit = DynamicLights.active() && ask(x, y, z);
            if (!lit && !box.had) return;
            boolean stays = lit && box.had && x == box.x && y == box.y && z == box.z;
            if (stays && !box.lost && Arrays.equals(GRID, box.grid)) return;
            // where it was, back to the light engine's light (the eye moved, or the light went out)
            if (box.had && !stays) write(box, false);
            box.x = x;
            box.y = y;
            box.z = z;
            System.arraycopy(GRID, 0, box.grid, 0, GRID.length);
        } else System.arraycopy(box.grid, 0, GRID, 0, GRID.length);
        if (lit) write(box, true);
        box.had = lit;
        box.lost = false;
    }

    /** The light on the grid from this corner into {@link #GRID}; false: none anywhere. */
    private static boolean ask(int x, int y, int z) {
        boolean any = false;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int k = 0; k < POINTS; k++) for (int j = 0; j < POINTS; j++) for (int i = 0; i < POINTS; i++) {
            double v = DynamicLights.level(pos.set(x + i * STEP, y + j * STEP, z + k * STEP));
            GRID[(k * POINTS + j) * POINTS + i] = (float) v;
            any |= v > 0;
        }
        return any;
    }

    /**
     * The box into the texture: the light engine's voxels, with {@code light} the larger of its block light and the
     * moving light. Split where the window wraps (at most two pieces per axis).
     */
    private static void write(Box box, boolean light) {
        if (upload == null) upload = MemoryUtil.memAlloc(OpenAir.TEXEL * SIZE * SIZE * SIZE);
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);
        split(box.x, box.y, box.z, (px, py, pz, w, h, d) -> piece(px, py, pz, w, h, d, box, light));
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
    }

    /** A box piece: world corner and size, blocks; inside it the texture does not wrap. */
    interface Piece {
        void at(int x, int y, int z, int w, int h, int d);
    }

    /** Box of {@link #SIZE}³ at world (x, y, z) in pieces where OpenAir's window wraps in its texture (at most two per axis). */
    static void split(int x, int y, int z, Piece out) {
        for (int pz = z; pz < z + SIZE; ) {
            int ez = Math.min(z + SIZE, pz + OpenAir.SIZE_XZ - OpenAir.slot(pz, OpenAir.SIZE_XZ));
            for (int py = y; py < y + SIZE; ) {
                int ey = Math.min(y + SIZE, py + OpenAir.SIZE_Y - OpenAir.slot(py, OpenAir.SIZE_Y));
                for (int px = x; px < x + SIZE; ) {
                    int ex = Math.min(x + SIZE, px + OpenAir.SIZE_XZ - OpenAir.slot(px, OpenAir.SIZE_XZ));
                    out.at(px, py, pz, ex - px, ey - py, ez - pz);
                    px = ex;
                }
                py = ey;
            }
            pz = ez;
        }
    }

    private static void piece(int px, int py, int pz, int w, int h, int d, Box box, boolean light) {
        int tx = OpenAir.slot(px, OpenAir.SIZE_XZ), ty = OpenAir.slot(py, OpenAir.SIZE_Y), tz = OpenAir.slot(pz, OpenAir.SIZE_XZ);
        upload.clear();
        int n = 0;
        for (int k = 0; k < d; k++) {
            for (int j = 0; j < h; j++) {
                for (int i = 0; i < w; i++) {
                    int sky = OpenAir.stored(tx + i, ty + j, tz + k, 0), block = OpenAir.stored(tx + i, ty + j, tz + k, 1);
                    if (light) block = Math.max(block, Math.round(17 * at(px + i - box.x, py + j - box.y, pz + k - box.z)));
                    upload.put(n++, (byte) sky);
                    upload.put(n++, (byte) Math.min(block, 255));
                    upload.put(n++, (byte) OpenAir.stored(tx + i, ty + j, tz + k, 2));
                    upload.put(n++, (byte) OpenAir.stored(tx + i, ty + j, tz + k, 3));
                }
            }
        }
        upload.limit(n);
        upload.position(0); OpenAir.send(tx, ty, tz, w, h, d, upload);
    }

    /** Moving light at box block (i, j, k), trilinear between grid points ({@code GRID}). */
    static float at(int i, int j, int k) {
        int gi = Math.min(i / STEP, POINTS - 2), gj = Math.min(j / STEP, POINTS - 2), gk = Math.min(k / STEP, POINTS - 2);
        float fi = (i - gi * STEP) / (float) STEP, fj = (j - gj * STEP) / (float) STEP, fk = (k - gk * STEP) / (float) STEP;
        float v = 0;
        for (int c = 0; c < 8; c++) {
            int di = c & 1, dj = c >> 1 & 1, dk = c >> 2;
            float w = (di == 0 ? 1 - fi : fi) * (dj == 0 ? 1 - fj : fj) * (dk == 0 ? 1 - fk : fk);
            v += w * GRID[((gk + dk) * POINTS + gj + dj) * POINTS + gi + di];
        }
        return v;
    }
}
