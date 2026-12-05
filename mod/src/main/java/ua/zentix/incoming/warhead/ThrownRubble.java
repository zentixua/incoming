package ua.zentix.incoming.warhead;

import it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.compat.SubLevels;
import ua.zentix.incoming.nuclear.world.ColumnScar;
import ua.zentix.incoming.nuclear.world.StrikeSupport;
import ua.zentix.incoming.strike.ImpactCost;
import ua.zentix.incoming.registry.ModDataMaps;
import ua.zentix.incoming.strike.StrikeWorld;
import ua.zentix.incoming.util.Terrain;
import ua.zentix.incoming.work.UnitQueue;
import ua.zentix.incoming.work.WorkScheduler;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;

/**
 * Rubble of the blocks a conventional blast broke: each block the wave or the room gases broke that leaves rubble
 * ({@link StrikeSupport#rubbleOf}: its own element's share) is a piece of its own material launched by {@link ThrowLaw}
 * from the block's centre; it flies under gravity and drag until it meets the ground or a standing block, and lands as a
 * block of its material in the first free cell above what stays there. Pieces in flight are the client's debris
 * particles; the block appears where the piece comes to rest.
 * <p>
 * It runs after the strike's explosions and after its collapse (the collapse solves the world the explosions left; rubble
 * landing in a removed cell would read as a support built back). Writes in {@link StrikeCollapse#PORTION_NANOS} portions,
 * only into ready chunks with ready neighbours, never into the Sable plot grid, never into fluid, never into a cell another
 * strike removed while that strike is open, never onto a mob or a player, where the strike's claim context allows
 * ({@link BlastArea#claims}); the strike's {@code world.debris_stay} off places none. A piece whose path leaves the ready
 * world is lost; one driven into what backs it is crushed in place, one thrown slowly off what it stood on tips into the
 * next cell along its throw.
 */
final class ThrownRubble implements UnitQueue.Job {
    /** Longest flight, s: a piece launched at the highest speeds the law gives comes down well before. */
    static final double MAX_FLIGHT = 12;
    /** Longest path step, m: finer than a block, so a piece never skips a wall. */
    static final double STEP_M = 0.4;
    /** Longest time step, s. */
    static final double STEP_S = 0.05;

    private final BlastArea area;
    private final List<StagedExplosion> after;
    @Nullable
    private final StrikeCollapse collapse;
    @Nullable
    private List<Piece> pieces;
    private int next;
    /** Tests: pieces gathered, placed, and lost out of the ready world. */
    final Stats stats = new Stats();
    /** Tests: portion clock (null: impact lane clock). */
    @Nullable
    LongSupplier clock;

    static final class Stats {
        int pieces, placed, lost;
        double farthest;
        boolean finished;
    }

    /** A piece of {@code state} rubble from {@code from}, launched at {@code v} m/s, from an element {@code thickness} m thick. */
    private record Piece(BlockPos from, BlockState state, float[] v, double thickness) {}

    private ThrownRubble(BlastArea area, List<StagedExplosion> after, @Nullable StrikeCollapse collapse) {
        this.area = area.retain();
        this.after = after;
        this.collapse = collapse;
    }

    /** Queue the rubble of the strike whose explosions are {@code after}, after its collapse {@code collapse} if any. */
    static ThrownRubble queue(ServerLevel level, BlastArea area, List<StagedExplosion> after, @Nullable StrikeCollapse collapse) {
        ThrownRubble job = new ThrownRubble(area, after, collapse);
        StrikeWorld.get(level).impacts().add(level, job);
        return job;
    }

    @Override
    public boolean ready(ServerLevel level) {
        return area.ready(level);
    }

    @Override
    public boolean dynamicReadiness() {
        return true;
    }

    @Override
    public boolean blocked() {
        return Warheads.pending(after) || collapse != null && !collapse.stats.finished;
    }

    @Override
    public int unitKind() {
        return ImpactCost.Kind.DEBRIS.ordinal();
    }

    @Override
    public boolean step(ServerLevel level) {
        long t0 = System.nanoTime();
        if (pieces == null) {
            pieces = gather();
            stats.pieces = pieces.size();
            if (!area.rules().debrisStay() || !area.rules().blockDamage()) pieces = List.of();
        }
        LongSupplier watch = clock != null ? clock : WorkScheduler.impactClock(level.getServer()).sampler();
        long start = watch.getAsLong();
        int placed = 0;
        Long2BooleanOpenHashMap safe = new Long2BooleanOpenHashMap();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        while (next < pieces.size()) {
            if (place(level, pieces.get(next++), safe, m)) placed++;
            if (watch.getAsLong() - start >= StrikeCollapse.PORTION_NANOS) break;
        }
        area.record(level, ImpactCost.Kind.DEBRIS, System.nanoTime() - t0, placed);
        return next < pieces.size();
    }

    /** The strike's removals that the blast launched and that leave rubble, in removal order. */
    private List<Piece> gather() {
        List<Piece> out = new ArrayList<>();
        var at = area.removedAt();
        var was = area.removedWas();
        for (int i = 0; i < at.size(); i++) {
            long p = at.getLong(i);
            float[] v = null;
            for (StagedExplosion e : after) {
                v = e.launches().get(p);
                if (v != null) break;
            }
            if (v == null) continue;
            // launched only if it leaves rubble and keeps no drops (StrikeSupport.rubbleOf): its state alone names the piece
            BlockState rubble = StrikeSupport.rubbleState(was.get(i), BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p));
            if (rubble != null) out.add(new Piece(BlockPos.of(p), rubble, v, ModDataMaps.Penetrability.of(was.get(i)).thickness()));
        }
        return out;
    }

    /** Fly one piece and land it; false if it was lost or could not be placed. */
    private boolean place(ServerLevel level, Piece piece, Long2BooleanOpenHashMap safe, BlockPos.MutableBlockPos m) {
        BlockPos from = piece.from();
        ThrowLaw.Flight f = new ThrowLaw.Flight(from.getX() + 0.5, from.getY() + 0.5, from.getZ() + 0.5, piece.v()[0], piece.v()[1], piece.v()[2],
                StrikeSupport.density(piece.state()), piece.thickness());
        int lx = from.getX(), ly = from.getY(), lz = from.getZ(), bx = lx, by = ly, bz = lz;
        boolean landed = false;
        while (f.t < MAX_FLIGHT) {
            f.step(STEP_M, STEP_S);
            int x = Mth.floor(f.x), y = Mth.floor(f.y), z = Mth.floor(f.z);
            if (x == lx && y == ly && z == lz) continue;
            if (y < level.getMinBuildHeight() || !Terrain.ready(level, x >> 4, z >> 4)) break;
            if (y < level.getMaxBuildHeight() && !FallingBlock.isFree(level.getBlockState(m.set(x, y, z)))) {
                landed = true;
                bx = x;
                by = y;
                bz = z;
                break;
            }
            lx = x;
            ly = y;
            lz = z;
        }
        if (landed && lx == from.getX() && ly == from.getY() && lz == from.getZ()) {
            // it met what stays before leaving its own cell: driven into it (a floor into the ground, a wall into a bank),
            // it is crushed and leaves no block; thrown slowly off what it stood on, it tips over into the next cell
            // along its throw and comes to rest at the wall's foot
            float[] v = piece.v();
            double speed = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
            double into = v[0] * (bx - lx) + v[1] * (by - ly) + v[2] * (bz - lz);
            if (speed == 0 || into > 0.5 * speed || v[0] == 0 && v[2] == 0) {
                stats.lost++;
                return false;
            }
            if (Math.abs(v[0]) >= Math.abs(v[2])) lx += v[0] > 0 ? 1 : -1;
            else lz += v[2] > 0 ? 1 : -1;
            if (!Terrain.ready(level, lx >> 4, lz >> 4) || !FallingBlock.isFree(level.getBlockState(m.set(lx, ly, lz)))) {
                stats.lost++;
                return false;
            }
        }
        if (!landed || !writable(level, lx, lz, safe)) {
            stats.lost++;
            return false;
        }
        int y = Math.min(ly, level.getMaxBuildHeight() - 1);
        int rest = y;
        while (rest > level.getMinBuildHeight() && FallingBlock.isFree(level.getBlockState(m.set(lx, rest - 1, lz)))) rest--;
        BlockPos at = new BlockPos(lx, rest, lz);
        BlockState there = level.getBlockState(at);
        // a cell another strike removed waits for that strike's collapse (a piece there would read as its support built
        // back); a piece meeting a mob or a player hits it and leaves no block there
        if (!FallingBlock.isFree(there) || !there.getFluidState().isEmpty() || !area.claims().allows(level, at)
                || StrikeWorld.get(level).collapseRemovals().openRemoval(at.asLong(), area.collapseSource())
                || !level.getEntitiesOfClass(LivingEntity.class, new AABB(at)).isEmpty()) return false;
        ColumnScar.replace(level, at, there, piece.state());
        StrikeWorld.get(level).collapseRemovals().rubble(at.asLong(), level.getBlockState(at));
        stats.placed++;
        stats.farthest = Math.max(stats.farthest, Vec3.atCenterOf(at).distanceTo(Vec3.atCenterOf(from)));
        return true;
    }

    private static boolean writable(ServerLevel level, int x, int z, Long2BooleanOpenHashMap cache) {
        long c = ChunkPos.asLong(x >> 4, z >> 4);
        if (cache.containsKey(c)) return cache.get(c);
        boolean ok = Terrain.neighbourhoodReady(level, x >> 4, z >> 4) && !SubLevels.inPlotGrid(level, new ChunkPos(c));
        cache.put(c, ok);
        return ok;
    }

    @Override
    public void end(ServerLevel level) {
        stats.finished = true;
        area.release(level);
    }

    @Override
    public String describe() {
        Vec3 c = area.centre();
        return "Rubble at " + Mth.floor(c.x) + " " + Mth.floor(c.y) + " " + Mth.floor(c.z);
    }
}
