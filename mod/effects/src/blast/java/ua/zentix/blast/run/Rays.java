package ua.zentix.blast.run;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.EntityBasedExplosionDamageCalculator;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Craft;

/**
 * What the rays of one explosion of the game have learnt of the world. The game asks the same few hundred places some twenty thousand times; an
 * explosion that {@link Takeover} takes asks each once. The loop, its dice and its list, order included, stay the game's: other mods read that list,
 * claims above all. Only the asking is saved, and only where the rules of the explosion are the game's own code. What a block of another mod answers for its
 * strength is taken to be the same all through one explosion. Away from craft the whole loop is ours ({@link #cast}), as Lithium has its own: thousands of TNT in a
 * heap spend most of their time in it.
 */
public final class Rays {
    /** How far a ray goes in air, blocks for a unit of power: 1.3 of it at most, .225 spent on every .3 of the way. */
    private static final double REACH = 1.3 / .225 * .3;
    /** Blocks from the middle that are remembered at most: all that a power of 10 reaches; further out every step asks. */
    private static final int MOST = 19;

    private static final List<Takeover> TAKERS = new ArrayList<>();
    /** Whether the entity that explodes answers for blocks by code of the game. */
    private static final ClassValue<Boolean> GAMES = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> c) {
            try {
                return games(c.getMethod("getBlockExplosionResistance", Explosion.class, BlockGetter.class, BlockPos.class, BlockState.class, FluidState.class, float.class).getDeclaringClass())
                        && games(c.getMethod("shouldBlockExplode", Explosion.class, BlockGetter.class, BlockPos.class, BlockState.class, float.class).getDeclaringClass());
            } catch (NoSuchMethodException | LinkageError e) {
                return false;
            }
        }
    };
    /** One that is done, for the next: the arrays are kept. Server thread. */
    private static @Nullable Rays spare;
    /** Explosions that cast them, since the start: for tests. */
    public static int cast;

    private int[] seen = {};
    private BlockState[] states = {};
    private FluidState[] fluids = {};
    private Optional<?>[] resists = {};
    /** {@link #seen} of a place this explosion has met is {@code run} and what is known of it. */
    private static final int STATE = 1, FLUID = 2, RESISTS = 4, LISTED = 8, OUTSIDE = 16, KINDS = 32;
    private int run, x, y, z, side;
    /** One step of a ray, and what it costs, as the game has them. */
    private static final double STEP = .3F;
    private static final float SPENT = .22500001F;
    /** The ways of the game's rays from the middle of its cube of 16 to every place on its sides, in its order: {@link #STEP} of each. */
    private static final double[] WAYS = ways();
    /** What a cell takes from a ray, by {@link #RESISTS}. */
    private float[] takes = {};

    private Rays() {}

    static void taker(Takeover t) {
        TAKERS.add(t);
    }

    /** Whether an explosion will be one of ours. */
    static boolean takes(ServerLevel level, Explosion x) {
        for (Takeover t : TAKERS) if (t.takes(level, x)) return true;
        return false;
    }

    /** For an explosion about to cast its rays; null: it goes on as the game has it. */
    public static @Nullable Rays of(Level in, Explosion x) {
        if (!(in instanceof ServerLevel level) || !level.getServer().isSameThread() || !pure(x.damageCalculator)) return null;
        if (!takes(level, x)) return null;
        Rays r = spare == null ? new Rays() : spare;
        spare = null;
        cast++;
        r.begin(BlockPos.containing(x.center()), x.radius());
        return r;
    }

    private void begin(BlockPos at, float power) {
        int half = (int) Math.min(MOST, Math.ceil(REACH * power) + 1);
        side = 2 * half + 1;
        x = at.getX() - half;
        y = at.getY() - half;
        z = at.getZ() - half;
        run += KINDS;
        int n = side * side * side;
        if (n <= seen.length && run > 0) return;
        seen = new int[n];
        states = new BlockState[n];
        fluids = new FluidState[n];
        resists = new Optional<?>[n];
        takes = new float[n];
        run = KINDS;
    }

    private static double[] ways() {
        double[] ways = new double[(16 * 16 * 16 - 14 * 14 * 14) * 3];
        int n = 0;
        for (int i = 0; i < 16; i++) for (int j = 0; j < 16; j++) for (int k = 0; k < 16; k++) {
            if (i != 0 && i != 15 && j != 0 && j != 15 && k != 0 && k != 15) continue;
            double x = i / 15F * 2F - 1F, y = j / 15F * 2F - 1F, z = k / 15F * 2F - 1F, far = Math.sqrt(x * x + y * y + z * z);
            ways[n++] = x / far * STEP;
            ways[n++] = y / far * STEP;
            ways[n++] = z / far * STEP;
        }
        return ways;
    }

    /**
     * All the rays at once, in place of the game's loop: the same steps, dice and places in the same order, without a new object and nine calls for each step. Only where
     * nothing else may work inside that loop: near a craft Sable does.
     *
     * @return false: the game's loop has to run, nothing has been cast
     */
    public boolean cast(Level level, Explosion x, Set<BlockPos> list) {
        Vec3 at = x.center();
        double reach = REACH * x.radius() + 1;
        if (reach >= MOST || Craft.mayHaveCraftNear(level, at, reach) || Craft.inPlotGrid(level, new ChunkPos(BlockPos.containing(at)))) return false;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        ExplosionDamageCalculator rules = x.damageCalculator;
        int known = run | LISTED;
        for (int w = 0; w < WAYS.length; w += 3) {
            double dx = WAYS[w], dy = WAYS[w + 1], dz = WAYS[w + 2], a = at.x, b = at.y, c = at.z;
            for (float left = x.radius() * (.7F + level.random.nextFloat() * .6F); left > 0; left -= SPENT, a += dx, b += dy, c += dz) {
                int px = Mth.floor(a), py = Mth.floor(b), pz = Mth.floor(c), i = ((py - y) * side + pz - z) * side + px - this.x, seen = this.seen[i];
                // nearly every step: a place that is on the list has nothing more to say
                if (seen == known) {
                    left -= takes[i];
                    continue;
                }
                if (seen < run) seen = meet(level, rules, x, i, p.set(px, py, pz));
                if (seen == (run | OUTSIDE)) break;
                left -= takes[i];
                if (left > 0 && rules.shouldBlockExplode(x, level, p.set(px, py, pz), states[i], left)) {
                    this.seen[i] = known;
                    list.add(p.immutable());
                }
            }
        }
        return true;
    }

    private int meet(Level level, ExplosionDamageCalculator rules, Explosion x, int i, BlockPos p) {
        if (!level.isInWorldBounds(p)) return seen[i] = run | OUTSIDE;
        BlockPos at = p.immutable();
        BlockState s = states[i] = level.getBlockState(at);
        Optional<Float> resists = rules.getBlockExplosionResistance(x, level, at, s, level.getFluidState(at));
        takes[i] = resists.isPresent() ? (resists.get() + .3F) * .3F : 0;
        return seen[i] = run;
    }

    /** The rays are cast. */
    public void done() {
        spare = this;
    }

    private static boolean games(Class<?> c) {
        return c.getName().startsWith("net.minecraft.");
    }

    private static boolean pure(ExplosionDamageCalculator c) {
        return games(c.getClass()) && (!(c instanceof EntityBasedExplosionDamageCalculator its) || GAMES.get(its.source.getClass()));
    }

    /** Counted anew each time: to remember the place itself is a write the collector has to be told of, dearer than the count. -1: too far. */
    private int cell(BlockPos p) {
        int a = p.getX() - x, b = p.getY() - y, c = p.getZ() - z;
        if (a < 0 || b < 0 || c < 0 || a >= side || b >= side || c >= side) return -1;
        int i = (b * side + c) * side + a;
        if (seen[i] < run) seen[i] = run;
        return i;
    }

    /** Whether this is known of the cell; from now on it is. */
    private boolean knows(int i, int kind) {
        if ((seen[i] & kind) != 0) return true;
        seen[i] |= kind;
        return false;
    }

    public BlockState state(Level level, BlockPos p, Operation<BlockState> ask) {
        int i = cell(p);
        if (i < 0) return ask.call(level, p);
        return knows(i, STATE) ? states[i] : (states[i] = ask.call(level, p));
    }

    public FluidState fluid(Level level, BlockPos p, Operation<FluidState> ask) {
        int i = cell(p);
        if (i < 0) return ask.call(level, p);
        return knows(i, FLUID) ? fluids[i] : (fluids[i] = ask.call(level, p));
    }

    @SuppressWarnings("unchecked")
    public Optional<Float> resists(ExplosionDamageCalculator rules, Explosion x, BlockGetter level, BlockPos p, BlockState s, FluidState f, Operation<Optional<Float>> ask) {
        int i = cell(p);
        if (i < 0) return ask.call(rules, x, level, p, s, f);
        if (!knows(i, RESISTS)) resists[i] = ask.call(rules, x, level, p, s, f);
        return (Optional<Float>) resists[i];
    }

    /** Whether the place goes on the list now: what is on it needs no second asking, however much of the ray is left. */
    public boolean lists(ExplosionDamageCalculator rules, Explosion x, BlockGetter level, BlockPos p, BlockState s, float left, Operation<Boolean> ask) {
        int i = cell(p);
        if (i < 0) return ask.call(rules, x, level, p, s, left);
        if ((seen[i] & LISTED) != 0 || !ask.call(rules, x, level, p, s, left)) return false;
        seen[i] |= LISTED;
        return true;
    }
}
