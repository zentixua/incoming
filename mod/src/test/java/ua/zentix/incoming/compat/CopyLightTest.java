package ua.zentix.incoming.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Sky light of a chunk copy: the short queue gives what passing every lit cell through it gives. */
class CopyLightTest {
    private static final int SECTIONS = 8, HEIGHT = SECTIONS * 16;

    @Test
    void skyLightIsThatOfEveryLitCellSpreading() {
        Random random = new Random(5);
        // the one from the round before, with its cells and its light
        CopyLight kept = new CopyLight();
        for (int round = 0; round < 12; round++) {
            byte[] opacity = new byte[SECTIONS * 4096];
            for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                int top = 10 + random.nextInt(round < 6 ? 6 : 90);
                for (int y = 0; y <= top; y++) if (random.nextInt(4) > 0) opacity[CopyLight.cell(x, y, z)] = 15;
                // a roof with air under it, water, leaves
                if (random.nextInt(5) == 0) opacity[CopyLight.cell(x, 100 + random.nextInt(20), z)] = 15;
                for (int y = top + 1; y < top + 4; y++) if (random.nextInt(3) == 0) opacity[CopyLight.cell(x, y, z)] = (byte) (1 + random.nextInt(3));
            }
            CopyLight light = kept.ofOpacity(opacity);
            int[] all = every(opacity);
            for (int i = 0; i < all.length; i++) assertEquals(all[i], light.sky[i], "cell " + i + " of round " + round);
        }
    }

    /** A section keeps its states by one of the game's four palettes, from one state for all cells to the numbers of all states: each gives every cell's own opacity and lamp. */
    @Test
    void everyPaletteGivesTheLightOfItsBlocks() {
        LodSectionsGlobalPaletteTest.bootstrap();
        List<BlockState> all = new ArrayList<>();
        for (BlockState s : Block.BLOCK_STATE_REGISTRY) all.add(s);
        Random random = new Random(7);
        for (int states : new int[]{1, 6, 60, 600}) {
            LevelChunkSection[] chunk = new LevelChunkSection[3]; // the last stays null: air
            for (int s = 0; s < 2; s++) {
                chunk[s] = new LevelChunkSection(LodSectionsGlobalPaletteTest.biomes);
                for (int i = 0; i < 4096; i++) {
                    BlockState one = states == 1 ? Blocks.STONE.defaultBlockState() : random.nextInt(3) > 0 ? Blocks.AIR.defaultBlockState()
                            : i % 97 == 0 ? Blocks.SEA_LANTERN.defaultBlockState() : all.get((i * 31 % states) * 17 % all.size());
                    chunk[s].setBlockState(i & 15, i >> 8, i >> 4 & 15, one, false);
                }
            }
            CopyLight light = new CopyLight().of(chunk, true);
            byte[] opacity = new byte[3 * 4096];
            int[] block = new int[3 * 4096];
            for (int i = 0; i < 2 * 4096; i++) {
                BlockState s = chunk[i >> 12].getBlockState(i & 15, i >> 8 & 15, i >> 4 & 15);
                opacity[i] = (byte) Math.clamp(s.getLightBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO), 0, 15);
                block[i] = Math.clamp(s.getLightEmission(EmptyBlockGetter.INSTANCE, BlockPos.ZERO), 0, 15);
            }
            CopyLight sky = new CopyLight().ofOpacity(opacity);
            assertArrayEquals(sky.sky, light.sky, states + " states");
            boolean brighter = true;
            while (brighter) {
                brighter = false;
                for (int i = 0; i < block.length; i++) for (int[] w : WAYS) {
                    int x = (i & 15) + w[0], y = (i >> 8) + w[1], z = (i >> 4 & 15) + w[2];
                    if (x < 0 || x > 15 || z < 0 || z > 15 || y < 0 || y >= 48) continue;
                    int lit = block[CopyLight.cell(x, y, z)] - Math.max(1, opacity[i]);
                    if (lit > block[i]) {
                        block[i] = lit;
                        brighter = true;
                    }
                }
            }
            for (int i = 0; i < block.length; i++) assertEquals(block[i], light.block[i], "lamp light of cell " + i + ", " + states + " states");
        }
    }

    /** One instance goes from a tall lit chunk to a low dark one and to a dimension without a sky: each is lit as by a new one. */
    @Test
    void nothingOfTheChunkBeforeIsLeft() {
        LodSectionsGlobalPaletteTest.bootstrap();
        CopyLight kept = new CopyLight();
        for (int top : new int[]{6, 0, 3, 7, 1}) for (boolean sky : new boolean[]{true, false}) {
            LevelChunkSection[] chunk = new LevelChunkSection[8];
            for (int s = 0; s <= top; s++) {
                chunk[s] = new LevelChunkSection(LodSectionsGlobalPaletteTest.biomes);
                for (int i = 0; i < 4096; i++) if (i % 5 == s % 5) chunk[s].setBlockState(i & 15, i >> 8, i >> 4 & 15, (s == top ? Blocks.SEA_LANTERN : Blocks.STONE).defaultBlockState(), false);
            }
            CopyLight light = kept.of(chunk, sky), anew = new CopyLight().of(chunk, sky);
            for (int y = 0; y < 128; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                assertEquals(anew.block(x, y, z), light.block(x, y, z), "lamps at " + x + " " + y + " " + z + ", top " + top);
                assertEquals(anew.sky(x, y, z), light.sky(x, y, z), "sky at " + x + " " + y + " " + z + ", top " + top);
            }
            for (int s = 0; s < 8; s++) {
                assertEquals(anew.fullSky(s), light.fullSky(s));
                assertEquals(anew.skyLit(s), light.skyLit(s));
            }
        }
    }

    private static final int[][] WAYS = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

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
        while (!queue.isEmpty()) {
            int[] at = queue.poll();
            int light = sky[CopyLight.cell(at[0], at[1], at[2])];
            for (int[] way : WAYS) {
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
