package ua.zentix.blast.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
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

    /** So many radii of its ball at its widest are walls looked for (est.): a cave is seldom round. By {@link MatterBlocks#HALL} alone a cave 40 m wide held nothing, and the ball of 10 t in it stood over the land. */
    private static final double ROUND = 1.5;

    /** How far off a wall still holds the ball, m. */
    private final double far;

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

    /** Way from a place, given from the middle, to the first block along an offset, m; infinite: none. */
    public interface Way {
        double to(double x, double y, double z, double dx, double dy, double dz);
    }

    /** The walls are looked for from no farther over or under a burst, m. */
    private static final double OVER = 1.5;

    /** Round a ball that grows to a radius of {@code widest}, m. */
    public Room(double widest) {
        far = Math.max(MatterBlocks.HALL, ROUND * widest);
    }

    /** Once a tick; {@code at}: the burst; {@code reach}: how far from the burst its ball gets by its law now, m: a room that wide holds nothing of it back. */
    public void tick(ClientLevel level, Vec3 at, double reach) {
        before = now;
        Vec3 middle = middle(level, at), eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Walls walls = of(way(level, middle, true), MatterBlocks.INSIDE, MatterBlocks.HALL);
        // farther off only what is no tree holds a ball: a wood round a great one is not its cave
        if (walls.box == null && far > MatterBlocks.HALL) walls = of(way(level, middle, false), MatterBlocks.INSIDE, far);
        within |= walls.hold(eye.x - middle.x, eye.y - middle.y, eye.z - middle.z)
                || walls.box != null && covered(level, eye, middle) && hit(level, eye, middle).getType() == HitResult.Type.MISS;
        // the ball stands at the burst: one under the ceiling has less over it than the middle has
        if (walls.near < Double.POSITIVE_INFINITY) now = Math.max(LEAST, Math.min(walls.near, walls.box[3] - Math.max(0, at.y - middle.y)));
        else if (now < Double.POSITIVE_INFINITY) now = letOut(now, reach);
    }

    /** Whether two places are in one covered space: along a tunnel the walls are far, but who looks in from a tree, another house or down a hole has sky between. */
    private static boolean covered(ClientLevel level, Vec3 a, Vec3 b) {
        for (int i = 0; i <= 4; i++) if (level.canSeeSky(BlockPos.containing(a.lerp(b, i / 5.)))) return false;
        return true;
    }

    /**
     * What the walls leave of the ball in the frame, m; infinite in the open. For who is in the room its gas fills it whole, and the walls in sight cut the
     * picture: nothing is held.
     */
    public double at(float partial) {
        return within ? Double.POSITIVE_INFINITY : hold(partial);
    }

    private double hold(float partial) {
        return before < now && now < Double.POSITIVE_INFINITY ? before + (now - before) * partial : now;
    }

    /** A ball is never held to less, m. */
    private static final double LEAST = 1;

    /**
     * Looks to the sides, up and to the corners between. A room is where {@code shut} of the {@link MatterBlocks#WAYS} or more end at a wall within
     * {@code reach} m: a ball in a street or a wide yard stays the law's, and a window, a door or the hole a bomb came in by does not let it out
     * through the other walls. Walls without a roof are no room: out of a yard, a pit or a shaft the ball rises.
     */
    public static Walls of(Way way, int shut, double reach) {
        double least = Double.POSITIVE_INFINITY;
        double[] box = new double[6], most = new double[6];
        int left = MatterBlocks.WAYS - shut;
        int[] gone = new int[6];
        for (int j = 1; j >= 0; j--) for (int i = -1; i <= 1; i++) for (int k = -1; k <= 1; k++) {
            if (i == 0 && j == 0 && k == 0) continue;
            int[] to = {i, j, k};
            double far = Math.sqrt(i * i + j * j + k * k), s = reach / far, d = way.to(0, 0, 0, s * i, s * j, s * k);
            if (d == Double.POSITIVE_INFINITY) {
                if (--left < 0) return OPEN;
                // a side open along its middle and both its corners has no wall
                if (j == 0 && (i != 0 && ++gone[i > 0 ? 1 : 0] == 3 || k != 0 && ++gone[k > 0 ? 5 : 4] == 3)) return OPEN;
                continue;
            }
            least = Math.min(least, d);
            for (int a = 0; a < 3; a++) {
                if (to[a] == 0) continue;
                int side = 2 * a + (to[a] > 0 ? 1 : 0);
                most[side] = Math.max(most[side], d / far);
                if (far == 1) box[side] = d;
            }
        }
        // a side whose middle is a window ends where the wall round it does
        for (int i = 0; i < 6; i++) if (box[i] == 0) box[i] = most[i];
        if (!roofed(way, box, reach)) return OPEN;
        box[2] = OVER;
        return new Walls(Math.max(LEAST, least), box);
    }

    private static final Walls OPEN = new Walls(Double.POSITIVE_INFINITY, null);

    /** Whether something is over most of five places: the middle and halfway to each side. A hole in a ceiling leaves it a ceiling, a beam makes none. */
    private static boolean roofed(Way way, double[] box, double reach) {
        boolean here = over(way, 0, 0, reach), a = over(way, -box[0] / 2, 0, reach), b = over(way, box[1] / 2, 0, reach), c = over(way, 0, -box[4] / 2, reach), d = over(way, 0, box[5] / 2, reach);
        return here ? (a || b) && (c || d) : a && b && (c || d) || c && d && (a || b);
    }

    private static boolean over(Way way, double x, double z, double reach) {
        return way.to(x, 0, z, 0, reach, 0) < Double.POSITIVE_INFINITY;
    }

    /** Whether a burst at {@code at} is shut in on all sides, without a window. */
    public static boolean closed(ClientLevel level, Vec3 at) {
        return of(way(level, middle(level, at), true), MatterBlocks.WAYS, MatterBlocks.HALL).box != null;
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

    private static Way way(ClientLevel level, Vec3 from, boolean leaves) {
        return (x, y, z, dx, dy, dz) -> {
            Vec3 at = from.add(x, y, z);
            BlockHitResult hit = hit(level, at, at.add(dx, dy, dz));
            // a burst that sits in the block it hit knows no room
            return hit.getType() == HitResult.Type.MISS || hit.isInside() || !leaves && level.getBlockState(hit.getBlockPos()).is(BlockTags.LEAVES) ? Double.POSITIVE_INFINITY : hit.getLocation().distanceTo(at);
        };
    }

    /** {@link #held(double, double, double, double)} in the frame; whole for who is in the room, the ball does not leave it through the ceiling. */
    public double held(double r, double law, double way, float partial) {
        double room = hold(partial);
        return held(Math.min(r, room), law, way, room);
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
