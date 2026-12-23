package ua.zentix.together.fire;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.together.api.*;
import ua.zentix.together.api.Blocks;

/** {@link Burn} in a world: reads blocks, tells other parts what is weaker or gone, and tells the client how each block looks. Puts no block of its own anywhere. */
public final class Blaze implements Running.Event {
    /** Heat of a burning square metre of wood, W (150 kW/m² of a wall burning on both sides less what faces the room). */
    private static final double WATTS = 200e3;
    /** One place of a fire: where, how hot, how wide. */
    public record Hearth(Vec3 at, double watts, double radius) {}
    /** Kept so that the common scene builds: how a block looks is told by {@link Marks}, for any block of any mod. */
    public interface Look { void now(BlockPos p, BlockState s); }

    private final ServerLevel level; private final Cause cause; private final BlockWriter writer; public final Burn burn;
    private final Map<Integer, Burn.Cell> aloft = new HashMap<>(); private final Map<Long, Float> told = new HashMap<>();
    private List<Hearth> hearths = List.of(); private int ticks; private Vec3 at = Vec3.ZERO; public int burntOut;
    /** seconds of the fire in a second of the world: 1 in play, more for a film */
    public double pace = 1; public double worstMs, sumMs;

    public Blaze(ServerLevel level, Cause cause, BlockWriter writer, Look look, long seed) {
        this.level = level; this.cause = cause; this.writer = writer; burn = new Burn(this::stuff, this::gone, seed);
    }
    private final BlockPos.MutableBlockPos spot = new BlockPos.MutableBlockPos();
    private @Nullable Burn.Stuff stuff(int x, int y, int z) {
        var chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4); return chunk == null ? null : stuff(chunk.getBlockState(spot.set(x, y, z)));
    }
    private static final Map<BlockState, Burn.Stuff> KNOWN = new java.util.concurrent.ConcurrentHashMap<>();
    static Burn.Stuff stuff(BlockState s) {
        return s.isAir() ? Burn.Stuff.AIR : KNOWN.computeIfAbsent(s, k -> {
            Block b = s.getBlock(); SoundType t = s.getSoundType(); if (b instanceof TallGrassBlock || b instanceof DeadBushBlock) return Burn.Stuff.GRASS; if (b instanceof BaseFireBlock || s.canBeReplaced() || s.is(net.minecraft.world.level.block.Blocks.LIGHT)) return Burn.Stuff.AIR;
            if (t == SoundType.GLASS) return Burn.Stuff.GLASS; if (s.is(BlockTags.LOGS)) return Burn.Stuff.LOG; if (s.is(BlockTags.LEAVES)) return Burn.Stuff.LEAVES; if (s.is(BlockTags.WOOL) || s.is(BlockTags.WOOL_CARPETS)) return Burn.Stuff.CLOTH;
            if (t == SoundType.WOOD || t == SoundType.CHERRY_WOOD) return b instanceof SlabBlock || b instanceof StairBlock || b instanceof FenceBlock || b instanceof DoorBlock || b instanceof TrapDoorBlock ? Burn.Stuff.THIN : Burn.Stuff.BOARDS;
            return s.canOcclude() ? Burn.Stuff.STONE : Burn.Stuff.AIR;
        });
    }
    public void light(BlockPos p) { if (cause.may().burns()) { at = Vec3.atCenterOf(p); burn.light(p.getX(), p.getY(), p.getZ()); } }
    /** A flash: what sees it takes heat by distance; a third of what stands close catches at once. */
    public void heat(Heat h) {
        if (!cause.may().burns()) return;
        if (h instanceof Heat.Fuel f) { light(BlockPos.containing(f.at())); return; }
        if (h instanceof Heat.Pulse p) { at = p.at(); int r = 9; var c = BlockPos.containing(p.at()); var rnd = new Random(c.asLong());
            for (BlockPos q : BlockPos.betweenClosed(c.offset(-r, -r, -r), c.offset(r, r, r))) burn.warm(q.getX(), q.getY(), q.getZ(), p.joules() * 2e-6 / Math.max(2, Vec3.atCenterOf(q).distanceToSqr(p.at())) * (.3 + 1.4 * rnd.nextDouble())); }
    }
    /** Destruction's pieces take their fire along. */
    public void moved(BlockPos from, @Nullable BlockPos to, int piece) {
        if (to == null) { var c = burn.take(from.getX(), from.getY(), from.getZ()); Marks.put(from, null); told.remove(from.asLong()); if (c != null) aloft.put(piece, c); }
        else { var c = aloft.remove(piece); if (c != null) { burn.lay(to.getX(), to.getY(), to.getZ(), c); mark(burn.at(to.getX(), to.getY(), to.getZ())); } }
    }
    /** How dark the block of a falling piece is, 1: as it was. */
    public float dark(int piece) { var c = aloft.get(piece); return c == null ? 1 : Marks.dark(c.charred, c.soot); }

    private void gone(Burn.Cell c) {
        BlockPos p = new BlockPos(c.x, c.y, c.z); Marks.put(p, null); told.remove(p.asLong()); burntOut++;
        Consequences.of(cause).weakened(p, 0, cause); if (!level.getBlockState(p).isAir()) writer.set(p, Blocks.AIR);
    }
    @Override public boolean tick() {
        if (++ticks % 2 != 0) return true; long t = System.nanoTime(); burn.step(.1 * pace); var to = Consequences.of(cause); Map<Long, double[]> sum = new HashMap<>();
        for (var c : List.copyOf(burn.cells())) {
            mark(c); if (!c.stuff.fuel()) continue; BlockPos p = new BlockPos(c.x, c.y, c.z); float left = (float) c.strength(); if (told.getOrDefault(p.asLong(), 1f) - left > .1f) { told.put(p.asLong(), left); to.weakened(p, left, cause); }
            double hot = c.flames(); if (hot <= 0) continue;
            double[] s = sum.computeIfAbsent(BlockPos.asLong(c.x >> 2, c.y >> 2, c.z >> 2), k -> new double[5]); s[0] += c.x * hot; s[1] += c.y * hot; s[2] += c.z * hot; s[3] += hot; s[4]++;
        }
        List<Hearth> h = new ArrayList<>(); for (double[] s : sum.values()) h.add(new Hearth(new Vec3(s[0] / s[3] + .5, s[1] / s[3] + .5, s[2] / s[3] + .5), s[3] * WATTS, Math.clamp(Math.sqrt(s[4] / Math.PI), .6, 2)));
        hearths = h; double ms = (System.nanoTime() - t) / 1e6; worstMs = Math.max(worstMs, ms); sumMs += ms; return true;
    }
    private void mark(Burn.Cell c) {
        int open = c.flames() > 0 ? burn.open(c) : 0; Marks.put(new BlockPos(c.x, c.y, c.z), Marks.Mark.of(c.charred, c.soot, c.ember * c.charred, c.flames(), open));
    }
    public int burning() { int n = 0; for (var c : burn.cells()) if (c.stage == Burn.Stage.BURNS) n++; return n; }
    public double meanMs() { return sumMs / Math.max(1, ticks); }
    @Override public List<Hearth> state() { return hearths; }
    @Override public Cause cause() { return cause; }
    @Override public Vec3 at() { return at; }
}
