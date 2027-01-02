package ua.zentix.incoming.exam;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import ua.zentix.laws.v1.Cause;
import ua.zentix.laws.v1.Gift;
import ua.zentix.laws.v1.Laws;
import ua.zentix.laws.v1.Rule;
import ua.zentix.world.LawsOf;

import java.util.UUID;

/** Cases of wind, of the ground shaken and of air that presses for a time: said to the engine as any mod says them. Today's way has no law for them, so without the engine they are not played. */
final class Stirs {
    private Stirs() {}

    static boolean is(JsonObject c) {
        return c.has("wind") || c.has("shake") || c.has("press");
    }

    static void come(Stage s, JsonObject c, int[] size, int x0, int z0) {
        Laws laws = LawsOf.level(s.l);
        if (laws == null) throw new IllegalStateException("needs the engine (-Dzentix.laws=true)");
        Cause by = Cause.of("exam", UUID.randomUUID(), null);
        if (c.has("press")) {
            press(s, laws, by, c, size, x0, z0);
            return;
        }
        Rule all = Rule.at(LawsOf.spot(s.l, s.at(0, size[1] / 2, 0)), Math.hypot(Math.hypot(size[0], size[2]), size[1]) / 2 + 3, by);
        boolean x = !c.has("way") || c.get("way").getAsInt() == 0, wind = c.has("wind");
        double v = wind ? c.get("wind").getAsDouble() : c.get("shake").getAsDouble() * 9.81;
        // a gust of three seconds; the twenty's shakes last five, the real ones ten
        laws.hold(all.plus(wind ? "wind" : "ground", x ? v : 0, 0, x ? 0 : v).over(wind ? 3 : c.has("way") ? 10 : 5));
    }

    /** On each face that looks into that air, what the other side does not hold; it falls off to nought, so it pushes half as long. Under a tick it cannot last. */
    private static void press(Stage s, Laws laws, Cause by, JsonObject c, int[] size, int x0, int z0) {
        double seconds = c.get("seconds").getAsDouble();
        JsonArray pa = c.getAsJsonArray("pa"), boxes = c.getAsJsonArray("press");
        for (BlockPos p : BlockPos.betweenClosed(s.at(x0, 0, z0), s.at(x0 + size[0] - 1, size[1] - 1, z0 + size[2] - 1))) {
            if (!Land.matter(Block.getId(s.l.getBlockState(p)))) continue;
            double[] at = new double[6];
            for (Direction d : Direction.values()) {
                BlockPos q = p.relative(d).subtract(s.o);
                for (int k = 0; k < boxes.size(); k++) {
                    int[] b = Plans.ints(boxes.get(k));
                    int x = q.getX() - x0, y = q.getY(), z = q.getZ() - z0;
                    if (x >= b[0] && y >= b[1] && z >= b[2] && x <= b[3] && y <= b[4] && z <= b[5]) at[d.get3DDataValue()] = pa.get(k).getAsDouble();
                }
            }
            for (Direction d : Direction.values()) {
                double on = at[d.get3DDataValue()] - at[d.getOpposite().get3DDataValue()];
                if (on <= 0) continue;
                Gift g = Gift.at(LawsOf.spot(s.l, p), 0, by);
                laws.give(seconds > 100 ? g.push(-on * d.getStepX(), -on * d.getStepY(), -on * d.getStepZ()).steady() : g.push(-on * seconds / 2 * d.getStepX(), -on * seconds / 2 * d.getStepY(), -on * seconds / 2 * d.getStepZ()).over(seconds / 2), .1);
            }
        }
    }
}
