package ua.zentix.blast.run;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.transformer.meta.MixinMerged;
import ua.zentix.base.api.Craft;

/**
 * How one explosion of the game that is ours sees the bodies round it. The game draws 27 lines to a primed TNT, twice for each, and for every block on
 * every line looks up the chunk two times over: that is most of what many explosions cost. Here each look asks the world once for a block, whichever of
 * its lines meet there, and the next look asks again: between two looks a hurt body may have changed the world, between two lines nothing runs. The look
 * for a body's push ends as that for its harm if every block on the way is found the same. The points of a body, their count and what is made of them
 * stay the game's. Among many bodies the places round the charge are counted once, and who has only air before it is open without a line; any change of a block
 * ends that count. A line ends where the game's own would. Where a craft may stand between, or a mod that is not known to end its lines there ({@link #SAME})
 * has replaced {@code clip} as a whole, theirs are asked. Known limit: a mod that only hooks into the game's {@code clip}, or into its call from the count, is not noticed.
 */
public final class Sight {
    /** An explosion of the game. */
    public interface Seeing {
        /** While its bodies are gone through and it is ours, else null. */
        @Nullable Sight zentix$sight();
    }

    /** Mods whose own {@code clip} ends where the game's does: Sable's, but for its craft; Lithium's, the game's written faster. */
    private static final List<String> SAME = List.of("dev.ryanhcode.sable.", "net.caffeinemc.mods.lithium.");
    /** Whose lines are the game's. A mod nobody has tried is asked itself. */
    private static final ClassValue<Boolean> GAMES = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> c) {
            try {
                var clip = c.getMethod("clip", ClipContext.class);
                MixinMerged by = clip.getAnnotation(MixinMerged.class);
                return clip.getDeclaringClass() == BlockGetter.class && (by == null || SAME.stream().anyMatch(by.mixin()::startsWith));
            } catch (NoSuchMethodException | LinkageError e) {
                return false;
            }
        }
    };
    /** Whether blocks of the class have no word of their own about their shape: a whole cube to everyone, or nothing. */
    private static final ClassValue<Boolean> PLAIN = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> block) {
            try {
                for (Class<?> c = block; c != BlockBehaviour.class; c = c.getSuperclass()) for (Method m : c.getDeclaredMethods()) if (m.getName().equals("getCollisionShape") || m.getName().equals("getShape")) return false;
                return true;
            } catch (LinkageError e) { // a class another mod left broken
                return false;
            }
        }
    };
    /** Chunks held along a side; blocks round a look that are remembered at most, further ones are asked for by every line. */
    private static final int CHUNKS = 4, MOST = 1 << 15;
    private static final boolean SABLE = ModList.get().isLoaded("sable");
    private static final BlockHitResult HIT = new BlockHitResult(Vec3.ZERO, Direction.DOWN, BlockPos.ZERO, false);
    private static final List<AABB> WHOLE = List.of(new AABB(0, 0, 0, 1, 1, 1));
    /** Whose lines to which body are being drawn now; null: the game's own. Server thread. */
    private static @Nullable Sight now;
    /** Lines drawn, since the start: for tests. */
    public static long drawn;

    // what the look under way has met, cell by cell of the box round its lines; the arrays are kept for the next
    private static int[] met = {};
    private static BlockState[] states = {};
    private static VoxelShape[] shapes = {};
    /** Of all explosions, never begun anew: one inside another must not take its look for its own. */
    private static int look;
    /** Those cells in order, and how many; -1: some blocks were outside the box. */
    private static int[] cells = {};
    private static int count;
    private int x, y, z, wide, high, deep;
    /** The last look that ended: for the body's push the game looks as it did for its harm. */
    private @Nullable Entity body;
    private @Nullable AABB box;
    private @Nullable Vec3 at;
    private int done;
    /** Some lines of the look were not followed, so it holds only until the next change of any block: {@link #changes} as it ended. */
    private boolean skipped;
    private int ended;
    private float share;
    private BlockHitResult miss;

    private final Level level;
    private final int bottom, top;
    /** The chunks of the lines, by the last bits of their place. */
    private final LevelChunk[] chunks = new LevelChunk[CHUNKS * CHUNKS];

    /** Blocks round the middle of an explosion that are looked over for {@link #thick}, and a hair for the ends of a line. */
    private static final int ROUND = 10, SIDE = 2 * ROUND + 1;
    private static final double HAIR = 1e-5;
    /** Not air, counted over all places before this one in every direction: one box of the world is asked with eight of them. Of the explosion {@link #of} was last asked for. */
    private static final int[] thick = new int[(SIDE + 1) * (SIDE + 1) * (SIDE + 1)];
    /** The same places one by one: how each stops a line. Any other than these two is asked for by every look, for its shape may depend on the body. */
    private static final byte AIR = 0, CUBE = 1, OTHER = 2;
    private static final byte[] kinds = new byte[SIDE * SIDE * SIDE];
    private static @Nullable Sight counted;
    /** The place {@link #thick} begins at. */
    private int ox, oy, oz;
    /** Looks without it, before {@link #thick} is counted for those to come. */
    private static final int FEW = 6;
    private int looks;
    /** Changes of blocks in all worlds of the server, since the start; those that {@link #thick} knows of. */
    public static int changes;
    private static int since;
    /** {@link #thick} cannot be had: a chunk is not there. */
    private boolean blind;
    /** No craft can be between the middle and whoever the explosion reaches. */
    private final boolean clear;
    private final Vec3 middle;
    private final double reach;

    private Sight(Level level, Vec3 middle, double reach) {
        this.level = level;
        this.middle = middle;
        this.reach = reach;
        clear = !craft(middle, AABB.ofSize(middle, 2 * reach, 2 * reach, 2 * reach));
        bottom = level.getMinBuildHeight();
        top = level.getMaxBuildHeight();
    }

    /** For an explosion whose rays are ours; null: the game looks for itself. */
    public static @Nullable Sight of(Level level, Vec3 middle, float power) {
        return GAMES.get(level.getClass()) ? new Sight(level, middle, 2 * power + 2) : null;
    }

    /** The explosion has gone through its bodies: nothing holds its world longer. */
    public void done() {
        if (counted == this) counted = null;
    }

    /**
     * Whether nothing but air is where lines between the two may go; false as well when it is not known.
     */
    private boolean open(double x0, double y0, double z0, double x1, double y1, double z1) {
        if (counted != this || since != changes) return false;
        int a = Mth.floor(x0 - HAIR) - ox, b = Mth.floor(y0 - HAIR) - oy, c = Mth.floor(z0 - HAIR) - oz;
        int d = Mth.floor(x1 + HAIR) - ox + 1, e = Mth.floor(y1 + HAIR) - oy + 1, f = Mth.floor(z1 + HAIR) - oz + 1;
        if (a < 0 || b < 0 || c < 0 || d > SIDE || e > SIDE || f > SIDE) return false;
        return thick[sum(d, e, f)] - thick[sum(a, e, f)] - thick[sum(d, b, f)] - thick[sum(d, e, c)] + thick[sum(a, b, f)] + thick[sum(a, e, c)] + thick[sum(d, b, c)] - thick[sum(a, b, c)] == 0;
    }

    /**
     * Whether a line up from here leaves the block it begins on alone: it begins on the very top of it and rises by more than a hair before it is over the next one
     * ({@link #off}). Most bodies stand on something. Not over a block with a shape of its own: a fence is higher than its place ({@link #flat}).
     */
    private static boolean stands(double from, double to) {
        return from == Mth.floor(from) && to - from > .05;
    }

    private static boolean off(double x) {
        double in = x - Mth.floor(x);
        return in > 1e-3 && in < 1 - 1e-3;
    }

    /** The same for every place on a side of a body that the game counts lines from. */
    private static boolean off(double from, double size) {
        double step = 1 / (size * 2 + 1), beside = (1 - Math.floor(1 / step) * step) / 2;
        for (double k = 0; k <= 1; k += step) if (!off(Mth.lerp(k, from, from + size) + beside)) return false;
        return true;
    }

    /** Whether under a floor, between these places, there are only whole cubes and air. */
    private boolean flat(double x0, double z0, double x1, double z1, double floor) {
        int b = Mth.floor(floor) - 1 - oy;
        if (counted != this || since != changes || b < 0 || b >= SIDE) return false;
        for (int a = Mth.floor(x0) - ox; a <= Mth.floor(x1) - ox; a++) for (int c = Mth.floor(z0) - oz; c <= Mth.floor(z1) - oz; c++)
            if (a < 0 || c < 0 || a >= SIDE || c >= SIDE || kinds[(b * SIDE + c) * SIDE + a] == OTHER) return false;
        return true;
    }

    private static int sum(int a, int b, int c) {
        return (b * (SIDE + 1) + c) * (SIDE + 1) + a;
    }

    /** Before a look at a body: it is worth counting only for many of them. */
    private void crowd() {
        if (counted == this && since == changes) return;
        counted = null;
        // no change ever seen: the hook that tells of them is not there
        if (++looks > FEW && !blind && changes != 0) {
            looks = 0;
            count();
        }
    }

    private void count() {
        ox = Mth.floor(middle.x) - ROUND;
        oy = Mth.floor(middle.y) - ROUND;
        oz = Mth.floor(middle.z) - ROUND;
        for (int x = ox >> 4; x <= ox + SIDE - 1 >> 4; x++) for (int z = oz >> 4; z <= oz + SIDE - 1 >> 4; z++) if (((ServerLevel) level).getChunkSource().getChunkNow(x, z) == null) {
            blind = true;
            return;
        }
        counted = this;
        since = changes;
        BlockState last = null;
        byte kind = AIR;
        for (int b = 0; b < SIDE; b++) {
            boolean in = oy + b >= bottom && oy + b < top;
            for (int c = 0; c < SIDE; c++) {
                int row = 0;
                for (int a = 0; a < SIDE; ) {
                    int x = ox + a, z = oz + c, end = Math.min(SIDE, a + 16 - (x & 15));
                    LevelChunkSection s = null;
                    if (in) {
                        LevelChunk chunk = chunk(x >> 4, z >> 4);
                        s = chunk.getSection(chunk.getSectionIndex(oy + b));
                        if (s.hasOnlyAir()) s = null;
                    }
                    for (; a < end; a++) {
                        byte here = AIR;
                        if (s != null) {
                            BlockState state = s.getBlockState(ox + a & 15, oy + b & 15, z & 15);
                            if (state != last) kind = kind(last = state);
                            here = kind;
                        }
                        if (here != AIR) row++;
                        kinds[(b * SIDE + c) * SIDE + a] = here;
                        thick[sum(a + 1, b + 1, c + 1)] = row + thick[sum(a + 1, b, c + 1)] + thick[sum(a + 1, b + 1, c)] - thick[sum(a + 1, b, c)];
                    }
                }
            }
        }
    }

    /** How much of the body is open to the explosion, by the game's count over our lines. */
    public float share(Vec3 at, Entity body, Operation<Float> count) {
        Sight before = now;
        AABB box = body.getBoundingBox();
        boolean ours = before == null && body.level() == level && (clear && at.equals(middle) && inside(box) || !craft(at, box));
        if (ours) {
            crowd();
            // the game counts lines from places in the body, and with one that is thin a little beside it
            double wide = box.getXsize() < .5 || box.getZsize() < .5 ? .5 : 0;
            double low = stands(box.minY, at.y) && off(box.minX, box.getXsize()) && off(box.minZ, box.getZsize()) && flat(box.minX, box.minZ, box.maxX + wide, box.maxZ + wide, box.minY) ? box.minY + 2 * HAIR : box.minY;
            if (open(Math.min(at.x, box.minX), Math.min(at.y, low), Math.min(at.z, box.minZ), Math.max(at.x, box.maxX + wide), Math.max(at.y, box.maxY), Math.max(at.z, box.maxZ + wide))) return 1;
            if (same(at, body, box)) return share;
        }
        try {
            now = ours ? this : null;
            if (ours) begin(at, box);
            float share = count.call(at, body);
            if (ours) keep(at, body, box, share);
            return share;
        } finally {
            now = before;
        }
    }

    private byte kind(BlockState s) {
        return s.isAir() ? AIR : PLAIN.get(s.getBlock().getClass()) && s.getCollisionShape(level, BlockPos.ZERO) == Shapes.block() ? CUBE : OTHER;
    }

    private boolean inside(AABB box) {
        return box.minX > middle.x - reach && box.minY > middle.y - reach && box.minZ > middle.z - reach && box.maxX < middle.x + reach && box.maxY < middle.y + reach && box.maxZ < middle.z + reach;
    }

    private void keep(Vec3 at, Entity body, AABB box, float share) {
        this.at = at;
        this.body = body;
        this.box = box;
        this.share = share;
        done = Sight.count < 0 ? 0 : look;
        ended = changes;
    }

    /** Whether the last look was this very one and every block it met is still the same, so that it would end the same. */
    private boolean same(Vec3 at, Entity body, AABB box) {
        if (done != look || done == 0 || skipped && ended != changes || body != this.body || !box.equals(this.box) || !at.equals(this.at)) return false;
        ClipContext line = new ClipContext(at, at, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, body);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int k = 0; k < count; k++) {
            int i = cells[k];
            p.set(x + i % wide, y + i / wide / deep, z + i / wide % deep);
            BlockState s = state(p);
            if (s != states[i] || shape(line, s, p) != shapes[i]) return false;
        }
        return true;
    }

    /** What of the block may stop a line to this body; null: nothing. */
    private @Nullable VoxelShape shape(ClipContext line, BlockState s, BlockPos p) {
        if (s.is(Blocks.AIR)) return null;
        VoxelShape shape = line.getBlockShape(s, level, p);
        return shape.isEmpty() ? null : shape;
    }

    private void begin(Vec3 at, AABB body) {
        AABB box = body.minmax(new AABB(at, at));
        miss = BlockHitResult.miss(at, Direction.DOWN, BlockPos.containing(at));
        count = 0;
        skipped = false;
        // the game goes a hair beyond both ends of a line, and may put its points a little outside the body
        x = Mth.floor(box.minX) - 1;
        y = Mth.floor(box.minY) - 1;
        z = Mth.floor(box.minZ) - 1;
        wide = Mth.floor(box.maxX) + 2 - x;
        high = Mth.floor(box.maxY) + 2 - y;
        deep = Mth.floor(box.maxZ) + 2 - z;
        long n = (long) wide * high * deep;
        if (n <= 0 || n > MOST) wide = 0;
        else if (n > met.length) {
            met = new int[(int) n];
            states = new BlockState[(int) n];
            shapes = new VoxelShape[(int) n];
            cells = new int[(int) n];
        }
        if (++look <= 0) {
            Arrays.fill(met, 0);
            look = 1;
        }
    }

    /** A line of the game's count: ours while one is under way for an explosion of ours. */
    public static BlockHitResult line(Level level, ClipContext line, Operation<BlockHitResult> ask) {
        Sight s = level.isClientSide ? null : now;
        return s == null || s.level != level ? ask.call(level, line) : s.line(line);
    }

    /** Whether a craft may stand between them, or one of the two is on a craft. */
    private boolean craft(Vec3 at, AABB body) {
        if (!SABLE) return false;
        AABB both = body.minmax(new AABB(at, at));
        return Craft.mayHaveCraftNear(level, both.getCenter(), Math.max(both.getXsize(), Math.max(both.getYsize(), both.getZsize())) / 2 + 1)
                || plot(at.x, at.z) || plot(body.minX, body.minZ) || plot(body.maxX, body.maxZ);
    }

    private boolean plot(double x, double z) {
        return Craft.inPlotGrid(level, new ChunkPos(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z)));
    }

    private BlockState state(BlockPos p) {
        if (p.getY() < bottom || p.getY() >= top) return Blocks.VOID_AIR.defaultBlockState();
        return chunk(p.getX() >> 4, p.getZ() >> 4).getBlockState(p);
    }

    private LevelChunk chunk(int x, int z) {
        int i = (x & CHUNKS - 1) * CHUNKS + (z & CHUNKS - 1);
        LevelChunk c = chunks[i];
        if (c == null || c.getPos().x != x || c.getPos().z != z) chunks[i] = c = level.getChunk(x, z);
        return c;
    }

    /** What stops the line in this block; null: nothing. */
    private @Nullable BlockHitResult stop(ClipContext line, Vec3 from, Vec3 to, BlockPos p) {
        if (counted == this && since == changes) {
            int a = p.getX() - ox, b = p.getY() - oy, c = p.getZ() - oz;
            if (a >= 0 && b >= 0 && c >= 0 && a < SIDE && b < SIDE && c < SIDE) {
                byte kind = kinds[(b * SIDE + c) * SIDE + a];
                skipped |= kind != OTHER;
                if (kind == AIR || kind == CUBE && passes(from, to, p)) return null;
                // the count asks only whether there was one
                if (kind == CUBE) return HIT;
            }
        }
        int a = p.getX() - x, b = p.getY() - y, c = p.getZ() - z;
        BlockState s;
        VoxelShape shape;
        if (a < 0 || b < 0 || c < 0 || a >= wide || b >= high || c >= deep) {
            s = state(p);
            shape = shape(line, s, p);
            count = -1;
        } else {
            int i = (b * deep + c) * wide + a;
            if (met[i] == look) {
                shape = shapes[i];
                s = states[i];
            } else {
                states[i] = s = state(p);
                shapes[i] = shape = shape(line, s, p);
                met[i] = look;
                if (count >= 0) cells[count++] = i;
            }
        }
        return shape == null || shape == Shapes.block() && passes(from, to, p) ? null : level.clipWithInteractionOverride(from, to, p, shape, s);
    }

    /** Whether the line misses a whole block, by {@link VoxelShape#clip}'s own count; the shape makes its list of boxes anew for every line. */
    private static boolean passes(Vec3 from, Vec3 to, BlockPos p) {
        Vec3 way = to.subtract(from);
        if (way.lengthSqr() < 1.0E-7) return true;
        Vec3 in = from.add(way.scale(.001));
        return (in.x < p.getX() || in.y < p.getY() || in.z < p.getZ() || in.x >= p.getX() + 1 || in.y >= p.getY() + 1 || in.z >= p.getZ() + 1)
                && AABB.clip(WHOLE, from, to, p) == null;
    }

    /**
     * {@link BlockGetter#clip} and {@link BlockGetter#traverseBlocks}, step for step, for a line that no water stops. The game asks of a miss only that it is
     * one: its side is not worked out.
     */
    private BlockHitResult line(ClipContext line) {
        drawn++;
        Vec3 from = line.getFrom(), to = line.getTo();
        if (from.equals(to)) return miss;
        double low = stands(from.y, to.y) && off(from.x) && off(from.z) && flat(from.x, from.z, from.x, from.z, from.y) ? from.y + 2 * HAIR : from.y;
        if (open(Math.min(from.x, to.x), Math.min(low, to.y), Math.min(from.z, to.z), Math.max(from.x, to.x), Math.max(from.y, to.y), Math.max(from.z, to.z))) {
            skipped = true;
            return miss;
        }
        double ax = Mth.lerp(-1.0E-7, from.x, to.x), ay = Mth.lerp(-1.0E-7, from.y, to.y), az = Mth.lerp(-1.0E-7, from.z, to.z);
        double dx = Mth.lerp(-1.0E-7, to.x, from.x) - ax, dy = Mth.lerp(-1.0E-7, to.y, from.y) - ay, dz = Mth.lerp(-1.0E-7, to.z, from.z) - az;
        int x = Mth.floor(ax), y = Mth.floor(ay), z = Mth.floor(az);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, y, z);
        BlockHitResult hit = stop(line, from, to, p);
        if (hit != null) return hit;
        int sx = Mth.sign(dx), sy = Mth.sign(dy), sz = Mth.sign(dz);
        double ex = sx == 0 ? Double.MAX_VALUE : sx / dx, ey = sy == 0 ? Double.MAX_VALUE : sy / dy, ez = sz == 0 ? Double.MAX_VALUE : sz / dz;
        double tx = ex * (sx > 0 ? 1 - Mth.frac(ax) : Mth.frac(ax)), ty = ey * (sy > 0 ? 1 - Mth.frac(ay) : Mth.frac(ay)), tz = ez * (sz > 0 ? 1 - Mth.frac(az) : Mth.frac(az));
        while (tx <= 1 || ty <= 1 || tz <= 1) {
            if (tx < ty && tx < tz) {
                x += sx;
                tx += ex;
            } else if (tx >= ty && ty < tz) {
                y += sy;
                ty += ey;
            } else {
                z += sz;
                tz += ez;
            }
            hit = stop(line, from, to, p.set(x, y, z));
            if (hit != null) return hit;
        }
        return miss;
    }
}
