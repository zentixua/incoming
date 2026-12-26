package ua.zentix.incoming.compat;

import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Sky light of a chunk copy: the short queue gives what passing every lit cell through it gives. */
class CopyLightTest {
    private static final int SECTIONS = 8, HEIGHT = SECTIONS * 16;

    @Test
    void skyLightIsThatOfEveryLitCellSpreading() {
        Random random = new Random(5);
        for (int round = 0; round < 12; round++) {
            byte[] opacity = new byte[SECTIONS * 4096];
            for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                int top = 10 + random.nextInt(round < 6 ? 6 : 90);
                for (int y = 0; y <= top; y++) if (random.nextInt(4) > 0) opacity[CopyLight.cell(x, y, z)] = 15;
                // a roof with air under it, water, leaves
                if (random.nextInt(5) == 0) opacity[CopyLight.cell(x, 100 + random.nextInt(20), z)] = 15;
                for (int y = top + 1; y < top + 4; y++) if (random.nextInt(3) == 0) opacity[CopyLight.cell(x, y, z)] = (byte) (1 + random.nextInt(3));
            }
            CopyLight light = new CopyLight(SECTIONS);
            light.skyLight(opacity, new int[opacity.length]);
            int[] all = every(opacity);
            for (int i = 0; i < all.length; i++) assertEquals(all[i], light.sky[i >> 12][i & 4095], "cell " + i + " of round " + round);
        }
    }

    private static int[] every(byte[] opacity) {
        int[] sky = new int[opacity.length];
        ArrayDeque<int[]> queue = new ArrayDeque<>();
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            for (int y = HEIGHT - 1; y >= 0 && opacity[CopyLight.cell(x, y, z)] == 0; y--) {
                sky[CopyLight.cell(x, y, z)] = 15;
                queue.add(new int[]{x, y, z});
            }
            // what lies under the last open cell is lit by it, or, at the very top, by the sky itself
            int top = CopyLight.cell(x, HEIGHT - 1, z);
            if (opacity[top] > 0 && opacity[top] < 15) {
                sky[top] = 15 - opacity[top];
                queue.add(new int[]{x, HEIGHT - 1, z});
            }
        }
        int[][] ways = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        while (!queue.isEmpty()) {
            int[] at = queue.poll();
            int light = sky[CopyLight.cell(at[0], at[1], at[2])];
            for (int[] way : ways) {
                int x = at[0] + way[0], y = at[1] + way[1], z = at[2] + way[2];
                if (x < 0 || x > 15 || z < 0 || z > 15 || y < 0 || y >= HEIGHT) continue;
                int next = CopyLight.cell(x, y, z), lit = light - Math.max(1, opacity[next]);
                if (lit <= sky[next]) continue;
                sky[next] = lit;
                queue.add(new int[]{x, y, z});
            }
        }
        return sky;
    }
}
