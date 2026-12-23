package ua.zentix.together.destruction;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.collapseprobe.*;
import ua.zentix.together.api.*;
import ua.zentix.together.api.Blocks;

/** Destruction's own model ({@link Sim}, taken from its probe as it is) behind the shared types: a building read from {@link Blocks}. */
public final class Wreck {
    /** Impulse that breaks a wall one brick thick, Pa·s (est.), and the share of a wave one such wall lets through (destruction's probe). */
    static final double BRICK = 1000, LETS = .62;

    public record Change(BlockPos at, BlockState state) {}

    public final Sim sim; public final BlockPos low; public final Cause cause;
    /** by the model's block number: what it looks like, and where it last lay */
    public final BlockState[] states; private final BlockPos[] place;

    public Wreck(Blocks.Shot shot, Cause cause, long seed, int threads) {
        this.cause = cause; var b = shot.box; low = new BlockPos(b.minX(), b.minY(), b.minZ()); int nx = b.getXSpan(), nz = b.getZSpan();
        Map<Integer, Mat> cells = new LinkedHashMap<>(); List<BlockState> s = new ArrayList<>(); List<BlockPos> p = new ArrayList<>();
        for (int y = 0; y < b.getYSpan(); y++) for (int z = 0; z < nz; z++) for (int x = 0; x < nx; x++) {
            Mat m = mat(shot.facts(low.getX() + x, low.getY() + y, low.getZ() + z)); if (m == null) continue;
            cells.put(x + nx * (z + nz * y), m); p.add(low.offset(x, y, z)); s.add(shot.at(low.getX() + x, low.getY() + y, low.getZ() + z));
        }
        states = s.toArray(new BlockState[0]); place = p.toArray(new BlockPos[0]); sim = new Sim(nx, b.getYSpan(), nz, cells, seed, threads);
    }
    private static @Nullable Mat mat(BlockFacts f) {
        return switch (f.kind()) { case GLASS -> Mat.GLASS; case PLANKS -> Mat.PLANKS; case LOG -> Mat.LOG; case STONE -> Mat.STONE; default -> null; };
    }

    // ---- what a blast asks: pure ----
    public static boolean breaks(BlockFacts f, Load l) { return f.built() && l.impulsePas() > f.strength() * BRICK; }
    /** Share of the wave that goes on behind the block. */
    public static double lets(BlockFacts f) { return f.built() ? Math.pow(LETS, f.strength()) : f.kind() == BlockFacts.Kind.SOIL ? 0 : 1; }
    /** Speed it leaves with, m/s: the impulse on a square metre of it over its mass. */
    public static double speed(BlockFacts f, Load l) { return Math.min(22, l.impulsePas() / Math.max(f.kg(), 40)); }

    public void open() { sim.open(); }
    public boolean remove(BlockPos at, Vec3 v, boolean crushed) {
        BlockPos p = at.subtract(low); return sim.remove(p.getX(), p.getY(), p.getZ(), (float) v.x, (float) v.y, (float) v.z, crushed);
    }
    public void close() { sim.close(); }
    public void weakened(BlockPos at, float left) { BlockPos p = at.subtract(low); sim.weakened(p.getX(), p.getY(), p.getZ(), left); }
    /** Another part changed how the block looks (charred it): pieces of it look the same. */
    public void looks(BlockPos at, BlockState s) { BlockPos p = at.subtract(low); int v = sim.at(p.getX(), p.getY(), p.getZ()); if (v >= 0) states[v] = s; }

    /** What the steps since the last call changed in the world. */
    public List<Change> drain() {
        List<Change> out = new ArrayList<>(); var to = Consequences.of(cause);
        for (int[] r : sim.removed) { BlockPos p = low.offset(r[1], r[2], r[3]); out.add(new Change(p, Blocks.AIR)); to.moved(p, null, r[0], cause); place[r[0]] = p; }
        for (int[] r : sim.placed) if (sim.at(r[1], r[2], r[3]) == r[0]) {
            BlockPos p = low.offset(r[1], r[2], r[3]); states[r[0]] = rubble(states[r[0]], r[0]); out.add(new Change(p, states[r[0]])); to.moved(place[r[0]], p, r[0], cause); place[r[0]] = p;
        }
        sim.removed.clear(); sim.placed.clear(); sim.gone.clear(); return out;
    }
    /** a pile is not a staircase of cubes: some of it are halves, logs lie any way */
    private static BlockState rubble(BlockState s, int v) {
        int h = (v * 0x9E3779B9) >>> 24;
        if (s.hasProperty(RotatedPillarBlock.AXIS)) return s.setValue(RotatedPillarBlock.AXIS, h < 100 ? net.minecraft.core.Direction.Axis.X : h < 200 ? net.minecraft.core.Direction.Axis.Z : net.minecraft.core.Direction.Axis.Y);
        if (h < 90 && s.is(net.minecraft.world.level.block.Blocks.SPRUCE_PLANKS)) return net.minecraft.world.level.block.Blocks.SPRUCE_SLAB.defaultBlockState();
        if (h < 90 && s.is(net.minecraft.world.level.block.Blocks.OAK_PLANKS)) return net.minecraft.world.level.block.Blocks.OAK_SLAB.defaultBlockState();
        return s;
    }
}
