package ua.zentix.incoming.exam;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The twenty buildings and the real cases that were written down before any law of the solid was run on them (docs/design/laws/twenty.md and laws-cases.md of the engine's design), in the game's blocks: {@code exam/cases.json},
 * made from their own code, plans and bands alike. Shakes, wind, snow and standing pressure ({@link Stirs}) only the engine has a law for.
 */
final class Plans {
    private static final JsonObject ALL = read("cases.json").getAsJsonObject();

    static {
        // wind, shakes, standing pressure: of the same plans and bands, and told to the engine in its language (stirs.json)
        JsonObject more = read("stirs.json").getAsJsonObject();
        more.getAsJsonObject("plans").entrySet().forEach(e -> ALL.getAsJsonObject("plans").add(e.getKey(), e.getValue()));
        ALL.getAsJsonArray("cases").addAll(more.getAsJsonArray("cases"));
    }

    private Plans() {}

    static JsonElement read(String name) {
        try (var in = new InputStreamReader(Plans.class.getResourceAsStream("/exam/" + name), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static BlockState block(char c) {
        Block b = switch (c) {
            case 'b' -> Blocks.OAK_PLANKS;
            case 'l' -> Blocks.OAK_LOG;
            case 'k' -> Blocks.BRICKS;
            case 's' -> Blocks.STONE_BRICKS;
            case 'c' -> Blocks.SMOOTH_STONE;
            case 'g' -> Blocks.GLASS;
            case 'r' -> Blocks.STONE;
            case 'v' -> Blocks.OAK_LEAVES;
            default -> throw new IllegalArgumentException("no block for " + c);
        };
        return b == Blocks.OAK_LEAVES ? b.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true) : b.defaultBlockState();
    }

    static int[] ints(JsonElement a) {
        JsonArray l = a.getAsJsonArray();
        int[] n = new int[l.size()];
        for (int i = 0; i < n.length; i++) n[i] = l.get(i).getAsInt();
        return n;
    }

    /** Its size along x, y and z. */
    static int[] size(String plan) {
        JsonObject p = ALL.getAsJsonObject("plans").getAsJsonObject(plan);
        int[] a = ints(p.get("from")), b = ints(p.get("to"));
        return new int[]{b[0] - a[0] + 1, b[1] - a[1] + 1, b[2] - a[2] + 1};
    }

    /** Builds it with its own origin at {@code o} blocks from the scene's middle. @return its blocks, lowest first, then by z and x */
    static List<BlockPos> build(Stage s, String plan, int ox, int oy, int oz) {
        JsonObject p = ALL.getAsJsonObject("plans").getAsJsonObject(plan);
        int[] a = ints(p.get("from")), b = ints(p.get("to"));
        String rows = p.get("rows").getAsString();
        List<BlockPos> all = new ArrayList<>();
        int w = b[0] - a[0] + 1, d = b[2] - a[2] + 1, i = 0, n = 0;
        for (int k = 0; k < rows.length(); k++) {
            char c = rows.charAt(k);
            if (Character.isDigit(c)) {
                n = n * 10 + c - '0';
                continue;
            }
            for (int m = Math.max(1, n); m > 0; m--, i++) {
                if (c == '.') continue;
                BlockPos at = s.at(ox + a[0] + i % w, oy + a[1] + i / w / d, oz + a[2] + i / w % d);
                s.set(at, block(c));
                all.add(at);
            }
            n = 0;
        }
        return all;
    }

    /** One scene a case. */
    static List<Scene> cases() {
        List<Scene> l = new ArrayList<>();
        for (JsonElement e : ALL.getAsJsonArray("cases")) {
            JsonObject c = e.getAsJsonObject();
            String plan = c.get("plan").getAsString();
            int[] size = size(plan);
            int x0 = -size[0] / 2, z0 = -size[2] / 2;
            if (Stirs.is(c)) {
                l.add(new Scene(c.get("id").getAsString(), "solid stirs", false, Math.max(size[0], size[2]) / 2 + 16, size[1] + 12, 8, 80, 1200, s -> {
                    List<BlockPos> blocks = build(s, plan, x0, 0, z0);
                    for (JsonElement b : c.getAsJsonArray("bands")) zone(s, blocks, b.getAsJsonObject(), x0, z0);
                }, s -> Stirs.come(s, c, size, x0, z0)));
                continue;
            }
            l.add(new Scene(c.get("id").getAsString(), c.has("kg") ? "burst solid" : "solid", false, Math.max(size[0], size[2]) / 2 + 16, size[1] + 12, 8, 40, 1200, s -> {
                List<BlockPos> blocks = build(s, plan, x0, 0, z0);
                for (JsonElement b : c.getAsJsonArray("bands")) zone(s, blocks, b.getAsJsonObject(), x0, z0);
            }, s -> {
                if (c.has("kg")) {
                    int[] at = ints(c.get("at"));
                    s.way.charge(s.l, Vec3.atCenterOf(s.at(x0 + at[0], at[1], z0 + at[2])), c.get("kg").getAsDouble());
                    return;
                }
                Set<BlockPos> take = new HashSet<>();
                for (JsonElement b : c.getAsJsonArray("take")) {
                    int[] q = ints(b);
                    for (BlockPos p : BlockPos.betweenClosed(s.at(x0 + q[0], q[1], z0 + q[2]), s.at(x0 + q[3], q[4], z0 + q[5]))) if (!s.l.getBlockState(p).isAir()) take.add(p.immutable());
                }
                // what is taken by hand is not lost
                s.taken.addAll(take);
                s.way.take(s.l, take.stream().sorted().toList());
            }));
        }
        return l;
    }

    private static void zone(Stage s, List<BlockPos> blocks, JsonObject band, int x0, int z0) {
        List<BlockPos> in = new ArrayList<>();
        if (band.has("mask")) {
            int i = 0;
            boolean on = false;
            for (String run : band.get("mask").getAsString().split(" ")) {
                for (int n = Integer.parseInt(run); n > 0; n--, i++) if (on) in.add(blocks.get(i));
                on = !on;
            }
        } else for (JsonElement e : band.getAsJsonArray("in")) {
            int[] b = ints(e);
            for (BlockPos p : blocks) {
                int x = p.getX() - s.o.getX() - x0, y = p.getY() - s.o.getY(), z = p.getZ() - s.o.getZ() - z0;
                if (x >= b[0] && y >= b[1] && z >= b[2] && x <= b[3] && y <= b[4] && z <= b[5]) in.add(p);
            }
        }
        s.zone(band.get("of").getAsString(), in);
    }
}
