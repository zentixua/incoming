package ua.zentix.destruction.client.sweep;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import ua.zentix.destruction.client.sweep.FarSides.Kind;
import ua.zentix.destruction.client.sweep.FarSides.Quad;
import ua.zentix.destruction.client.sweep.FarSides.Side;

/**
 * The colour of each side of a block far away against what Voxy 0.2.16 makes of the same model and textures. The numbers of the table are its own: its rasterizer and its mips, run once over
 * the models below, the last mip averaged.
 */
class FarSidesTest {
    private static final int DOWN = 0, UP = 1, NORTH = 2, SOUTH = 3, WEST = 4, EAST = 5;

    private static BufferedImage texture(String name) {
        try (InputStream in = FarSidesTest.class.getResourceAsStream("/assets/minecraft/textures/block/" + name + ".png")) {
            return ImageIO.read(in);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A box of a model, in sixteenths of a block, with the game's usual places in the texture; textures: down, up, sides; null: no such side. */
    static void box(List<Quad> out, boolean tinted, String down, String up, String sides, float... b) {
        for (int d = 0; d < 6; d++) {
            String name = d == DOWN ? down : d == UP ? up : sides;
            if (name == null) continue;
            BufferedImage t = texture(name);
            float x0 = b[0] / 16, y0 = b[1] / 16, z0 = b[2] / 16, x1 = b[3] / 16, y1 = b[4] / 16, z1 = b[5] / 16;
            float[] c = switch (d) {
                case DOWN -> new float[] {x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1};
                case UP -> new float[] {x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0};
                case NORTH -> new float[] {x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0};
                case SOUTH -> new float[] {x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1};
                case WEST -> new float[] {x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1};
                default -> new float[] {x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0};
            };
            float u0 = switch (d) { case NORTH -> 1 - x1; case WEST -> z0; case EAST -> 1 - z1; default -> x0; }, u1 = switch (d) { case NORTH -> 1 - x0; case WEST -> z1; case EAST -> 1 - z0; default -> x1; };
            float v0 = d == DOWN ? 1 - z1 : d == UP ? z0 : 1 - y1, v1 = d == DOWN ? 1 - z0 : d == UP ? z1 : 1 - y0;
            out.add(new Quad(c, new float[] {u0, v0, u0, v1, u1, v1, u1, v0}, (u, v) -> t.getRGB(Math.clamp((int) (u * 16), 0, 15), Math.clamp((int) (v * 16), 0, 15)), tinted));
        }
    }

    static List<Quad> cube(String all) {
        return cube(all, all, all, false);
    }

    static List<Quad> cube(String down, String up, String sides, boolean tinted) {
        List<Quad> out = new ArrayList<>();
        box(out, tinted, down, up, sides, 0, 0, 0, 16, 16, 16);
        return out;
    }

    static List<Quad> model(String name) {
        List<Quad> out = new ArrayList<>();
        switch (name) {
            case "slab" -> box(out, false, "smooth_stone", "smooth_stone", "smooth_stone_slab_side", 0, 0, 0, 16, 8, 16);
            case "stairs" -> {
                box(out, false, "bricks", "bricks", "bricks", 0, 0, 0, 16, 8, 16);
                box(out, false, null, "bricks", "bricks", 8, 8, 0, 16, 16, 16);
            }
            case "log" -> out.addAll(cube("oak_log_top", "oak_log_top", "oak_log", false));
            case "leaves" -> out.addAll(cube("oak_leaves", "oak_leaves", "oak_leaves", true));
            case "grass" -> {
                box(out, false, "dirt", null, "grass_block_side", 0, 0, 0, 16, 16, 16);
                box(out, true, null, "grass_block_top", null, 0, 0, 0, 16, 16, 16);
                box(out, true, null, null, "grass_block_side_overlay", 0, 0, 0, 16, 16, 16);
            }
            default -> out.addAll(cube(name));
        }
        return out;
    }

    static Kind kind(String name) {
        return name.endsWith("stained_glass") ? Kind.SHEER : name.equals("glass") || name.equals("grass") ? Kind.CUTOUT : Kind.SOLID;
    }

    /** Block, side, red, green, blue, share of the light behind kept back in thousandths, share tinted in thousandths, depth in thousandths. */
    private static final String TABLE = """
            bricks 1 153 101 89 1000 0 0
            bricks 2 153 101 89 1000 0 0
            oak_planks 1 166 134 81 1000 0 0
            oak_planks 2 166 134 81 1000 0 0
            white_concrete 1 208 213 214 1000 0 0
            white_concrete 2 208 213 214 1000 0 0
            gray_concrete 1 54 58 62 1000 0 0
            gray_concrete 2 54 58 62 1000 0 0
            glass 0 177 214 218 254 0 0
            glass 1 182 217 220 254 0 0
            glass 2 176 213 218 254 0 0
            light_blue_stained_glass 1 102 153 216 458 0 0
            light_blue_stained_glass 2 102 153 216 458 0 0
            slab 0 207 207 207 1000 0 0
            slab 1 207 207 207 1000 0 500
            slab 2 220 220 220 1000 0 0
            stairs 0 153 101 89 1000 0 0
            stairs 1 153 101 89 1000 0 250
            stairs 2 158 102 88 750 0 0
            stairs 3 157 100 87 750 0 0
            stairs 4 153 101 89 1000 0 250
            stairs 5 153 101 89 1000 0 0
            leaves 0 148 149 148 1000 1000 0
            leaves 1 149 150 149 1000 1000 0
            leaves 2 150 150 150 1000 1000 0
            log 1 157 126 76 1000 0 0
            log 2 113 88 52 1000 0 0
            grass 0 138 99 70 1000 0 0
            grass 1 200 200 200 1000 1000 0
            grass 2 138 110 91 1000 176 0
            """;

    @Test
    void sidesAreAsVoxyMakesThem() {
        StringBuilder wrong = new StringBuilder();
        // which of two texels as near fills a hole is not one law: glass, mostly holes, may differ by a little
        for (String line : TABLE.strip().lines().toList()) {
            String[] n = line.strip().split(" ");
            Side s = FarSides.sides(model(n[0]), kind(n[0]))[Integer.parseInt(n[1])];
            int[] want = new int[6];
            for (int i = 0; i < 6; i++) want[i] = Integer.parseInt(n[i + 2]);
            int[] is = {s.rgb() >> 16 & 255, s.rgb() >> 8 & 255, s.rgb() & 255, Math.round(s.alpha() * 1000), Math.round(s.tinted() * 1000), Math.round(s.depth() * 1000)};
            for (int i = 0; i < 6; i++) if (Math.abs(want[i] - is[i]) > (i < 3 ? n[0].equals("glass") ? 4 : 2 : 6)) wrong.append(String.format(Locale.ROOT, "%n%s: %d is %d", line, i, is[i]));
        }
        assertEquals("", wrong.toString());
    }

    @Test
    void whatHidesAndWhatLightsASide() {
        Side[] brick = FarSides.sides(model("bricks"), Kind.SOLID), slab = FarSides.sides(model("slab"), Kind.SOLID), glass = FarSides.sides(model("glass"), Kind.CUTOUT), leaves = FarSides.sides(model("leaves"), Kind.SOLID);
        assertTrue(brick[UP].hides() && !brick[UP].own() && leaves[UP].hides(), "a full side, and a crown is one");
        assertFalse(glass[UP].hides());
        assertTrue(slab[UP].own() && !slab[UP].hidden(), "half a block in: its own light, and seen under a block that covers it");
        assertTrue(slab[DOWN].hides() && !slab[NORTH].hides());
        assertEquals(.5, slab[NORTH].to()[1], 1e-6);
        assertNull(FarSides.sides(List.of(), Kind.SOLID)[UP]);
    }

    /** Fog that ends with the world's own last chunk is not for what stands beyond it; the one set for the far terrain is. */
    @Test
    void hazeOfTheFarTerrainStays() {
        assertTrue(Sweep.ownEdge(192, 192));
        assertFalse(Sweep.ownEdge(6144, 192));
        assertFalse(Sweep.ownEdge(1e9f, 192));
    }
}
