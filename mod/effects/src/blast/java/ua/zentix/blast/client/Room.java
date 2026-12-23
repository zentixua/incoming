package ua.zentix.blast.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jetbrains.annotations.Nullable;
import ua.zentix.matter.MatterBlocks;

/**
 * What the walls round an explosion leave of its fireball, which is drawn as a round picture and would show through them: its size and its rise stay
 * within the nearest wall until the walls break, then it grows out. The smoke needs none of it: the matter engine knows every block.
 */
public final class Room {
    /** How fast a ball let out of its room grows to its size, m a tick (est.: a fuel ball's own first growth, tens of metres a second). */
    private static final double LET_OUT = 2;

    private double now = Double.POSITIVE_INFINITY, before = Double.POSITIVE_INFINITY;
    private boolean within;

    /**
     * @param near the nearest wall, m; infinite in the open
     * @param box  how far the room goes from its middle, m: to -x, +x, -y, +y, -z, +z; null in the open
     */
    public record Walls(double near, @Nullable double[] box) {
        /** Whether a place, from the middle, is in the room, or half a metre into its walls. */
        public boolean hold(double x, double y, double z) {
            return box != null && x > -box[0] - .5 && x < box[1] + .5 && y > -box[2] - .5 && y < box[3] + .5 && z > -box[4] - .5 && z < box[5] + .5;
        }
    }

    /** Way from a point to the first block along an offset, m; infinite: none. */
    public interface Way {
        double to(double dx, double dy, double dz);
    }

    /** The walls are looked for from no farther over or under a burst, m. */
    private static final double OVER = 1.5;

    /** Once a tick; {@code at}: the burst; {@code reach}: how far from the burst its ball gets by its law now, m: a room that wide holds nothing of it back. */
    public void tick(ClientLevel level, Vec3 at, double reach) {
        before = now;
        Vec3 middle = middle(level, at), eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Walls walls = of(way(level, middle), MatterBlocks.INSIDE);
        // along a tunnel the walls are far; who looks in by a window or down a hole stands under the sky
        within |= walls.hold(eye.x - middle.x, eye.y - middle.y, eye.z - middle.z)
                || walls.box != null && !level.canSeeSky(BlockPos.containing(eye)) && hit(level, eye, middle).getType() == HitResult.Type.MISS;
        if (walls.near < Double.POSITIVE_INFINITY) now = walls.near;
        else if (now < Double.POSITIVE_INFINITY) now = letOut(now, reach);
    }

    /**
     * What the walls leave of the ball in the frame, m; infinite in the open. For who is in the room its gas fills it whole, and the walls in sight cut the
     * picture: nothing is held.
     */
    public double at(float partial) {
        if (within) return Double.POSITIVE_INFINITY;
        return before < now && now < Double.POSITIVE_INFINITY ? before + (now - before) * partial : now;
    }

    /**
     * Looks to the sides, up and to the corners between. A room is where {@code shut} of the {@link MatterBlocks#WAYS} or more end at a wall within
     * {@link MatterBlocks#HALL}: a ball in a street or a wide yard stays the law's, and a window, a door or the hole a bomb came in by does not let it out
     * through the other walls.
     */
    public static Walls of(Way way, int shut) {
        double least = Double.POSITIVE_INFINITY;
        double[] box = new double[6], most = new double[6];
        int n = 0;
        for (int j = 1; j >= 0; j--) for (int i = -1; i <= 1; i++) for (int k = -1; k <= 1; k++) {
            if (i == 0 && j == 0 && k == 0) continue;
            int[] to = {i, j, k};
            double far = Math.sqrt(i * i + j * j + k * k), s = MatterBlocks.HALL / far, d = way.to(s * i, s * j, s * k);
            if (d == Double.POSITIVE_INFINITY) continue;
            n++;
            least = Math.min(least, d);
            for (int a = 0; a < 3; a++) {
                if (to[a] == 0) continue;
                int side = 2 * a + (to[a] > 0 ? 1 : 0);
                most[side] = Math.max(most[side], d / far);
                if (far == 1) box[side] = d;
            }
        }
        if (n < shut) return new Walls(Double.POSITIVE_INFINITY, null);
        // a side whose middle is a window ends where the wall round it does
        for (int i = 0; i < 6; i++) if (box[i] == 0) box[i] = most[i];
        box[2] = OVER;
        return new Walls(Math.max(1, least), box);
    }

    /** Whether a burst at {@code at} is shut in on all sides, without a window. */
    public static boolean closed(ClientLevel level, Vec3 at) {
        return of(way(level, middle(level, at)), MatterBlocks.WAYS).box != null;
    }

    private static BlockHitResult hit(ClientLevel level, Vec3 from, Vec3 to) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
    }

    /** How far it is free up or down from a place; a burst that sits in the block it hit is on that block. */
    private static Vec3 free(ClientLevel level, Vec3 at, double high) {
        Vec3 to = at.add(0, high, 0);
        BlockHitResult hit = hit(level, at, to);
        return hit.getType() == HitResult.Type.MISS ? to : !hit.isInside() ? hit.getLocation() : high > 0 ? to : at;
    }

    /** Of the height that is free there: what a burst lies on is no wall, nor is a ceiling it hangs under. */
    private static Vec3 middle(ClientLevel level, Vec3 at) {
        return free(level, at, 2 * OVER).lerp(free(level, at, -2 * OVER), .5);
    }

    private static Way way(ClientLevel level, Vec3 from) {
        return (dx, dy, dz) -> {
            BlockHitResult hit = hit(level, from, from.add(dx, dy, dz));
            // a burst that sits in the block it hit knows no room
            return hit.getType() == HitResult.Type.MISS || hit.isInside() ? Double.POSITIVE_INFINITY : hit.getLocation().distanceTo(from);
        };
    }

    /** Room a tick after the walls broke, m: wider by {@link #LET_OUT}, none once it holds all of {@code reach}. */
    public static double letOut(double room, double reach) {
        return room + LET_OUT > reach ? Double.POSITIVE_INFINITY : room + LET_OUT;
    }

    /**
     * Share of its way from the burst a ball held to radius {@code r} of its law's goes: its top stays under the ceiling and its side within the
     * walls, so a ball that fills its room does not move.
     *
     * @param way  the law's way, m
     * @param room what the walls leave, m; infinite in the open
     */
    public static double held(double r, double law, double way, double room) {
        double k = law > 0 ? r / law : 1;
        return way * k <= room - r ? k : Math.max(0, room - r) / way;
    }
}
