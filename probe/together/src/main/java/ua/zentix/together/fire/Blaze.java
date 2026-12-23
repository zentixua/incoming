package ua.zentix.together.fire;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.together.api.*;
import ua.zentix.together.api.Blocks;

/** Stand-in until the fire probe is ready: wood catches from its neighbours, chars, loses strength and goes. Its times are a film's, not a fire's. */
public final class Blaze implements Running.Event {
    /** Seconds a block of planks and of log burns; share of strength a charred log keeps. */
    private static final double PLANKS = 17, LOG = 60; private static final float CHAR = .45f;
    /** Heat of a burning square metre of wood, W (150 kW/m², a wall burning on both sides less what faces the room). */
    private static final double WATTS = 200e3;

    /** One flame's worth of burning blocks: where, how hot, how wide. */
    public record Hearth(Vec3 at, double watts, double radius) {}

    private static final class Cell { double heat, burnt, lasts; boolean lit, charred; float told = 1; }

    private final ServerLevel level; private final Cause cause; private final BlockWriter writer; private final Random rnd;
    private final Map<BlockPos, Cell> cells = new HashMap<>(); private final Map<Integer, Cell> aloft = new HashMap<>(); private final Map<BlockPos, BlockState> flames = new HashMap<>();
    private List<Hearth> hearths = List.of(); private int ticks; private Vec3 at = Vec3.ZERO; public int burntOut;
    /** how the look of a charred block gets to whoever carries it on */
    public interface Look { void now(BlockPos p, BlockState s); }
    private final Look look;

    public Blaze(ServerLevel level, Cause cause, BlockWriter writer, Look look, long seed) { this.level = level; this.cause = cause; this.writer = writer; this.look = look; rnd = new Random(seed); }

    private @Nullable Cell cell(BlockPos p) {
        Cell c = cells.get(p); if (c != null) return c; if (level.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4) == null) return null;
        BlockFacts f = BlockFacts.of(level.getBlockState(p)); if (f.fuel() <= 0) return null;
        c = new Cell(); c.lasts = (f.kind() == BlockFacts.Kind.LOG ? LOG : PLANKS) * (.8 + .4 * rnd.nextDouble()); cells.put(p.immutable(), c); return c;
    }
    public void heat(Heat h) {
        if (!cause.may().burns() || !(h instanceof Heat.Pulse p)) return; at = p.at(); int r = 9;
        for (BlockPos q : BlockPos.betweenClosed(BlockPos.containing(p.at()).offset(-r, -r, -r), BlockPos.containing(p.at()).offset(r, r, r))) {
            double far = Vec3.atCenterOf(q).distanceTo(p.at()); if (rnd.nextDouble() > .5 - far / 18) continue; Cell c = cell(q); if (c != null) c.lit = true;
        }
    }
    /** Destruction's pieces take their fire along. */
    public void moved(BlockPos from, @Nullable BlockPos to, int piece) {
        if (to == null) { Cell c = cells.remove(from); if (c != null) aloft.put(piece, c); }
        else { Cell c = aloft.remove(piece); if (c != null) { c.told = 1; cells.put(to.immutable(), c); } }
    }
    @Override public boolean tick() {
        double dt = .05; if (++ticks % 5 != 0) return true; dt *= 5; List<Map.Entry<BlockPos, Cell>> now = new ArrayList<>(cells.entrySet()); var to = Consequences.of(cause);
        for (var e : now) {
            Cell c = e.getValue(); BlockPos p = e.getKey(); if (!c.lit || c.burnt >= 1) continue; c.burnt += dt / c.lasts;
            BlockState s = level.getBlockState(p); boolean log = BlockFacts.of(s).kind() == BlockFacts.Kind.LOG || s.is(net.minecraft.world.level.block.Blocks.BASALT);
            for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++) {
                int off = Math.abs(x) + Math.abs(y) + Math.abs(z); if (off == 0) continue; Cell o = cell(p.offset(x, y, z)); if (o == null || o.lit) continue;
                o.heat += dt * (y > 0 ? .3 : y == 0 ? .11 : .04) / off * (.5 + rnd.nextDouble()); if (o.heat > 1) o.lit = true;
            }
            if (!c.charred && c.burnt > (log ? .12 : .45)) { c.charred = true; BlockState k = charred(s); if (k != s) { writer.set(p, k); look.now(p, k); } }
            float left = (float) Math.max(log ? CHAR : 0, 1 - c.burnt * (log ? 2.2 : 1));
            if (c.told - left > .08f || left <= 0) { c.told = left; to.weakened(p, left, cause); if (left <= 0) { cells.remove(p); burntOut++; } }
        }
        flames(); return true;
    }
    private static BlockState charred(BlockState s) {
        Block b = s.getBlock(); Block to = b instanceof StairBlock ? net.minecraft.world.level.block.Blocks.BLACKSTONE_STAIRS : b instanceof SlabBlock ? net.minecraft.world.level.block.Blocks.BLACKSTONE_SLAB
                : b instanceof RotatedPillarBlock ? net.minecraft.world.level.block.Blocks.BASALT : net.minecraft.world.level.block.Blocks.COAL_BLOCK;
        BlockState k = to.defaultBlockState(); for (Property<?> p : s.getProperties()) k = copy(s, k, p); return k;
    }
    private static <T extends Comparable<T>> BlockState copy(BlockState from, BlockState to, Property<T> p) { return to.hasProperty(p) ? to.setValue(p, from.getValue(p)) : to; }

    /** The game's own fire stands on what burns, and one hearth speaks for each four metres of it. */
    private void flames() {
        Map<BlockPos, BlockState> want = new HashMap<>(); Map<Long, double[]> sum = new HashMap<>();
        for (var e : cells.entrySet()) {
            Cell c = e.getValue(); BlockPos p = e.getKey(); if (!c.lit || c.burnt > .85) continue; double hot = Math.min(1, c.burnt * 9 + .15);
            double[] s = sum.computeIfAbsent(BlockPos.asLong(p.getX() >> 2, p.getY() >> 2, p.getZ() >> 2), k -> new double[5]); s[0] += p.getX() * hot; s[1] += p.getY() * hot; s[2] += p.getZ() * hot; s[3] += hot; s[4]++;
            for (Direction d : Direction.values()) {
                if (d == Direction.DOWN) continue; BlockPos q = p.relative(d); int h = (int) ((q.asLong() * 0x9E3779B97F4A7C15L) >>> 56); if (h > (d == Direction.UP ? 190 : 110)) continue;
                BlockState there = level.getBlockState(q); if (!there.isAir() && !(there.getBlock() instanceof FireBlock)) continue;
                BlockState f = want.getOrDefault(q, net.minecraft.world.level.block.Blocks.FIRE.defaultBlockState()); if (d == Direction.UP) { want.put(q, net.minecraft.world.level.block.Blocks.FIRE.defaultBlockState()); continue; }
                if (want.containsKey(q) && f == net.minecraft.world.level.block.Blocks.FIRE.defaultBlockState()) continue;
                want.put(q, f.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(d.getOpposite()), true));
            }
        }
        for (var e : flames.entrySet()) if (!want.containsKey(e.getKey()) && level.getBlockState(e.getKey()).getBlock() instanceof FireBlock) writer.set(e.getKey(), Blocks.AIR);
        for (var e : want.entrySet()) if (level.getBlockState(e.getKey()) != e.getValue()) writer.set(e.getKey(), e.getValue());
        flames.clear(); flames.putAll(want); List<Hearth> h = new ArrayList<>();
        for (double[] s : sum.values()) h.add(new Hearth(new Vec3(s[0] / s[3] + .5, s[1] / s[3] + .5, s[2] / s[3] + .5), s[3] * WATTS, Math.clamp(Math.sqrt(s[4] / Math.PI), .6, 2)));
        hearths = h;
    }
    public int burning() { int n = 0; for (Cell c : cells.values()) if (c.lit) n++; return n; }
    @Override public List<Hearth> state() { return hearths; }
    @Override public Cause cause() { return cause; }
    @Override public Vec3 at() { return at; }
}
