package ua.zentix.matter;

import java.nio.FloatBuffer;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.system.MemoryUtil;

/** What the lab reads back from the card and waits for: all the engine holds, and the counters of its march. */
final class LabReads {
    private LabReads() {}

    /** For checks: all soot, fine, coarse dust (m²), heat (m⁴/s²), mist and thrown grains (m²) in the finest cells there are; reads the whole volumes back. */
    static double[] held(MatterEngine e) { return held(e, null); }

    /** The same of the cells whose middle lies in a box (low x, y, z, high x, y, z; engine coordinates); then the coarsest level among them, their
     * volume, m³, and by soot and fine dust the sums of height, east, south, distance² across and height². */
    static double[] held(MatterEngine e, double @Nullable [] box) {
        int ax = e.ax, ay = e.ay, az = e.az;
        FloatBuffer all = MemoryUtil.memAllocFloat(ax * MatterEngine.PAD * ay * MatterEngine.PAD * az * MatterEngine.PAD * 4);
        double[] sum = new double[15];
        for (int half = 0; half < 2; half++) {
            GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, half == 0 ? e.m : e.n); GL11C.glGetTexImage(GL12C.GL_TEXTURE_3D, 0, GL11C.GL_RGBA, GL11C.GL_FLOAT, all);
            for (Brick b : e.grid.at) {
                if (b == null) continue;
                double v = MatterGrid.ACROSS[b.level] * MatterGrid.ACROSS[b.level] * MatterGrid.UP[b.level];
                int up = b.level == 0 ? 1 : MatterGrid.ratioUp(b.level - 1);
                for (int z = 0; z < 16; z++) for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                    if (b.child[(x >> 3) + 2 * (y * up >> 4) + 4 * (z >> 3)] != null) continue;
                    if (box != null) {
                        double cx = (b.x * 16 + x + .5) * MatterGrid.ACROSS[b.level], cy = (b.y * 16 + y + .5) * MatterGrid.UP[b.level], cz = (b.z * 16 + z + .5) * MatterGrid.ACROSS[b.level];
                        if (cx < box[0] || cy < box[1] || cz < box[2] || cx > box[3] || cy > box[4] || cz > box[5]) continue;
                    }
                    if (half == 0) { sum[8] = Math.max(sum[8], b.level); sum[9] += v; }
                    int k = 4 * (b.slot % ax * MatterEngine.PAD + 1 + x + ax * MatterEngine.PAD * (b.slot / ax % ay * MatterEngine.PAD + 1 + y + ay * MatterEngine.PAD * (b.slot / (ax * ay) * MatterEngine.PAD + 1 + z)));
                    for (int i = 0; i < 4; i++) sum[4 * half + i] += all.get(k + i) * v;
                    if (half == 0) {
                        double w = (all.get(k) + all.get(k + 1)) * v, px = (b.x * 16 + x + .5) * MatterGrid.ACROSS[b.level], py = (b.y * 16 + y + .5) * MatterGrid.UP[b.level], pz = (b.z * 16 + z + .5) * MatterGrid.ACROSS[b.level];
                        sum[10] += w * py; sum[11] += w * px; sum[12] += w * pz; sum[13] += w * (px * px + pz * pz); sum[14] += w * py * py;
                    }
                }
            }
        }
        MemoryUtil.memFree(all);
        return sum;
    }

    private static int counts;

    /** The lab's counters since the last call: nodes, their reads, rays, their reads, rays in matter, their reads. */
    static int[] counted() {
        int[] n = new int[12];
        if (counts == 0) counts = MatterGl.buffer(GL43C.GL_SHADER_STORAGE_BUFFER, 48, GL15C.GL_DYNAMIC_COPY);
        GL11C.glFinish(); GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, counts); GL15C.glGetBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, 0, n); GL15C.glBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, 0, new int[12]);
        GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 7, counts); return n;
    }
}
